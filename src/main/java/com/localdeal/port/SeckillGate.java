package com.localdeal.port;

public interface SeckillGate {
  long reserve(long voucherId, long userId, long orderId);

  void confirm(long voucherId, long userId, long orderId);

  void release(long voucherId, long userId);
}
