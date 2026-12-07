package com.localdeal.service;

import com.localdeal.cache.CacheClient;
import com.localdeal.domain.SeckillVoucher;
import com.localdeal.mapper.SeckillVoucherMapper;
import java.time.Duration;
import org.springframework.stereotype.Service;

@Service
public class VoucherCacheService {
  private final CacheClient cache;
  private final SeckillVoucherMapper vouchers;

  public VoucherCacheService(CacheClient cache, SeckillVoucherMapper vouchers) {
    this.cache = cache;
    this.vouchers = vouchers;
  }

  public SeckillVoucher get(long id) {
    return cache.logical(
        "localdeal:voucher:" + id,
        SeckillVoucher.class,
        Duration.ofSeconds(30),
        () -> vouchers.selectById(id));
  }
}
