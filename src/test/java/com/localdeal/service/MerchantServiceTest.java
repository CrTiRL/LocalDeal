package com.localdeal.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.localdeal.common.BusinessException;
import com.localdeal.domain.MerchantInfo;
import com.localdeal.mapper.MerchantMapper;
import com.localdeal.mq.CacheEvictRetryConsumer;
import com.localdeal.port.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class MerchantServiceTest {
  @Mock MerchantMapper merchants;
  @Mock CacheStore cache;
  @Mock MessagePublisher publisher;
  @Mock PlatformTransactionManager manager;
  @Mock TransactionStatus status;
  MerchantService service;

  @BeforeEach
  void setup() {
    lenient().when(manager.getTransaction(any())).thenReturn(status);
    service = new MerchantService(merchants, cache, publisher, new TransactionTemplate(manager));
  }

  @Test
  void databaseCommitPrecedesEviction() {
    when(merchants.updateById(any(MerchantInfo.class))).thenReturn(1);
    service.update(1, new MerchantInfo());
    var order = inOrder(merchants, manager, cache);
    order.verify(merchants).updateById(any(MerchantInfo.class));
    order.verify(manager).commit(status);
    order.verify(cache).delete("localdeal:merchant:1");
    verifyNoInteractions(publisher);
  }

  @Test
  void failedEvictionPublishesCompensationAfterCommit() {
    when(merchants.updateById(any(MerchantInfo.class))).thenReturn(1);
    doThrow(new IllegalStateException()).when(cache).delete(anyString());
    service.update(1, new MerchantInfo());
    var order = inOrder(manager, cache, publisher);
    order.verify(manager).commit(status);
    order.verify(cache).delete("localdeal:merchant:1");
    order.verify(publisher).evict(1);
  }

  @Test
  void failedDatabaseUpdateDoesNotEvict() {
    assertThrows(BusinessException.class, () -> service.update(1, new MerchantInfo()));
    verify(manager).rollback(status);
    verifyNoInteractions(cache, publisher);
  }

  @Test
  void failedCommitDoesNotEvict() {
    when(merchants.updateById(any(MerchantInfo.class))).thenReturn(1);
    doThrow(new IllegalStateException()).when(manager).commit(status);
    assertThrows(IllegalStateException.class, () -> service.update(1, new MerchantInfo()));
    verifyNoInteractions(cache, publisher);
  }

  @Test
  void failedCompensationPublicationIsVisibleToCaller() {
    when(merchants.updateById(any(MerchantInfo.class))).thenReturn(1);
    doThrow(new IllegalStateException()).when(cache).delete(anyString());
    doThrow(new IllegalStateException()).when(publisher).evict(1);
    assertThrows(IllegalStateException.class, () -> service.update(1, new MerchantInfo()));
  }

  @Test
  void compensationConsumerPropagatesFailureForBrokerRetry() {
    doThrow(new IllegalStateException()).when(cache).delete(anyString());
    assertThrows(
        IllegalStateException.class, () -> new CacheEvictRetryConsumer(cache).onMessage(1L));
  }
}
