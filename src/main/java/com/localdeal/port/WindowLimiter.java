package com.localdeal.port;

public interface WindowLimiter {
  boolean allow(String key, long windowMillis, int maxRequests);
}
