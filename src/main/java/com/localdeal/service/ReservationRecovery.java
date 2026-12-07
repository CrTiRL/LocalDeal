package com.localdeal.service;

import com.localdeal.domain.OrderMessage;
import com.localdeal.port.*;
import java.time.Duration;
import java.util.UUID;
import org.springframework.data.redis.core.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Redis-backed retry journal closes the reserve-before-publish crash window. */
@Component
public class ReservationRecovery {
  private final StringRedisTemplate redis;
  private final SeckillGate gate;
  private final MessagePublisher publisher;
  private final CacheStore locks;

  public ReservationRecovery(
      StringRedisTemplate redis, SeckillGate gate, MessagePublisher publisher, CacheStore locks) {
    this.redis = redis;
    this.gate = gate;
    this.publisher = publisher;
    this.locks = locks;
  }

  public void resend(OrderMessage message) {
    publisher.order(message);
    gate.confirm(message.voucherId(), message.userId(), message.orderId());
  }

  @Scheduled(fixedDelayString = "${localdeal.reservation-recovery-ms:10000}")
  public void recover() {
    String token = UUID.randomUUID().toString();
    if (!locks.lock("localdeal:recovery:lock", token, Duration.ofMinutes(2))) return;
    try (var keys =
        redis.scan(
            ScanOptions.scanOptions().match("localdeal:seckill:pending:*").count(100).build())) {
      while (keys.hasNext()) {
        String key = keys.next();
        long voucherId = Long.parseLong(key.substring(key.indexOf('{') + 1, key.indexOf('}')));
        try (var entries =
            redis
                .<String, String>opsForHash()
                .scan(key, ScanOptions.scanOptions().count(100).build())) {
          while (entries.hasNext()) {
            var entry = entries.next();
            resend(
                new OrderMessage(
                    Long.parseLong(entry.getValue()), Long.parseLong(entry.getKey()), voucherId));
          }
        }
      }
    } catch (RuntimeException e) {
      org.slf4j.LoggerFactory.getLogger(getClass())
          .warn("Reservation recovery will retry on next tick", e);
    } finally {
      locks.unlock("localdeal:recovery:lock", token);
    }
  }
}
