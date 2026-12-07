package com.localdeal.mq;

import com.localdeal.domain.*;
import com.localdeal.port.SeckillGate;
import com.localdeal.service.OrderTimeoutService;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

@Component
@RocketMQMessageListener(topic = Topics.TIMEOUT, consumerGroup = "localdeal-timeout-consumer")
public class OrderTimeoutConsumer implements RocketMQListener<OrderMessage> {
  private final OrderTimeoutService timeouts;
  private final SeckillGate gate;

  public OrderTimeoutConsumer(OrderTimeoutService timeouts, SeckillGate gate) {
    this.timeouts = timeouts;
    this.gate = gate;
  }

  public void onMessage(OrderMessage m) {
    VoucherOrder order = timeouts.close(m.orderId());
    if (order != null) gate.release(order.getVoucherId(), order.getUserId());
  }
}
