# 聚惠通 LocalDeal

聚惠通是一个面向本地生活商户的优惠券秒杀后端。它用 Redis Lua 完成库存预占和一人一单校验，用 RocketMQ 异步创建订单，用 MySQL 条件更新与版本号控制支付、超时取消的竞争。商户查询使用逻辑过期缓存，写入采用提交数据库后失效缓存的策略。

这是可阅读、可独立测试的工程实现。默认业务启动需要中间件，**`mvn clean test` 不启动 Spring 应用、不连接任何外部中间件，也不需要 Docker**。首次构建仍需联网下载 Maven 依赖。

## 架构

```mermaid
flowchart TD
    U[客户端] --> A[滑动窗口 AOP: GLOBAL / IP / USER]
    A --> S[SeckillOrderService]
    S --> I[Redis 全局 ID]
    I --> L[Lua 原子预占: 库存 + 用户集合 + 待发日志]
    L --> Q[RocketMQ 秒杀主题]
    L --> J[Redis 待发日志]
    J --> R[定时扫描补发同一订单 ID]
    R --> Q
    Q --> C[SeckillOrderConsumer]
    C --> D[MySQL 事务: stock 大于 0 + 唯一索引]
    C --> T[RocketMQ 1 分钟延迟主题]
    T --> X[关单: status=0 且 version 匹配]
    P[支付回调] --> O[支付: status=0 且 version 匹配]
    O --> D
    X --> B[事务内关单并回补 MySQL]
    B --> F[事务提交后 Lua 幂等回补 Redis]
```

```mermaid
flowchart TD
    GET[查询商户 / 活动] --> CACHE[Redis: data + expireTime]
    CACHE -->|有效| HIT[直接返回]
    CACHE -->|逻辑过期| OLD[当前请求返回旧值]
    CACHE -->|逻辑过期| LOCK[带令牌与租约的互斥锁]
    LOCK --> POOL[有界线程池异步重建]
    POOL --> DB[(MySQL)]
    DB --> CACHE
    GET -->|冷缓存| MISS[锁与二次检查后查库]
    MISS -->|查无记录| NIL[空串标记: 30 秒物理 TTL]
    PUT[更新商户] --> COMMIT[先提交 MySQL]
    COMMIT --> DEL[再删除 Redis]
    DEL -->|失败| MQ[缓存失效补偿主题]
    MQ --> RETRY[消费者失败抛出异常: MQ 重试]
    RETRY --> DEL
```

## 技术栈

| 组件 | 版本 / 用途 |
| --- | --- |
| Java / Maven | Java 17 / Maven 3.9+ |
| Spring Boot | 3.2.12，Web、Validation、AOP、事务 |
| MyBatis-Plus | 3.5.7，实体映射、逻辑删除、自定义条件 SQL |
| MySQL | 8.0.40，InnoDB 事务、唯一索引、版本条件更新 |
| Spring Data Redis / Redis | Boot 管理版本 / 7.4.1，Lua、ZSET、缓存、待发日志 |
| Redisson | 3.27.2，初始化库存时的分布式管理锁 |
| RocketMQ / Spring Starter | 5.3.1 / 2.3.4，异步订单、固定等级延迟消息、补偿消费 |
| JUnit 5 / Mockito | Boot 管理版本，纯单元测试与 MockMvc |
| JaCoCo / Spotless | 0.8.12 / 2.43.0，覆盖率报告与 Java 格式化 |

## 四大工程亮点

1. **预占、持久化与异步削峰。** `seckill.lua` 在一个原子操作中检查库存、检查用户、扣减 Redis 库存、记录用户和待发订单。所有键带相同 `{voucherId}` 哈希标签。数据库条件 `stock > 0` 是最后一道防超卖约束，`(user_id, voucher_id)` 唯一索引兜底防重，消费者事务中任一步失败均回滚。成功收到 Broker 确认才清除待发日志；进程崩溃或发送超时由 `ReservationRecovery` 每 10 秒扫描补发同一 ID，重复投递不重复扣减数据库库存。
2. **多级缓存防护。** 热点商户与活动缓存使用 `LogicalExpireData(data, expireTime)`，不设置 Redis 物理 TTL。过期时抢到互斥锁的线程提交后台任务，所有当前请求返回旧值；互斥锁用随机令牌及 Lua 校验持有者后释放。冷缓存使用锁和二次检查，查无数据缓存空串 30 秒。`putWithJitter` 为常规物理缓存叠加 1–30 秒随机 TTL；后台线程池有容量限制，拒绝任务后释放锁。
3. **提交后失效与多维限流。** `MerchantService` 使用 `TransactionTemplate` 确保数据库实际提交后才删缓存，删除失败投递失效主题。补偿消费者直接传播失败，让 Broker 重试。限流脚本使用 Redis 服务端时间及 ZSET 滑动窗口，依次检查 GLOBAL、IP、USER，超限经统一异常处理器返回 HTTP 429；同一毫秒内用 UUID 避免成员覆盖。
4. **超时与支付竞争可重试。** 秒杀消费者在创建事务提交后发送等级 5（1 分钟）延迟消息，投递失败触发原订单消息重试。支付、关单都以 `status=0 AND version=?` 为条件，胜者推进状态并增加版本。关单与 MySQL 库存回补在同一事务；提交后 Redis Lua 使用 `SREM` 的返回值决定是否 `INCR`，重复消息不会重复回补，Redis 失败时重复消费已关闭订单即可修复。

