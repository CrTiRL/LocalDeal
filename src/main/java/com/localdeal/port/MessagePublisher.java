package com.localdeal.port;

import com.localdeal.domain.OrderMessage;

public interface MessagePublisher {
  void order(OrderMessage message);

  void timeout(OrderMessage message);

  void evict(long merchantId);
}
