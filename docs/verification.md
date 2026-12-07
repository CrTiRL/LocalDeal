# 本机验证记录

验证日期：2026-12-07（Asia/Shanghai）。系统为 Windows，Java 17.0.5，Maven 3.9.16；未启动 MySQL、Redis、RocketMQ，也未使用 Docker。

## 实际执行

- `mvn -B -ntp clean test`：退出码 0，67 项测试全部通过。
- `mvn -B -ntp clean test spotless:check package -DskipTests=false`：退出码 0，格式检查通过，生成 `target/LocalDeal-1.0.0.jar`（92,754,126 字节）。
- 原创标识扫描：代码、SQL、配置与文档未检出任务指定禁止的外部项目标识。
- Git 空白检查通过。构建日志与产物被 `.gitignore` 排除。

## Surefire 统计

| 测试类 | 测试数 | 失败 | 错误 | 跳过 |
| --- | ---: | ---: | ---: | ---: |
| CacheClientTest | 11 | 0 | 0 | 0 |
| SlidingWindowLimitAspectTest | 6 | 0 | 0 | 0 |
| RocketMessagePublisherTest | 3 | 0 | 0 | 0 |
| RedisAdaptersTest | 12 | 0 | 0 | 0 |
| MerchantServiceTest | 6 | 0 | 0 | 0 |
| OrderLifecycleTest | 18 | 0 | 0 | 0 |
| ReservationRecoveryTest | 3 | 0 | 0 | 0 |
| SeckillOrderServiceTest | 8 | 0 | 0 | 0 |
| **总计** | **67** | **0** | **0** | **0** |

这些是使用接口替身的单元测试，包含 MockMvc 的 HTTP 状态验证以及原子 CAS 模型下的双线程支付 / 关单竞争验证。它们不等价于实际 MySQL 并发事务、Redis Lua 或 RocketMQ 中间件集成测试；Compose 的真实启动与压测留待有 Docker 的环境进行。运行边界、恢复与死信处理要求见根目录 README。
