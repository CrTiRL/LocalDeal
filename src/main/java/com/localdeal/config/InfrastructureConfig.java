package com.localdeal.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.boot.autoconfigure.data.redis.RedisProperties;
import org.springframework.context.annotation.*;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration
@EnableScheduling
public class InfrastructureConfig {
  @Bean("cacheRebuildExecutor")
  public ThreadPoolTaskExecutor cacheRebuildExecutor() {
    ThreadPoolTaskExecutor pool = new ThreadPoolTaskExecutor();
    pool.setCorePoolSize(2);
    pool.setMaxPoolSize(4);
    pool.setQueueCapacity(128);
    pool.setThreadNamePrefix("localdeal-cache-");
    pool.setWaitForTasksToCompleteOnShutdown(true);
    pool.setAwaitTerminationSeconds(10);
    return pool;
  }

  // Lazy: the optional administrative distributed lock client connects only when used.
  @Bean(destroyMethod = "shutdown")
  @Lazy
  public RedissonClient redissonClient(RedisProperties properties) {
    Config config = new Config();
    var server =
        config
            .useSingleServer()
            .setAddress("redis://" + properties.getHost() + ":" + properties.getPort())
            .setDatabase(properties.getDatabase());
    if (properties.getPassword() != null && !properties.getPassword().isBlank())
      server.setPassword(properties.getPassword());
    return Redisson.create(config);
  }
}
