package com.localdeal.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.localdeal.common.BusinessException;
import com.localdeal.domain.*;
import com.localdeal.port.*;
import com.localdeal.redis.RedisIdGenerator;
import java.time.LocalDateTime;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SeckillOrderServiceTest {
  @Mock SeckillGate gate;
  @Mock RedisIdGenerator ids;
  @Mock MessagePublisher publisher;
  @Mock VoucherCacheService vouchers;
  @InjectMocks SeckillOrderService service;

  @BeforeEach
  void activity() {
    SeckillVoucher voucher = new SeckillVoucher();
    voucher.setBeginTime(LocalDateTime.now().minusMinutes(1));
    voucher.setEndTime(LocalDateTime.now().plusHours(1));
    when(vouchers.get(1)).thenReturn(voucher);
  }

  @Test
  void successReservesThenPublishesGeneratedId() {
    when(ids.nextId()).thenReturn(99L);
    when(gate.reserve(1, 7, 99)).thenReturn(0L);
    assertEquals(99, service.submit(1, 7));
    var order = inOrder(ids, gate, publisher);
    order.verify(ids).nextId();
    order.verify(gate).reserve(1, 7, 99);
    order.verify(publisher).order(new OrderMessage(99, 7, 1));
  }

  @Test
  void soldOutDoesNotPublish() {
    when(gate.reserve(1, 7, 0)).thenReturn(1L);
    assertEquals(
        409, assertThrows(BusinessException.class, () -> service.submit(1, 7)).status().value());
    verifyNoInteractions(publisher);
  }

  @Test
  void duplicateDoesNotPublish() {
    when(gate.reserve(1, 7, 0)).thenReturn(2L);
    assertTrue(
        assertThrows(BusinessException.class, () -> service.submit(1, 7))
            .getMessage()
            .contains("限购"));
    verifyNoInteractions(publisher);
  }

  @Test
  void unexpectedLuaCodeFailsClosed() {
    when(gate.reserve(1, 7, 0)).thenReturn(9L);
    assertThrows(IllegalStateException.class, () -> service.submit(1, 7));
    verifyNoInteractions(publisher);
  }

  @Test
  void ambiguousSendDoesNotBlindlyRefundAcceptedMessage() {
    doThrow(new IllegalStateException("send timeout")).when(publisher).order(any());
    assertEquals(
        503, assertThrows(BusinessException.class, () -> service.submit(1, 7)).status().value());
    verify(gate, never()).release(anyLong(), anyLong());
  }

  @Test
  void idFailureCannotLeakReservation() {
    when(ids.nextId()).thenThrow(new IllegalStateException());
    assertThrows(IllegalStateException.class, () -> service.submit(1, 7));
    verifyNoInteractions(gate, publisher);
  }

  @Test
  void missingActivityCannotReserve() {
    when(vouchers.get(1)).thenReturn(null);
    assertThrows(BusinessException.class, () -> service.submit(1, 7));
    verifyNoInteractions(ids, gate, publisher);
  }

  @Test
  void endedActivityCannotReserve() {
    SeckillVoucher voucher = new SeckillVoucher();
    voucher.setBeginTime(LocalDateTime.now().minusHours(2));
    voucher.setEndTime(LocalDateTime.now().minusHours(1));
    when(vouchers.get(1)).thenReturn(voucher);
    assertThrows(BusinessException.class, () -> service.submit(1, 7));
    verifyNoInteractions(gate, publisher);
  }
}
