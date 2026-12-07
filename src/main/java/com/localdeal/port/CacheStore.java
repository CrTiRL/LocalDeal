package com.localdeal.port;

import java.time.Duration;

public interface CacheStore {
  String get(String key);

  void put(String key, String value, Duration ttl);

  void delete(String key);

  boolean lock(String key, String token, Duration lease);

  void unlock(String key, String token);
}
