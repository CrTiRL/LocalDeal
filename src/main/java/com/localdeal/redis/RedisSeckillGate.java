package com.localdeal.redis;

import com.localdeal.port.SeckillGate;
import java.util.List;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Component
public class RedisSeckillGate implements SeckillGate {
  private final StringRedisTemplate redis;
  private final DefaultRedisScript<Long> reserve = new DefaultRedisScript<>();
  private final DefaultRedisScript<Long> release = new DefaultRedisScript<>();
  private final DefaultRedisScript<Long> confirm = new DefaultRedisScript<>();

  public RedisSeckillGate(StringRedisTemplate redis) {
    this.redis = redis;
    reserve.setLocation(new ClassPathResource("lua/seckill.lua"));
    reserve.setResultType(Long.class);
    release.setLocation(new ClassPathResource("lua/release.lua"));
    release.setResultType(Long.class);
    confirm.setLocation(new ClassPathResource("lua/confirm.lua"));
    confirm.setResultType(Long.class);
  }

  private List<String> keys(long id) {
    String tag = "{" + id + "}"; // Same cluster hash slot for each voucher's atomic scripts.
    return List.of(
        "localdeal:seckill:stock:" + tag,
        "localdeal:seckill:order:" + tag,
        "localdeal:seckill:closed:" + tag,
        "localdeal:seckill:pending:" + tag);
  }

  public long reserve(long id, long userId, long orderId) {
    Long value = redis.execute(reserve, keys(id), String.valueOf(userId), String.valueOf(orderId));
    if (value == null) throw new IllegalStateException("Redis reservation returned no result");
    return value;
  }

  public void confirm(long id, long userId, long orderId) {
    if (redis.execute(
            confirm,
            List.of("localdeal:seckill:pending:{" + id + "}"),
            String.valueOf(userId),
            String.valueOf(orderId))
        == null) throw new IllegalStateException("Redis journal confirmation returned no result");
  }

  public void release(long id, long userId) {
    if (redis.execute(release, keys(id), String.valueOf(userId)) == null)
      throw new IllegalStateException("Redis refund returned no result");
  }
}
