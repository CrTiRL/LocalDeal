package com.localdeal.cache;

import java.time.Instant;

public record LogicalExpireData<T>(T data, Instant expireTime) {}
