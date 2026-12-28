# 营销聚合引擎（marketing-aggregation-engine）

营销聚合引擎位于营销活动玩法的上游，聚合**优惠计算、优惠券展示、用户权益资产、优惠流水**，让打车等交易场景在“提前预估”和“完单支付”之间保持价格一致。

> 当前版本是一个可运行的 DDD 参考实现（MVP），使用 Java 25、Spring Boot 4.2.1、Maven 多模块、JDBC 与 Flyway，默认嵌入式 H2 即可启动，不依赖外部基础设施。

## 为什么需要优惠流水

打车场景里，用户下单前就要看到“到终点要付多少钱”。如果预估时使用了一张券，完单时因为券过期、被其他订单占用或活动失效而重新算价，就会产生“预估 26 元、实付 35 元”的价格不一致。

本项目的解决方式不是把预估接口和支付接口做成同一次计算，而是把价格承诺落到**不可变的报价快照 + 优惠流水**：

```text
查询报价（只计算，不锁定）
        │
        ▼
充值：订单派发落库（创建流水、固化金额、锁定券/卡）
        ├── 撤销 ──► REVOKED（释放券/卡，终态）
        └── 支付 ──► PAID（核销券/卡，不重新算价）
                          │
                          ▼
                       退款 ──► REFUNDED（全额退款，冲正并返还权益）
```

关键保证：

- **查询**只返回带 `expiresAt` 的报价，不占用用户的券/卡。
- **充值**只能在报价有效期内执行。若券在充值前已过期或不可用，充值失败并返回原因码，不会静默更换优惠。
- 充值成功后，订单金额、优惠明细、所用券/卡 ID 全部固化在流水中；**支付直接使用充值快照，不再受券自身有效期影响**，也不重新选券。
- 同一订单、同一报价有唯一约束；充值、撤销、支付、退款都要求调用方传 `idempotencyKey`，同一动作重放无副作用。
- 撤销只允许在充值后、支付前；支付只允许在充值后；退款只允许在支付后。

## 当前能力

| 领域 | 当前已实现 |
| --- | --- |
| 优惠计算 `pricing` | 询价、查询报价、自动选择最优单个权益、指定权益校验并使用；支持固定金额券、折扣卡/折扣券、满减门槛、适用产品线、有效期、比例优惠封顶；输出原价/优惠额/应付金额与固化明细 |
| 优惠券展示 `asset` | 我的券列表（按状态过滤）、券详情、我的卡列表、通用权益列表；发放券/卡；未指定权益时自动选最优，结算页可一次看到全部权益 |
| 结算页券列表 | 返回每个权益是否可用、不可用原因码、预计优惠金额；可用在前、预计优惠从高到低排序；不可用包括已过期、未生效、非可用状态、产品线不匹配、未达门槛 |
| 优惠流水 `ledger` | 查询报价 → 充值（订单派发落库）→ 撤销 / 支付 → 退款；固定金额快照；幂等重放；非法状态迁移拒绝；全量历史明细 |
| 资产状态 | `AVAILABLE`、`LOCKED`、`USED`、`REVOKED`、`EXPIRED`；锁定后核销不检查券有效期，退款时按当前时间决定返还是过期 |
| 一致性 | 本地数据库事务；资产和流水行锁（`SELECT ... FOR UPDATE`）；订单、报价、流水明细唯一约束；报价过期/券过期在充值阶段拒绝 |
| 工程化 | 六模块 Maven 工程、纯 Java 领域层、Spring REST 适配器、Flyway 建表、H2 默认可运行、领域单测与 H2 端到端测试 |

### 优惠规则的字段含义

```json
{ "kind": "FIXED_AMOUNT", "value": 2000, "maxDiscountCents": null }
```

- 金额一律用**分**（`long`），例如 `2000` 表示 20 元。
- `FIXED_AMOUNT`：`value` 是减免金额（分）；`maxDiscountCents` 必须为空。
- `PERCENTAGE`：`value` 是**减免比例基点**，`1500` 表示减免原价的 15%（不是 8.5 折）；`maxDiscountCents` 可空，用于封顶。
- `minimumSpendCents`：原价达到该门槛才能使用；`0` 表示无门槛。
- `productLine`：适用产品线（如 `ride`）；不匹配则不可用。
- 有效期左闭右开：`validFrom <= now < validUntil`。

