package com.localdeal.service;

import com.localdeal.cache.CacheClient;
import com.localdeal.domain.MerchantInfo;
import com.localdeal.mapper.MerchantMapper;
import java.time.Duration;
import org.springframework.stereotype.Service;

@Service
public class MerchantCacheService {
  private final CacheClient cache;
  private final MerchantMapper merchants;

  public MerchantCacheService(CacheClient cache, MerchantMapper merchants) {
    this.cache = cache;
    this.merchants = merchants;
  }

  public static String key(long id) {
    return "localdeal:merchant:" + id;
  }

  public MerchantInfo get(long id) {
    return cache.logical(
        key(id), MerchantInfo.class, Duration.ofSeconds(60), () -> merchants.selectById(id));
  }
}
