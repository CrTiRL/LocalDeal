package com.localdeal.mq;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.localdeal.domain.OrderMessage;
import org.apache.rocketmq.client.producer.*;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;

@ExtendWith(MockitoExtension.class)
class RocketMessagePublisherTest {
  @Mock RocketMQTemplate template;
  @Mock SendResult result;

  @Test
  void orderRequiresBrokerAcknowledgement() {
    when(result.getSendStatus()).thenReturn(SendStatus.SEND_OK);
    when(template.syncSend(eq(Topics.ORDER), any(Message.class))).thenReturn(result);
    assertDoesNotThrow(() -> new RocketMessagePublisher(template).order(new OrderMessage(1, 2, 3)));
  }

  @Test
  void nonOkBrokerStatusIsNotReportedAsSuccess() {
    when(result.getSendStatus()).thenReturn(SendStatus.FLUSH_DISK_TIMEOUT);
    when(template.syncSend(eq(Topics.ORDER), any(Message.class))).thenReturn(result);
    assertThrows(
        IllegalStateException.class,
        () -> new RocketMessagePublisher(template).order(new OrderMessage(1, 2, 3)));
  }

  @Test
  void timeoutUsesOneMinuteDelayLevel() {
    when(result.getSendStatus()).thenReturn(SendStatus.SEND_OK);
    when(template.syncSend(eq(Topics.TIMEOUT), any(Message.class), eq(3000L), eq(5)))
        .thenReturn(result);
    new RocketMessagePublisher(template).timeout(new OrderMessage(1, 2, 3));
    verify(template).syncSend(eq(Topics.TIMEOUT), any(Message.class), eq(3000L), eq(5));
  }
}