当前版本的单笔报价**最多使用一个权益**。没有指定 `benefitId` 时自动选预计优惠最大的可用权益；金额相同时按有效期较晚、资产 ID 字典序较大者稳定决胜。叠加规则尚未实现，不应由调用方假设可以叠加。

## 架构

采用 **DDD + 限界上下文 + 按技术层拆 Maven 模块**。领域代码是纯 Java，不依赖 Spring、JDBC 或 Web。

### Maven 模块

| 模块 | 职责 | 依赖 |
| --- | --- | --- |
| `marketing-aggregation-shared` | 金额、强类型 ID、优惠规则、稳定枚举、业务异常 | 仅 JDK |
| `marketing-aggregation-client` | 跨上下文和对外 Facade 接口与 DTO | `shared` |
| `marketing-aggregation-domain` | 资产、定价、流水的聚合/领域服务/仓储契约/业务不变量 | `shared` |
| `marketing-aggregation-app` | 命令执行器、查询执行器、事务边界、Facade 实现、DTO 装配 | `client`、`domain`、`shared`、Spring 事务 |
| `marketing-aggregation-infra` | JDBC 仓储、Spring 技术配置 | `app`、`domain`、JDBC |
| `marketing-aggregation-main` | 启动类、REST Controller、Flyway 迁移、配置、端到端测试 | 全部模块 |

### 三个限界上下文

```text
asset（用户权益资产）              pricing（优惠计算）
  DiscountAsset 聚合                 DiscountQuote 不可变快照
  券、折扣卡、权益状态                DiscountPricingService
         ▲                                  │
         │ AssetFacade（锁定/释放/核销/返还） │ QuoteFacade
         │                                  ▼
         └──────────── ledger（优惠流水） ◄──┘
                        DiscountLedger 聚合
                        充值 → 撤销/支付 → 退款
```

- `asset` 拥有券/卡聚合和状态机，其他上下文不能直接改资产。
- `pricing` 只拿到权益的定价快照，不依赖 `asset` 聚合；它不修改资产。
- `ledger` 通过 `AssetFacade` 锁定/释放/核销/返还资产，通过 `QuoteFacade` 读取报价，不跨上下文访问对方聚合或仓储。
- 应用编排通过 `AssetFacade`、`QuoteFacade`、`DiscountLedgerFacade` 暴露，营销活动玩法可直接依赖 `marketing-aggregation-client` 的 Facade，也可以调用 HTTP API。

更完整的设计决策、状态机与扩展点见 [docs/architecture.md](docs/architecture.md)，接口说明见 [docs/api.md](docs/api.md)。

## 快速开始

需要 JDK 25。仓库自带 Maven Wrapper，无需单独安装 Maven。

```powershell
cd D:\project\ai-native\marketing-aggregation-engine

# 编译、运行 26 个测试并打包
.\mvnw.cmd clean verify

# 启动；默认监听 http://127.0.0.1:8090，使用 ./data 下的嵌入式 H2 文件库
java -jar marketing-aggregation-main\target\marketing-aggregation-main-0.1.0-SNAPSHOT.jar
```

另开一个终端运行完整冒烟脚本（发券 → 查券 → 询价 → 充值 → 支付 → 查流水）：

```powershell
.\scripts\smoke.cmd
```

健康检查：

```powershell
Invoke-RestMethod http://127.0.0.1:8090/actuator/health
```

### 配置

| 环境变量 | 默认值 | 说明 |
| --- | --- | --- |
| `SERVER_PORT` | `8090` | HTTP 端口 |
| `DB_URL` | `jdbc:h2:file:./data/marketing-aggregation;MODE=MySQL;DATABASE_TO_LOWER=TRUE;AUTO_SERVER=TRUE` | JDBC URL |
| `DB_DRIVER` | `org.h2.Driver` | JDBC 驱动类 |
| `DB_USERNAME` / `DB_PASSWORD` | `sa` / 空 | 数据库凭据 |
| `QUOTE_TTL` | `PT15M` | 报价有效期，ISO-8601 Duration；充值必须在此时间内完成 |