## 演示与验证截图

离线 MockMvc 端到端链路实测：逻辑过期缓存、秒杀异步受理、一人一单、滑动窗口限流（含 `Retry-After`）与支付 / 超时关单版本冲突。使用真实控制器、服务和 AOP，Redis、MQ、Mapper 采用离线替身；截图不代表真实中间件集成或压力测试。

![核心秒杀与限流接口演示](docs/images/01-api-seckill-walkthrough.png)

执行 `mvn -B -ntp clean test` 生成的原始 JaCoCo 报告，67 项测试全部通过。报告统计仓库测试覆盖率，不包含临时 MockMvc 演练。

![JaCoCo 单元测试覆盖率报告](docs/images/02-jacoco-coverage.png)

## 工程目录

```text
src/main/java/com/localdeal/
  cache/       逻辑过期包装与通用缓存客户端
  common/      业务异常、限流异常、统一 HTTP 异常处理
  config/      线程池、Redisson、显式库存初始化
  domain/      三个核心实体、不可变消息
  limit/       多维滑动窗口注解与 AOP
  mapper/      MyBatis-Plus 与条件扣减 / 乐观锁 SQL
  mq/          消息投递、异步下单、失效重试、超时消费
  port/        数据与基础设施边界接口
  redis/       Redis Lua、ID、缓存与限流适配器
  service/     业务服务、事务边界、待发消息恢复
  web/         REST 接口与演示用户身份读取
src/main/resources/lua/   原子预占、回补、窗口、日志确认与解锁脚本
src/test/java/com/localdeal/   无外部依赖的 JUnit / Mockito 测试
sql/                     三表结构与可选演示数据
config/broker.conf       RocketMQ Broker 配置
docker-compose.yml       中间件与主题初始化
```

## 本机验证

在项目根目录执行：

```powershell
mvn clean test
mvn spotless:check
# 可选：打包可执行 JAR
mvn package -DskipTests
```

测试涵盖 Lua 状态码分支、异步投递与确认失败、待发日志恢复、逻辑过期异步重建、空值穿透防护、锁竞争与线程池拒绝、数据库提交后删缓存及补偿重试、三维限流、真实 HTTP 429、支付与关单版本冲突、幂等消费与库存回补。测试报告位于 `target/surefire-reports/`，覆盖率页面位于 `target/site/jacoco/index.html`。测试不验证真实 Redis Lua 执行、MySQL 锁行为或 MQ 传输；这些属于后续有中间件环境的集成验收。

## 启动指南

### 1. 无 Docker 环境

只运行上面的 `mvn clean test` 即可开发与验证业务。安装 Docker 后，或使用外部 MySQL、Redis、RocketMQ，再按下列步骤启动应用。配置支持 `MYSQL_URL`、`MYSQL_USER`、`MYSQL_PASSWORD`、`REDIS_HOST`、`REDIS_PORT`、`REDIS_PASSWORD`、`ROCKETMQ_NAMESRV`、`PORT` 环境变量。

### 2. 一键启动中间件

需要 Docker Engine 与 Compose v2，建议至少为 Docker 分配 4 GB 内存。复制 `.env.example` 为 `.env` 可调整本地数据库密码：

```powershell
Copy-Item .env.example .env
docker compose up -d
docker compose ps -a
docker compose logs topics
```

首次初始化会执行 `sql/schema.sql` 和 `sql/demo.sql`，自动创建数据库、三张核心表、示例商户和 100 库存活动；`topics` 服务创建三个主题后正常退出（状态 `Exited (0)`）。已有 MySQL 数据卷不会再次执行初始化 SQL，修改演示数据时需自行执行对应 SQL。所有对外端口仅绑定本机回环地址，数据库和 Redis 使用持久卷，Redis 启用 AOF 且禁止内存驱逐库存键。

