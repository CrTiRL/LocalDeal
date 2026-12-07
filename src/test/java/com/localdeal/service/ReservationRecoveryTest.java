package com.localdeal.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.localdeal.domain.OrderMessage;
import com.localdeal.port.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;

@ExtendWith(MockitoExtension.class)
class ReservationRecoveryTest {
  @Mock StringRedisTemplate redis;
  @Mock SeckillGate gate;
  @Mock MessagePublisher publisher;
  @Mock CacheStore locks;
  @InjectMocks ReservationRecovery recovery;

  @Test
  void confirmsJournalOnlyAfterPublishAcknowledgement() {
    OrderMessage message = new OrderMessage(1, 2, 3);
    recovery.resend(message);
    var sequence = inOrder(publisher, gate);
    sequence.verify(publisher).order(message);
    sequence.verify(gate).confirm(3, 2, 1);
  }

  @Test
  void failedSendKeepsJournalForNextTick() {
    doThrow(new IllegalStateException()).when(publisher).order(any());
    assertThrows(IllegalStateException.class, () -> recovery.resend(new OrderMessage(1, 2, 3)));
    verifyNoInteractions(gate);
  }

  @Test
  void lockLoserDoesNotScanRedis() {
    recovery.recover();
    verifyNoInteractions(redis, publisher, gate);
  }
}
