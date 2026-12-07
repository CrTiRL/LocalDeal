package com.localdeal.cache;

import com.fasterxml.jackson.databind.*;
import com.localdeal.port.CacheStore;
import java.time.*;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

@Component
public class CacheClient {
  private final CacheStore store;
  private final ObjectMapper json;
  private final Executor executor;
  private static final Duration NULL_TTL = Duration.ofSeconds(30);

  public CacheClient(
      CacheStore store, ObjectMapper json, @Qualifier("cacheRebuildExecutor") Executor executor) {
    this.store = store;
    this.json = json;
    this.executor = executor;
  }

  public <T> T logical(String key, Class<T> type, Duration lifetime, Supplier<T> loader) {
    String raw = store.get(key);
    if ("".equals(raw)) return null;
    if (raw == null) {
      String token = UUID.randomUUID().toString();
      if (!store.lock("lock:" + key, token, Duration.ofSeconds(30)))
        throw new com.localdeal.common.BusinessException(
            org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "缓存初始化中，请重试");
      try {
        // Double-check: another builder may have completed before the lock was acquired.
        raw = store.get(key);
        if (raw != null) return "".equals(raw) ? null : decode(raw, type).data();
        T value = loader.get();
        writeLogical(key, value, lifetime);
        return value;
      } finally {
        store.unlock("lock:" + key, token);
      }
    }
    LogicalExpireData<T> cached = decode(raw, type);
    if (cached.expireTime().isBefore(Instant.now())) {
      String token = UUID.randomUUID().toString();
      if (store.lock("lock:" + key, token, Duration.ofSeconds(30))) {
        try {
          executor.execute(
              () -> {
                try {
                  writeLogical(key, loader.get(), lifetime);
                } catch (RuntimeException e) {
                  org.slf4j.LoggerFactory.getLogger(getClass())
                      .warn("Cache rebuild failed: {}", key, e);
                } finally {
                  store.unlock("lock:" + key, token);
                }
              });
        } catch (RejectedExecutionException e) {
          store.unlock("lock:" + key, token);
        }
      }
    }
    return cached.data();
  }

  public <T> void writeLogical(String key, T value, Duration lifetime) {
    if (value == null) store.put(key, "", NULL_TTL);
    else store.put(key, encode(new LogicalExpireData<>(value, Instant.now().plus(lifetime))), null);
  }

  public void putWithJitter(String key, Object value, Duration ttl) {
    store.put(key, encode(value), ttl.plusSeconds(ThreadLocalRandom.current().nextLong(1, 31)));
  }

  private String encode(Object value) {
    try {
      return json.writeValueAsString(value);
    } catch (Exception e) {
      throw new IllegalStateException("Cannot encode cache", e);
    }
  }

  private <T> LogicalExpireData<T> decode(String value, Class<T> type) {
    try {
      return json.readValue(
          value, json.getTypeFactory().constructParametricType(LogicalExpireData.class, type));
    } catch (Exception e) {
      throw new IllegalStateException("Cannot decode cache", e);
    }
  }
}
