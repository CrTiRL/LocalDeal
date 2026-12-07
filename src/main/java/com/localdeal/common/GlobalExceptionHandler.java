package com.localdeal.common;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;

@RestControllerAdvice
public class GlobalExceptionHandler {
  private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

  @ExceptionHandler(BusinessException.class)
  public ResponseEntity<Map<String, Object>> business(BusinessException e) {
    var response = ResponseEntity.status(e.status());
    if (e instanceof RateLimitException limited)
      response.header(HttpHeaders.RETRY_AFTER, String.valueOf(limited.retryAfterSeconds()));
    return response.body(Map.of("code", e.status().value(), "message", e.getMessage()));
  }

  @ExceptionHandler({MethodArgumentNotValidException.class, IllegalArgumentException.class})
  public ResponseEntity<Map<String, Object>> invalid(Exception e) {
    return ResponseEntity.badRequest().body(Map.of("code", 400, "message", "参数无效"));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<Map<String, Object>> unexpected(Exception e) {
    log.error("Request failed", e);
    return ResponseEntity.status(503).body(Map.of("code", 503, "message", "服务暂不可用，请重试"));
  }
}
