package com.localdeal.mq;

import com.localdeal.domain.OrderMessage;
import com.localdeal.port.MessagePublisher;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.spring.core.RocketMQTemplate;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

@Component
public class RocketMessagePublisher implements MessagePublisher {
  private final RocketMQTemplate mq;

  public RocketMessagePublisher(RocketMQTemplate mq) {
    this.mq = mq;
  }

  private void check(SendResult result) {
    if (result == null || result.getSendStatus() != SendStatus.SEND_OK)
      throw new IllegalStateException("Broker did not durably acknowledge message");
  }

  public void order(OrderMessage m) {
    check(
        mq.syncSend(
            Topics.ORDER,
            MessageBuilder.withPayload(m).setHeader("KEYS", String.valueOf(m.orderId())).build()));
  }

  // RocketMQ fixed delay level 5 = 1 minute. Counted from successful creation delivery.
  public void timeout(OrderMessage m) {
    check(mq.syncSend(Topics.TIMEOUT, MessageBuilder.withPayload(m).build(), 3000, 5));
  }

  public void evict(long id) {
    check(mq.syncSend(Topics.EVICT, MessageBuilder.withPayload(id).build()));
  }
}
