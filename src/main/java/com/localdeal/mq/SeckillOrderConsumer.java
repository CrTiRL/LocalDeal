package com.localdeal.mq;

import com.localdeal.domain.*;
import com.localdeal.port.MessagePublisher;
import com.localdeal.service.OrderCreationService;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

@Component
@RocketMQMessageListener(topic = Topics.ORDER, consumerGroup = "localdeal-order-consumer")
public class SeckillOrderConsumer implements RocketMQListener<OrderMessage> {
  private final OrderCreationService creation;
  private final MessagePublisher publisher;

  public SeckillOrderConsumer(OrderCreationService creation, MessagePublisher publisher) {
    this.creation = creation;
    this.publisher = publisher;
  }

  public void onMessage(OrderMessage m) {
    VoucherOrder order =
        creation.create(m); // Separate bean: transaction commits before delay publication.
    if (order.getStatus() == 0)
      publisher.timeout(new OrderMessage(order.getId(), order.getUserId(), order.getVoucherId()));
    // Sending fails => throw => broker redelivery => idempotent create, retry delay publication.
  }
}
