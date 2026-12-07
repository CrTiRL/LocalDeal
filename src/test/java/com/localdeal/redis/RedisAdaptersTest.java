package com.localdeal.redis;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Duration;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.*;
import org.springframework.data.redis.core.script.RedisScript;

@ExtendWith(MockitoExtension.class)
class RedisAdaptersTest {
  @Mock StringRedisTemplate redis;
  @Mock ValueOperations<String, String> values;

  @Test
  void reservationUsesClusterCompatibleVoucherKeysAndUserArgument() {
    when(redis.execute(any(RedisScript.class), anyList(), anyString(), anyString())).thenReturn(0L);
    assertEquals(0, new RedisSeckillGate(redis).reserve(12, 7, 99));
    verify(redis)
        .execute(
            any(RedisScript.class),
            eq(
                List.of(
                    "localdeal:seckill:stock:{12}",
                    "localdeal:seckill:order:{12}",
                    "localdeal:seckill:closed:{12}",
                    "localdeal:seckill:pending:{12}")),
            eq("7"),
            eq("99"));
  }

  @Test
  void nullReservationResultFailsClosed() {
    assertThrows(IllegalStateException.class, () -> new RedisSeckillGate(redis).reserve(1, 7, 99));
  }

  @Test
  void nullReleaseResultTriggersRetry() {
    assertThrows(IllegalStateException.class, () -> new RedisSeckillGate(redis).release(1, 7));
  }

  @Test
  void releaseAllowsIdempotentNoOp() {
    when(redis.execute(any(RedisScript.class), anyList(), anyString())).thenReturn(0L);
    assertDoesNotThrow(() -> new RedisSeckillGate(redis).release(1, 7));
  }

  @Test
  void limiterSendsWindowCountAndUniqueMember() {
    when(redis.execute(any(RedisScript.class), anyList(), anyString(), anyString(), anyString()))
        .thenReturn(1L);
    assertTrue(new RedisWindowLimiter(redis).allow("limit", 5000, 3));
    verify(redis)
        .execute(any(RedisScript.class), eq(List.of("limit")), eq("5000"), eq("3"), anyString());
  }

  @Test
  void limiterNullResultDeniesAdmission() {
    assertFalse(new RedisWindowLimiter(redis).allow("limit", 5000, 3));
  }

  @Test
  void idSequenceDistinguishesCallsInSameSecond() {
    when(redis.opsForValue()).thenReturn(values);
    when(values.increment(startsWith("localdeal:id:order:"))).thenReturn(1L, 2L);
    RedisIdGenerator ids = new RedisIdGenerator(redis);
    long first = ids.nextId(), second = ids.nextId();
    assertNotEquals(first, second);
    assertEquals(1, first & 0xffffffffL);
    assertEquals(2, second & 0xffffffffL);
  }

  @Test
  void sequenceOverflowFailsInsteadOfWrapping() {
    when(redis.opsForValue()).thenReturn(values);
    when(values.increment(anyString())).thenReturn(0x100000000L);
    assertThrows(IllegalStateException.class, () -> new RedisIdGenerator(redis).nextId());
  }

  @Test
  void logicalWriteUsesNoPhysicalTtl() {
    when(redis.opsForValue()).thenReturn(values);
    new RedisCacheStore(redis).put("k", "v", null);
    verify(values).set("k", "v");
  }

  @Test
  void nullCacheWriteUsesPhysicalTtl() {
    when(redis.opsForValue()).thenReturn(values);
    new RedisCacheStore(redis).put("k", "", Duration.ofSeconds(30));
    verify(values).set("k", "", Duration.ofSeconds(30));
  }

  @Test
  void mutexHasLeaseAndToken() {
    when(redis.opsForValue()).thenReturn(values);
    when(values.setIfAbsent("lock", "token", Duration.ofSeconds(30))).thenReturn(true);
    assertTrue(new RedisCacheStore(redis).lock("lock", "token", Duration.ofSeconds(30)));
  }

  @Test
  void unlockUsesOwnerCheckedScript() {
    new RedisCacheStore(redis).unlock("lock", "owner");
    verify(redis).execute(any(RedisScript.class), eq(List.of("lock")), eq("owner"));
  }
}
