package com.localdeal.redis;

import com.localdeal.port.CacheStore;
import java.time.Duration;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
public class RedisCacheStore implements CacheStore {
  private final StringRedisTemplate redis;
  private final DefaultRedisScript<Long> unlock = new DefaultRedisScript<>();

  public RedisCacheStore(StringRedisTemplate redis) {
    this.redis = redis;
    unlock.setLocation(new ClassPathResource("lua/unlock.lua"));
    unlock.setResultType(Long.class);
  }

  public String get(String key) {
    return redis.opsForValue().get(key);
  }

  public void put(String key, String value, Duration ttl) {
    if (ttl == null) redis.opsForValue().set(key, value);
    else redis.opsForValue().set(key, value, ttl);
  }

  public void delete(String key) {
    redis.delete(key);
  }

  public boolean lock(String key, String token, Duration lease) {
    return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, token, lease));
  }

  public void unlock(String key, String token) {
    redis.execute(unlock, List.of(key), token);
  }
}
