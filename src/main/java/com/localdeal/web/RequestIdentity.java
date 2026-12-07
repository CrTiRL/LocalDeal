package com.localdeal.web;

import com.localdeal.common.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;

public final class RequestIdentity {
  private RequestIdentity() {}

  public static long user(HttpServletRequest request) {
    // Demo identity only. Deploy behind an authenticated gateway that rewrites this header.
    try {
      long id = Long.parseLong(request.getHeader("X-User-Id"));
      if (id <= 0) throw new NumberFormatException();
      return id;
    } catch (Exception e) {
      throw new BusinessException(HttpStatus.UNAUTHORIZED, "需要有效用户身份");
    }
  }
}
