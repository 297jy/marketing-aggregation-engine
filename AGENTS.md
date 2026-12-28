# 营销聚合引擎：项目记忆

本文件是后续 agent 开发本项目的权威入口。若直接用户指令与本文件冲突，以用户指令为准，并同步更新本文件。运行方式、能力全貌与限制见 [README.md](README.md)。

## 项目定位

- 名称：营销聚合引擎（`marketing-aggregation-engine`），独立仓库，GroupId `com.marketing.aggregation`，根包 `com.marketing.aggregation`。
- 定位：营销活动玩法的**上游**，统一聚合优惠计算、优惠券展示、用户权益资产（券、折扣卡）和优惠流水；不承载抽奖、签到、Canvas 等玩法编排。
- 技术栈：Java 25、Spring Boot 4.2.1、Maven Wrapper 3.10.2、Spring MVC、JDBC、Flyway、默认嵌入式 H2。领域层必须是纯 Java。
- 当前是可运行 MVP；部署到生产前必须补 MySQL、鉴权、自动超时撤销与对账。

## 核心业务语义（修改代码前必须读懂）

1. **查询报价不锁定资产**。`pricing` 返回带 `expiresAt` 的不可变 `DiscountQuote` 快照，最多一个权益；未指定则自动选预计优惠最大的可用权益。
2. **充值 = 订单派发落库**。`ledger` 的 `recharge` 把报价快照写入 `discount_ledgers`，同时通过 `AssetFacade` 把所用资产从 `AVAILABLE` 变为 `LOCKED`。报价过期、券过期/不可用时充值必须失败，不得换券或改价。
3. **充值成功后支付不重算**。`pay` 只核销 `LOCKED` 资产并写 `PAID`；即使券的 `validUntil` 已过，只要充值成功且未撤销，仍按充值快照金额支付。
4. **撤销**只允许 `RECHARGED -> REVOKED`，释放券/卡；**退款**只允许 `PAID -> REFUNDED`，全额退款并把券恢复为 `AVAILABLE`（若退款时已过券有效期则 `EXPIRED`）。当前不支持部分退款。
5. **幂等键按流水内动作生效**：充值、撤销、支付、退款都必须有非空 `idempotencyKey`；同一动作同键重放无副作用。同键用于不同动作抛 `IDEMPOTENCY_KEY_REUSED`。订单、报价唯一；订单已充值但不同报价/键抛 `ORDER_ALREADY_RECHARGED` 或 `QUOTE_ALREADY_RECHARGED`。
6. **未知/非法状态迁移一律拒绝**（`LEDGER_STATE_CONFLICT`），不能静默重试或吞掉。
7. **金额全部用分（long cents）和 `Money`**，禁止 double。比例优惠的 `value` 是减免比例基点（1500 = 减 15%），不是折扣率；四舍五入用 `HALF_UP`，并受原价和 `maxDiscountCents` 封顶。
8. 不要擅自增加“多券叠加”“部分退款”“自动过期释放”“修改已发布报价”等语义，除非有明确产品需求、同步更新文档与测试。

## 限界上下文与依赖方向

按层拆 Maven 模块，包内按上下文组织：

```text
com.marketing.aggregation
├── asset      用户权益资产：DiscountAsset 聚合、AssetFacade
├── pricing    优惠计算：DiscountQuote 不可变快照、DiscountPricingService、QuoteFacade
└── ledger     优惠流水：DiscountLedger 聚合、DiscountLedgerFacade
```

模块：`shared`（仅 JDK）、`client`（Facade/DTO）、`domain`（纯 Java 聚合/服务/仓储接口）、`app`（用例、事务、Facade 实现）、`infra`（JDBC 仓储、Clock/领域服务装配）、`main`（启动、REST、Flyway、集成测试）。

硬约束：

- `domain` 不得 import Spring、JDBC、Web、Jackson 或 infra/app 代码；`shared` 只放稳定值类型和枚举。
- 跨上下文不能直接引用对方聚合/仓储；`pricing` 只拿到 `PricingBenefit` 快照，`ledger` 通过 `AssetFacade`、`QuoteFacade` 协作。
- Controller 只做协议转换，调用 client Facade；事务边界在 app 的命令执行器（`@Transactional`）。`SELECT ... FOR UPDATE` 只在仓储中。
- 资产状态只允许通过 `DiscountAsset` 聚合方法修改，流水状态只允许通过 `DiscountLedger` 方法修改。
- 已发布的报价/流水快照不可修改；历史用新增 `discount_ledger_entries` 保留。

## 关键文件

- 领域模型：`marketing-aggregation-domain/src/main/java/com/marketing/aggregation/{asset,pricing,ledger}/domain`
- 用例与 Facade：`marketing-aggregation-app/src/main/java/com/marketing/aggregation/{asset,pricing,ledger}/app`
- JDBC 仓储：`marketing-aggregation-infra/src/main/java/com/marketing/aggregation/{asset,pricing,ledger}/infrastructure/persistence`
- Flyway：`marketing-aggregation-main/src/main/resources/db/migration/V1__init_discount_engine.sql`
- 测试：`marketing-aggregation-main/src/test/java/com/marketing/aggregation/DiscountEngineIntegrationTests.java`（用可变 `MutableClock` 推进时间）

## 常用命令

```powershell
cd D:\project\ai-native\marketing-aggregation-engine
.\mvnw.cmd clean verify
.\mvnw.cmd -q -DskipTests package
java -jar marketing-aggregation-main\target\marketing-aggregation-main-0.1.0-SNAPSHOT.jar
.\scripts\smoke.cmd
```

默认端口 8090；服务启动后先查 `/actuator/health`。冒烟脚本需要服务已启动。当前总共 26 个测试。

## 当前已知缺口（不要误认为已实现）

- 单笔只使用一个权益；无叠加、互斥组、平台/商家分摊。
- 只支持整单退款；无部分退款、多次退款、自动超时释放/对账补偿。
- 只有券/折扣卡；无积分、余额、储值卡、券模板/领取/转赠。
- 仅内置 H2；MySQL 驱动、flyway-mysql 与迁移验证尚未接入。
- 无登录/服务鉴权、租户隔离、审计、限流、指标、管理后台。
- 营销活动玩法上下文不在此仓库；不要复制 `marketing-play-backend` 的 TCA/Canvas 设计到本仓库。