本编排让 Java 应用运行在宿主机，所以 `brokerIP1=127.0.0.1`。跨机器连接时把 `config/broker.conf` 的地址改为 Java 应用可达的宿主机 IP；应用部署到 Compose 网络内部时改为可达的 Broker 地址。不要把开发配置直接暴露到公网。

### 3. 首次初始化 Redis 库存并运行后端

仅在**开始接流量前**开启库存预热开关；它通过 Redisson 管理锁与 Redis `SETNX` 初始化库存，避免重启覆盖活动中的预占数量：

```powershell
mvn spring-boot:run '-Dspring-boot.run.arguments=--localdeal.warmup-stock=true'
```

预热完成后后续正常启动无需此参数：

```powershell
mvn spring-boot:run
```

外部数据库环境需先执行 `sql/schema.sql`，并自行准备商户和活动数据。活动时间使用数据库 / 应用同一时区（默认 Asia/Shanghai），服务器应保持时钟同步。Redis 的库存、预占、终态用户、待发日志键应作为关键数据备份；活动运行中禁止清空或单独重建库存，避免丢失尚未落库的预占。

### 4. 体验接口

```powershell
curl.exe http://localhost:8080/api/merchants/1
curl.exe -X POST http://localhost:8080/api/orders/seckill/1 -H 'X-User-Id: 1001'
# 秒杀返回 HTTP 202 和 orderId，只代表异步受理；查询可能短暂返回 404。
curl.exe http://localhost:8080/api/orders/替换为订单号 -H 'X-User-Id: 1001'
curl.exe -X POST http://localhost:8080/api/orders/替换为订单号/pay -H 'X-User-Id: 1001'
# 不支付则约 1 分钟后关闭；实际时延包含 MQ 调度和消费重试。
```

| 方法 | 路径 | 行为 |
| --- | --- | --- |
| GET | `/api/merchants/{id}` | 查询商户，空值返回 404 |
| PUT | `/api/merchants/{id}` | 更新商户，成功 204；JSON 字段为 name/category/address/avgPrice/score/openHours |
| POST | `/api/orders/seckill/{voucherId}` | 秒杀受理 202，库存不足或重复 409，活动不在时段 409 |
| GET | `/api/orders/{orderId}` | 查询当前用户订单，未落库或非本人返回 404 |
| POST | `/api/orders/{orderId}/pay` | 演示支付回调，重复成功幂等，已关闭或版本冲突 409 |

商户更新示例：

```json
{"name":"聚惠咖啡馆","category":"咖啡茶饮","address":"上海市示例路88号","avgPrice":35.00,"score":4.8,"openHours":"08:00-22:00"}
```

## 一致性约定与上线边界

- **一人一单包含已取消订单。** SQL 唯一索引规定一个用户在同一券活动中仅有一条订单。超时回补库存并从活跃预占集合移除用户，同时在终态集合保留标记，禁止同一用户再次抢购；其他用户可购买回补的库存。这样延迟消息重投不会误删新预占。每次新活动使用新的券 ID。
- **消息至少一次。** 预占日志与库存同一 Lua 原子提交，成功 Broker 确认后才移除日志；MQ 无法确认时返回 503 和已分配的订单号，保留预占并由恢复任务补发，不能盲目回补。缓存删除和关单 Redis 回补的消费异常也会重试。死信必须监控并人工检查后重放；单机 Redis 与 Broker 的磁盘损坏仍需要备份、高可用和对账。
- **缓存是最终一致而非强一致。** 数据库提交后删除缓存，失败则 MQ 补偿。若删除与补偿投递同时失败，请求返回 503；逻辑 TTL 到期后读请求会触发重建，但重建期间仍返回旧值。逻辑 TTL 没有物理删除，也不保证基础设施长期故障时旧值具有固定最大存活时间。并发旧重建可能短暂覆盖新值，下一轮逻辑过期修复；若业务需要强读一致，应绕过缓存或引入版本栅栏。
- **身份与管理入口为演示边界。** `X-User-Id` 仅用于展示限流与归属校验，并非鉴权。生产网关必须验证会话 / 签名并覆写该头，商户 PUT 接口需要管理员权限，支付回调需要验签、校验真实交易流水和金额。IP 使用远端地址，代理部署应配置受信代理，不能无条件信任客户端转发头。
- **部署验证范围。** 开发机无 Docker，因此仓库提供完整 Compose 配置，但没有声称在本机执行过容器联调或压力测试。生产还需验证限流阈值、线程池容量、RocketMQ 重试 / 死信、Redis 持久性、数据库索引与故障恢复。

## 开发与提交

包名统一为 `com.localdeal`。`mvn spotless:apply` 格式化 Java 源码，GitHub Actions 在 push / pull request 时执行同样的离线中间件测试。日志、构建产物、IDE 配置和本地 `.env` 不进入 Git。
