package com.localdeal.mq;

import com.localdeal.port.CacheStore;
import com.localdeal.service.MerchantCacheService;
import org.apache.rocketmq.spring.annotation.RocketMQMessageListener;
import org.apache.rocketmq.spring.core.RocketMQListener;
import org.springframework.stereotype.Component;

@Component
@RocketMQMessageListener(topic = Topics.EVICT, consumerGroup = "localdeal-cache-evict-consumer")
public class CacheEvictRetryConsumer implements RocketMQListener<Long> {
  private final CacheStore cache;

  public CacheEvictRetryConsumer(CacheStore cache) {
    this.cache = cache;
  }

  public void onMessage(Long id) {
    cache.delete(MerchantCacheService.key(id));
  }
}