当前仓库只内置 H2 运行时驱动。SQL 写法保持 MySQL 兼容，但切换到 MySQL 前需要自行加入 MySQL 驱动、`flyway-mysql` 依赖并验证迁移；生产环境不应直接使用 H2 文件库。

## REST API

基础路径 `/api/v1`；金额单位为分。接口清单、请求响应示例与错误码见 [docs/api.md](docs/api.md)。

| 方法与路径 | 用途 |
| --- | --- |
| `POST /api/v1/benefits` | 发放优惠券或折扣卡，落入用户资产 |
| `GET /api/v1/users/{userId}/coupons?status=` | 我的券列表 |
| `GET /api/v1/users/{userId}/coupons/{assetId}` | 券详情 |
| `GET /api/v1/users/{userId}/cards?status=` | 我的卡列表 |
| `GET /api/v1/users/{userId}/benefits?type=&status=` | 通用权益列表 |
| `GET /api/v1/pricing/checkout-benefits?userId=&productLine=&originalAmountCents=` | 结算页券/卡列表与可用原因 |
| `POST /api/v1/pricing/quotes` | 优惠计算并生成报价 |
| `GET /api/v1/pricing/quotes/{quoteId}` | 查询报价快照 |
| `POST /api/v1/discount-ledgers/recharge` | 充值（订单派发落库），锁定权益 |
| `GET /api/v1/discount-ledgers/{orderId}` | 查询优惠流水 |
| `POST /api/v1/discount-ledgers/{orderId}/revoke` | 撤销（仅充值后、支付前） |
| `POST /api/v1/discount-ledgers/{orderId}/pay` | 支付并核销锁定的权益 |
| `POST /api/v1/discount-ledgers/{orderId}/refund` | 全额退款并冲正流水 |

## 与 `marketing-play-backend` 的关系

本项目的定位是营销活动玩法的**上游能力层**：

- 营销活动玩法负责“活动规则、触发时机、奖励发放编排”，通过 `POST /api/v1/benefits` 或 `AssetFacade.issueAsset` 把优惠券/卡落到用户资产；
- 交易链路在预估、结算、支付时调用本项目的 `pricing` 与 `ledger` 能力，获取统一的优惠与价格承诺；
- `marketing-play-backend` 不复制优惠计算和券状态机，本项目也不承载抽奖、签到、Canvas 玩法编排。

`marketing-play-client` 中的 Facade 契约是推荐的进程内集成方式；HTTP API 适合跨服务集成。目前两者之间还没有实际联调代码。

## 测试

```powershell
.\mvnw.cmd test
```

当前共 26 个测试：

- 纯 Java 领域测试：优惠规则舍入/封顶、资产锁定与核销、退款返还、定价选择与全部原因码、流水状态机与幂等；
- Spring Boot + H2 端到端测试：查券、结算页列表、最优/指定权益报价、充值锁价、券过期后仍可按快照支付、撤销释放后再次使用、报价过期与券过期拒绝充值、幂等及冲突、退款返还/过期。

## 当前边界与后续事项

这是可运行的 MVP，不是完整生产系统。当前明确未实现：

- 多券/券与活动叠加、互斥组、平台补贴分摊、税费/里程等复杂计价；
- 部分退款、按比例退券、多次退款；当前只有整单退款一次；
- 未支付充值的自动超时撤销任务、对账/补偿任务；订单取消或超时后必须由调用方显式调用撤销；
- 优惠券模板、批量发券、领取、转赠、锁定后人工解锁等完整资产运营能力；当前只实现发放、查询及流水驱动的状态变化；
- MySQL 生产化、数据库迁移验证、连接池/分库分表、高并发压测；
- 登录鉴权、服务间鉴权、租户隔离、操作审计、限流、可观测指标与告警；
- 配置化活动规则/叠加规则、审批、灰度、活动生命周期管理；这些不应塞进 `pricing` 领域模型，后续应由独立的活动/规则上下文提供。

新增能力必须先确认属于哪个上下文，保护现有不变量：**报价固化、充值锁价、支付不重算、退款冲正、幂等与非法迁移拒绝**。
