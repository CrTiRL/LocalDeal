package com.localdeal.limit;

import com.localdeal.common.RateLimitException;
import com.localdeal.port.WindowLimiter;
import com.localdeal.web.RequestIdentity;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.*;

@Aspect
@Component
public class SlidingWindowLimitAspect {
  private final WindowLimiter limiter;

  public SlidingWindowLimitAspect(WindowLimiter limiter) {
    this.limiter = limiter;
  }

  @Around("@annotation(rule)")
  public Object around(ProceedingJoinPoint point, SlidingWindowLimit rule) throws Throwable {
    if (rule.windowMillis() <= 0 || rule.maxRequests() <= 0)
      throw new IllegalArgumentException("Invalid rate limit configuration");
    var attributes = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
    for (var dimension : rule.dimensions()) {
      String identity =
          switch (dimension) {
            case GLOBAL -> "all";
            case IP -> {
              if (attributes == null) throw new IllegalStateException("Missing HTTP request");
              yield attributes.getRequest().getRemoteAddr();
            }
            case USER -> {
              if (attributes == null) throw new IllegalStateException("Missing HTTP request");
              yield String.valueOf(RequestIdentity.user(attributes.getRequest()));
            }
          };
      // A rejected later dimension still counts in earlier windows: conservative admission.
      if (!limiter.allow(
          "localdeal:limit:" + rule.key() + ":" + dimension + ":" + identity,
          rule.windowMillis(),
          rule.maxRequests())) throw new RateLimitException(rule.windowMillis());
    }
    return point.proceed();
  }
}
