package com.localdeal.common;

import org.springframework.http.HttpStatus;

public class RateLimitException extends BusinessException {
  private final long retryAfterSeconds;

  public RateLimitException() {
    this(1000);
  }

  public RateLimitException(long windowMillis) {
    super(HttpStatus.TOO_MANY_REQUESTS, "请求过于频繁，请稍后重试");
    retryAfterSeconds = Math.max(1, (windowMillis + 999) / 1000);
  }

  public long retryAfterSeconds() {
    return retryAfterSeconds;
  }
}
