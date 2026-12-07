package com.localdeal.service;

import com.localdeal.common.BusinessException;
import com.localdeal.domain.MerchantInfo;
import com.localdeal.mapper.MerchantMapper;
import com.localdeal.port.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class MerchantService {
  private final MerchantMapper merchants;
  private final CacheStore cache;
  private final MessagePublisher publisher;
  private final TransactionTemplate transactions;

  public MerchantService(
      MerchantMapper merchants,
      CacheStore cache,
      MessagePublisher publisher,
      TransactionTemplate transactions) {
    this.merchants = merchants;
    this.cache = cache;
    this.publisher = publisher;
    this.transactions = transactions;
  }

  public void update(long id, MerchantInfo merchant) {
    merchant.setId(id);
    merchant.setCreateTime(null);
    merchant.setIsDeleted(null);
    merchant.setUpdateTime(java.time.LocalDateTime.now());
    transactions.executeWithoutResult(
        status -> {
          if (merchants.updateById(merchant) != 1)
            throw new BusinessException(HttpStatus.NOT_FOUND, "商户不存在");
        }); // Commit first: invalidation must not expose pre-commit data.
    try {
      cache.delete(MerchantCacheService.key(id));
    } catch (RuntimeException failure) {
      publisher.evict(id);
    }
  }
}
