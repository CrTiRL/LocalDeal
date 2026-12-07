package com.localdeal.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.localdeal.common.BusinessException;
import com.localdeal.domain.*;
import com.localdeal.mapper.*;
import com.localdeal.mq.*;
import com.localdeal.port.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderLifecycleTest {
  @Mock VoucherOrderMapper orders;
  @Mock SeckillVoucherMapper vouchers;
  @Mock MessagePublisher publisher;
  @Mock SeckillGate gate;
  OrderMessage message = new OrderMessage(100, 7, 1);

  VoucherOrder pending() {
    return VoucherOrder.pending(message);
  }

  @Test
  void creationDecrementsStockBeforeInsert() {
    when(vouchers.decrement(1)).thenReturn(1);
    VoucherOrder result = new OrderCreationService(orders, vouchers).create(message);
    assertEquals(100, result.getId());
    assertEquals(0, result.getStatus());
    var sequence = inOrder(vouchers, orders);
    sequence.verify(vouchers).decrement(1);
    sequence.verify(orders).insert(any(VoucherOrder.class));
  }

  @Test
  void redeliveredOrderNeverDecrementsTwice() {
    when(orders.findByUserVoucher(7, 1)).thenReturn(pending());
    new OrderCreationService(orders, vouchers).create(message);
    verifyNoInteractions(vouchers);
    verify(orders, never()).insert(any(VoucherOrder.class));
  }

  @Test
  void databaseStockGuardPreventsOrderInsert() {
    assertThrows(
        IllegalStateException.class,
        () -> new OrderCreationService(orders, vouchers).create(message));
    verify(orders, never()).insert(any(VoucherOrder.class));
  }

  @Test
  void uniqueConflictPropagatesToTransactionalBoundary() {
    when(vouchers.decrement(1)).thenReturn(1);
    doThrow(new org.springframework.dao.DuplicateKeyException("duplicate"))
        .when(orders)
        .insert(any(VoucherOrder.class));
    assertThrows(
        org.springframework.dao.DuplicateKeyException.class,
        () -> new OrderCreationService(orders, vouchers).create(message));
  }

  @Test
  void creationConsumerPublishesDelayAfterCreation() {
    OrderCreationService creation = mock(OrderCreationService.class);
    when(creation.create(message)).thenReturn(pending());
    new SeckillOrderConsumer(creation, publisher).onMessage(message);
    var sequence = inOrder(creation, publisher);
    sequence.verify(creation).create(message);
    sequence.verify(publisher).timeout(message);
  }

  @Test
  void failedDelayPublicationTriggersBrokerRedelivery() {
    OrderCreationService creation = mock(OrderCreationService.class);
    when(creation.create(message)).thenReturn(pending());
    doThrow(new IllegalStateException()).when(publisher).timeout(message);
    assertThrows(
        IllegalStateException.class,
        () -> new SeckillOrderConsumer(creation, publisher).onMessage(message));
  }

  @Test
  void paymentUsesExpectedVersion() {
    VoucherOrder order = pending();
    order.setVersion(8);
    when(orders.selectById(100L)).thenReturn(order);
    when(orders.pay(100, 8)).thenReturn(1);
    assertDoesNotThrow(() -> new OrderPaymentService(orders).pay(100, 7));
    verify(orders).pay(100, 8);
  }

  @Test
  void paymentVersionConflictReturns409() {
    when(orders.selectById(100L)).thenReturn(pending());
    assertEquals(
        409,
        assertThrows(BusinessException.class, () -> new OrderPaymentService(orders).pay(100, 7))
            .status()
            .value());
  }

  @Test
  void paidCallbackIsIdempotent() {
    VoucherOrder order = pending();
    order.setStatus(1);
    when(orders.selectById(100L)).thenReturn(order);
    new OrderPaymentService(orders).pay(100, 7);
    verify(orders, never()).pay(anyLong(), anyInt());
  }

  @Test
  void cannotPayAnotherUsersOrder() {
    when(orders.selectById(100L)).thenReturn(pending());
    assertEquals(
        404,
        assertThrows(BusinessException.class, () -> new OrderPaymentService(orders).pay(100, 9))
            .status()
            .value());
  }

  @Test
  void cannotPayCancelledOrder() {
    VoucherOrder order = pending();
    order.setStatus(2);
    when(orders.selectById(100L)).thenReturn(order);
    assertThrows(BusinessException.class, () -> new OrderPaymentService(orders).pay(100, 7));
    verify(orders, never()).pay(anyLong(), anyInt());
  }

  @Test
  void timeoutClosesAndRefundsWithinDatabaseTransaction() {
    when(orders.selectById(100L)).thenReturn(pending());
    when(orders.close(100, 0)).thenReturn(1);
    when(vouchers.increment(1)).thenReturn(1);
    assertNotNull(new OrderTimeoutService(orders, vouchers).close(100));
    var sequence = inOrder(orders, vouchers);
    sequence.verify(orders).close(100, 0);
    sequence.verify(vouchers).increment(1);
  }

  @Test
  void closeConflictDoesNotRefundStock() {
    when(orders.selectById(100L)).thenReturn(pending());
    assertThrows(
        IllegalStateException.class, () -> new OrderTimeoutService(orders, vouchers).close(100));
    verifyNoInteractions(vouchers);
  }

  @Test
  void paidOrderNeverGetsRefunded() {
    VoucherOrder order = pending();
    order.setStatus(1);
    when(orders.selectById(100L)).thenReturn(order);
    assertNull(new OrderTimeoutService(orders, vouchers).close(100));
    verifyNoInteractions(vouchers);
  }

  @Test
  void redeliveredClosedOrderRepairsRedisWithoutDatabaseRefund() {
    VoucherOrder order = pending();
    order.setStatus(2);
    when(orders.selectById(100L)).thenReturn(order);
    new OrderTimeoutConsumer(new OrderTimeoutService(orders, vouchers), gate).onMessage(message);
    verifyNoInteractions(vouchers);
    verify(gate).release(1, 7);
  }

  @Test
  void failedRedisRefundPropagatesForRetry() {
    OrderTimeoutService timeout = mock(OrderTimeoutService.class);
    when(timeout.close(100)).thenReturn(pending());
    doThrow(new IllegalStateException()).when(gate).release(1, 7);
    assertThrows(
        IllegalStateException.class,
        () -> new OrderTimeoutConsumer(timeout, gate).onMessage(message));
  }

  @Test
  void failedDatabaseRefundCannotProceedToRedis() {
    when(orders.selectById(100L)).thenReturn(pending());
    when(orders.close(100, 0)).thenReturn(1);
    assertThrows(
        IllegalStateException.class,
        () ->
            new OrderTimeoutConsumer(new OrderTimeoutService(orders, vouchers), gate)
                .onMessage(message));
    verifyNoInteractions(gate);
  }

  @Test
  void concurrentPaymentAndTimeoutHaveExactlyOneCasWinner() throws Exception {
    when(orders.selectById(100L)).thenAnswer(call -> pending());
    AtomicInteger state = new AtomicInteger(0);
    CyclicBarrier barrier = new CyclicBarrier(2);
    when(orders.pay(100, 0))
        .thenAnswer(
            call -> {
              barrier.await(5, TimeUnit.SECONDS);
              return state.compareAndSet(0, 1) ? 1 : 0;
            });
    when(orders.close(100, 0))
        .thenAnswer(
            call -> {
              barrier.await(5, TimeUnit.SECONDS);
              return state.compareAndSet(0, 2) ? 1 : 0;
            });
    lenient().when(vouchers.increment(1)).thenReturn(1);
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      Future<Boolean> pay =
          pool.submit(
              () -> {
                try {
                  new OrderPaymentService(orders).pay(100, 7);
                  return true;
                } catch (BusinessException e) {
                  return false;
                }
              });
      Future<Boolean> close =
          pool.submit(
              () -> {
                try {
                  new OrderTimeoutService(orders, vouchers).close(100);
                  return true;
                } catch (IllegalStateException e) {
                  return false;
                }
              });
      assertNotEquals(pay.get(10, TimeUnit.SECONDS), close.get(10, TimeUnit.SECONDS));
      verify(vouchers, times(state.get() == 2 ? 1 : 0)).increment(1);
    } finally {
      pool.shutdownNow();
    }
  }
}
