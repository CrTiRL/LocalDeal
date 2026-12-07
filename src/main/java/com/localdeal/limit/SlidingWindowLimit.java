package com.localdeal.limit;

import java.lang.annotation.*;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface SlidingWindowLimit {
  String key();

  int maxRequests() default 20;

  long windowMillis() default 1000;

  Dimension[] dimensions() default {Dimension.GLOBAL};

  enum Dimension {
    GLOBAL,
    IP,
    USER
  }
}
