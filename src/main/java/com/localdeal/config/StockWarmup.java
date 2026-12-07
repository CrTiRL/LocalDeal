package com.localdeal.config;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.localdeal.mapper.SeckillVoucherMapper;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Explicit maintenance startup mode, never overwrite a live reservation counter. */
@Component
@ConditionalOnProperty(name = "localdeal.warmup-stock", havingValue = "true")
public class StockWarmup implements ApplicationRunner {
  private final SeckillVoucherMapper vouchers;
  private final StringRedisTemplate redis;
  private final RedissonClient redisson;

  public StockWarmup(
      SeckillVoucherMapper vouchers, StringRedisTemplate redis, @Lazy RedissonClient redisson) {
    this.vouchers = vouchers;
    this.redis = redis;
    this.redisson = redisson;
  }

  public void run(ApplicationArguments args) {
    var lock = redisson.getLock("localdeal:stock-warmup");
    lock.lock();
    try {
      for (var voucher : vouchers.selectList(new QueryWrapper<>()))
        redis
            .opsForValue()
            .setIfAbsent(
                "localdeal:seckill:stock:{" + voucher.getId() + "}",
                String.valueOf(voucher.getStock()));
    } finally {
      lock.unlock();
    }
  }
}
