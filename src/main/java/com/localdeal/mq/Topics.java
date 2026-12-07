package com.localdeal.mq;

public final class Topics {
  private Topics() {}

  public static final String ORDER = "localdeal-seckill-order-topic";
  public static final String EVICT = "localdeal-cache-evict-topic";
  public static final String TIMEOUT = "localdeal-order-timeout-topic";
}
