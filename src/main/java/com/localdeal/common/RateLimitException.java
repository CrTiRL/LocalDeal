package com.localdeal.common;

import org.springframework.http.HttpStatus;

public class RateLimitException extends BusinessException {
  public RateLimitException() {
    super(HttpStatus.TOO_MANY_REQUESTS, "请求过于频繁，请稍后重试");
  }
}
