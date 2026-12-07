package com.localdeal.redis;

import com.localdeal.port.WindowLimiter;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
public class RedisWindowLimiter implements WindowLimiter {
  private final StringRedisTemplate redis;
  private final DefaultRedisScript<Long> script = new DefaultRedisScript<>();

  public RedisWindowLimiter(StringRedisTemplate redis) {
    this.redis = redis;
    script.setLocation(new ClassPathResource("lua/sliding_window.lua"));
    script.setResultType(Long.class);
  }

  public boolean allow(String key, long windowMillis, int maxRequests) {
    return Long.valueOf(1)
        .equals(
            redis.execute(
                script,
                List.of(key),
                String.valueOf(windowMillis),
                String.valueOf(maxRequests),
                UUID.randomUUID().toString()));
  }
}
