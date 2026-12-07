package com.localdeal.limit;

import static com.localdeal.limit.SlidingWindowLimit.Dimension.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.localdeal.common.*;
import com.localdeal.port.WindowLimiter;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.context.request.*;

@ExtendWith(MockitoExtension.class)
class SlidingWindowLimitAspectTest {
  @Mock WindowLimiter limiter;
  @Mock ProceedingJoinPoint point;
  SlidingWindowLimitAspect aspect;

  @SlidingWindowLimit(
      key = "test",
      maxRequests = 3,
      windowMillis = 5000,
      dimensions = {GLOBAL, IP, USER})
  void rule() {}

  SlidingWindowLimit annotation() throws Exception {
    return getClass().getDeclaredMethod("rule").getAnnotation(SlidingWindowLimit.class);
  }

  @BeforeEach
  void setup() {
    aspect = new SlidingWindowLimitAspect(limiter);
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.setRemoteAddr("10.0.0.1");
    request.addHeader("X-User-Id", "7");
    RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
  }

  @AfterEach
  void cleanup() {
    RequestContextHolder.resetRequestAttributes();
  }

  @Test
  void allowsAllThreeDimensionsAndInvokesEndpoint() throws Throwable {
    when(limiter.allow(anyString(), eq(5000L), eq(3))).thenReturn(true);
    when(point.proceed()).thenReturn("ok");
    assertEquals("ok", aspect.around(point, annotation()));
    verify(limiter).allow("localdeal:limit:test:GLOBAL:all", 5000, 3);
    verify(limiter).allow("localdeal:limit:test:IP:10.0.0.1", 5000, 3);
    verify(limiter).allow("localdeal:limit:test:USER:7", 5000, 3);
  }

  @Test
  void globalRejectionStopsEndpoint() throws Exception {
    assertEquals(
        5,
        assertThrows(RateLimitException.class, () -> aspect.around(point, annotation()))
            .retryAfterSeconds());
    verifyNoInteractions(point);
  }

  @Test
  void ipRejectionStopsEndpoint() throws Exception {
    when(limiter.allow(anyString(), anyLong(), anyInt())).thenReturn(true, false);
    assertThrows(RateLimitException.class, () -> aspect.around(point, annotation()));
    verifyNoInteractions(point);
  }

  @Test
  void userRejectionStopsEndpoint() throws Exception {
    when(limiter.allow(anyString(), anyLong(), anyInt())).thenReturn(true, true, false);
    assertThrows(RateLimitException.class, () -> aspect.around(point, annotation()));
    verifyNoInteractions(point);
  }

  @Test
  void missingIdentityIs401() throws Exception {
    RequestContextHolder.setRequestAttributes(
        new ServletRequestAttributes(new MockHttpServletRequest()));
    when(limiter.allow(anyString(), anyLong(), anyInt())).thenReturn(true);
    assertEquals(
        401,
        assertThrows(BusinessException.class, () -> aspect.around(point, annotation()))
            .status()
            .value());
  }

  @RestController
  static class LimitedController {
    @GetMapping("/limited")
    public void limited() {
      throw new RateLimitException();
    }
  }

  @Test
  void globalHandlerReturnsRealHttp429() throws Exception {
    MockMvc mvc =
        MockMvcBuilders.standaloneSetup(new LimitedController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
    mvc.perform(get("/limited"))
        .andExpect(status().isTooManyRequests())
        .andExpect(header().string("Retry-After", "1"))
        .andExpect(jsonPath("$.code").value(429));
  }
}
