package com.localdeal.redis;

import java.time.*;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class RedisIdGenerator {
  private static final long EPOCH = Instant.parse("2024-01-01T00:00:00Z").getEpochSecond();
  private final StringRedisTemplate redis;

  public RedisIdGenerator(StringRedisTemplate redis) {
    this.redis = redis;
  }

  public long nextId() {
    // Persistent daily sequence avoids reuse when an expire/write boundary fails.
    Instant now = Instant.now();
    Long count =
        redis
            .opsForValue()
            .increment("localdeal:id:order:" + LocalDate.ofInstant(now, ZoneOffset.UTC));
    if (count == null || count > 0xffffffffL)
      throw new IllegalStateException("Order ID sequence exhausted");
    return ((now.getEpochSecond() - EPOCH) << 32) | count;
  }
}
