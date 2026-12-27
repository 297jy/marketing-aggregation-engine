# 架构设计

## 1. 目标与边界

本项目解决两类问题：

1. 在交易发生前，按照用户已拥有的权益和当前交易上下文给出**可解释的优惠报价**；
2. 在交易推进过程中，用**优惠流水**把“报价时承诺的优惠”变成“订单实际使用的优惠”，避免因券失效、状态变化导致预估和完单价格不一致。

本项目负责：

- 用户优惠资产（券、折扣卡）的状态与生命周期；
- 优惠计算、明细快照、结算页可用性解释；
- 优惠流水：查询报价 → 充值（订单派发落库）→ 撤销 / 支付 → 退款。

本项目不负责：

- 抽奖、签到、Canvas 编排等营销玩法（在 `marketing-play-backend`）；
- 活动运营后台、审批、模板配置（后续独立上下文）；
- 支付渠道、订单系统、用户中心本身；
- 复杂的平台补贴、商家分摊、税费、计价引擎。

## 2. 上下文地图

```mermaid
flowchart LR
    PLAY[营销活动玩法<br/>marketing-play-backend] -->|AssetFacade / POST benefits| ASSET
    TRADE[交易/订单/结算] -->|QuoteFacade| PRICING
    TRADE -->|DiscountLedgerFacade| LEDGER
    PRICING -->|AssetFacade 只读查询| ASSET
    LEDGER -->|QuoteFacade 读取快照| PRICING
    LEDGER -->|AssetFacade 锁定/释放/核销/返还| ASSET
```

| 上下文 | 拥有的数据/聚合 | 对外契约 | 不负责 |
| --- | --- | --- | --- |
| `asset` | `DiscountAsset`、券/卡状态、锁定与核销引用 | `AssetFacade` | 选最优券、算订单优惠、支付 |
| `pricing` | `DiscountQuote` 不可变报价快照 | `QuoteFacade` | 锁定资产、改资产状态、订单状态 |
| `ledger` | `DiscountLedger`、流水明细、订单优惠快照 | `DiscountLedgerFacade` | 重新选券、重新算优惠、直接写资产表 |

跨上下文只通过 `client` 模块的 Facade/DTO 协作；它们不访问对方的聚合或仓储，也不做分布式事务。当前部署是模块化单体，Facade 调用在同一个本地事务内完成。

## 3. 聚合与状态机

### 3.1 DiscountAsset（资产聚合）

字段：资产 ID、用户 ID、类型（`COUPON` / `CARD`）、标题、优惠规则、最低消费、适用产品线、有效期、状态、锁定引用、核销引用、时间戳。

```text
                 lock(quoteId)                consume(quoteId)
   AVAILABLE ─────────────────► LOCKED ────────────────────────► USED
       ▲                         │                                  │
       │ release(quoteId)        │ restoreAfterRefund(quoteId)      │
       └─────────────────────────┘                                  │
                         (仅释放锁定)                               ▼
                                                      AVAILABLE（未过期时） / EXPIRED（已过期时）
```

- 只有 `AVAILABLE` 且在有效期内可以 `lock`；同一 `quoteId` 重复 `lock` 幂等。
- `release`、`consume`、`restoreAfterRefund` 都要求引用匹配，不能操作其他报价持有的资产。
- `consume` 不检查当前时间是否已过 `validUntil`：一旦锁定成功，支付按已锁定价格核销。
- `restoreAfterRefund` 根据退款时是否仍在有效期内决定回到 `AVAILABLE` 或 `EXPIRED`。
- 查询时 `AVAILABLE` 但已过期的资产显示为 `EXPIRED`，查询本身不写库。

### 3.2 DiscountQuote（报价快照）

`DiscountQuote` 是只读的值对象，保存原价、折扣金额、应付金额、固化明细（资产 ID/类型/标题/规则/优惠金额）、`calculatedAt`、`expiresAt`。

不变式：

- `originalAmount = discountAmount + payableAmount`；
- `discountAmount` 等于明细之和；
- `expiresAt > calculatedAt`；
- 报价最多一个应用权益。

`DiscountPricingService` 是纯 Java 无状态领域服务。它按以下顺序判断权益是否可用，返回对应原因码：

1. 状态为 `EXPIRED` 或可用状态但已过期 → `ASSET_EXPIRED`
2. 非 `AVAILABLE` → `ASSET_NOT_AVAILABLE`
3. 未到 `validFrom` → `ASSET_NOT_YET_VALID`
4. 产品线不匹配 → `ASSET_PRODUCT_LINE_MISMATCH`
5. 原价低于最低消费 → `ASSET_BELOW_MINIMUM_SPEND`

未指定权益时，在所有可用候选中选择预计优惠额最大的一个；并列时按有效期较晚、资产 ID 字典序较大稳定决胜。指定了不可用权益时直接抛对应错误码，不回退到其他权益。

### 3.3 DiscountLedger（优惠流水聚合）

```text
                  revoke(key)             pay(key)
   RECHARGED ───────────────────► REVOKED
       │
       └──────────────────────────► PAID ───── refund(key) ─────► REFUNDED
```

- `RECHARGED`：订单派发时由 `recharge` 创建；已有锁定的权益。
- `REVOKED`：撤销充值，释放已锁定的权益；终态。
- `PAID`：支付后核销权益。
- `REFUNDED`：整单退款后冲正；只允许从 `PAID` 进入。
- 每次迁移追加一条 `LedgerEntry`（从 1 开始递增）。同键重放同动作直接返回当前聚合，不追加明细。
- 同键用于另一种动作抛 `IDEMPOTENCY_KEY_REUSED`；状态不允许则抛 `LEDGER_STATE_CONFLICT`。
- 操作顺序固定：先对流水行加锁并判断是否需要迁移；只有真实迁移时才通过 `AssetFacade` 改资产，再保存流水状态和明细。

## 4. 为什么可以避免预估/完单价格不一致

### 4.1 报价不承诺

询价只计算并保存报价，不占用券。报价过期后不能充值。报价过期前若券被其他订单占用、已过期或不再满足条件，充值在锁定资产时失败，不产生流水，也不会悄悄改价。

### 4.2 充值建立承诺

`recharge` 在同一个本地事务中：

1. 校验报价存在、未过期、未被其他订单充值；
2. 对流水涉及的每项资产 `SELECT ... FOR UPDATE`；
3. 调用领域方法锁定资产并更新状态；
4. 写入 `discount_ledgers` 和快照明细/首条流水。

任何一步失败都会回滚事务，不会留下“半锁定的券”或“无锁定的流水”。`order_id`、`quote_id` 唯一约束兜底并发重复充值。

### 4.3 支付只认流水快照

`pay` 不调用定价服务，只加载流水及其固化金额，将锁定资产核销为 `USED`。因此：

- 券在充值后过期：仍按充值时的优惠金额支付；
- 券在充值后因其他订单尝试占用：资产已 `LOCKED` 且引用匹配，其他引用无法锁定或核销；
- 支付重复请求：同键不重复核销、不重复写明细。

### 4.4 撤销和退款明确恢复语义

- 未支付撤销：释放锁，券可再次用于其他订单。
- 已支付退款：整单退款写 `REFUNDED`；券在有效期内回到 `AVAILABLE`，过期则 `EXPIRED`。

## 5. 事务与并发

- 应用层命令执行器标注 `@Transactional`；`SELECT ... FOR UPDATE` 在 JDBC 仓储中。
- 资产行锁保护资产状态迁移；流水按 `order_id` 行锁保护状态迁移。
- 加权顺序：流水充值先锁资产再插入流水；撤销/支付/退款先锁流水行再锁资产行。不会出现同一订单内两个反向顺序的加锁。
- 唯一约束：`discount_ledgers.order_id`、`discount_ledgers.quote_id`、`(ledger_id, idempotency_key)` 等。
- 竞争失败的充值事务回滚；已成功的订单重放会读取已有流水。

未实现：分布式锁、跨服务事务、重试队列、自动清理超时未支付充值。订单取消/超时目前需要调用方显式调用撤销。

## 6. 幂等规则

| 动作 | 请求键 | 重复请求行为 | 不同键重复 |
| --- | --- | --- | --- |
| 充值 | `idempotencyKey`（流水第一条明细） | 同订单、同报价、同键返回原流水 | `ORDER_ALREADY_RECHARGED` 或 `QUOTE_ALREADY_RECHARGED` |
| 撤销 | `idempotencyKey` | 同键返回当前流水，不再释放资产 | 状态冲突 |
| 支付 | `idempotencyKey` | 同键返回当前流水，不再核销 | 状态冲突 |
| 退款 | `idempotencyKey` | 同键返回当前流水，不再返还 | 状态冲突 |

任何键在整个流水内只能对应一种动作，重用于其他动作返回 `IDEMPOTENCY_KEY_REUSED`。

## 7. 扩展约束

- 新增优惠类型：扩展 `DiscountRule` 或引入新的领域策略；不要绕过 `DiscountPricingService` 在 Controller 里算优惠。
- 新增资产类型：扩展 `BenefitType` 和 `DiscountAsset` 的不变量；不要从其他上下文直接改资产表。
- 新增业务动作：先确定是 `ledger` 的状态迁移还是独立用例；必须同时设计幂等和非法迁移拒绝。
- 引入多券叠加前需要产品明确互斥组、排序、分摊、封顶与退款返还规则；当前模型没有这些规则，不要静默叠加。
- 引入部分退款前需要定义按比例冲正、金额舍入、权益是否返还及多次退款的状态；当前 `refund` 只能整单一次。
- 任何金额变化必须保留原报价/流水快照；禁止在支付时“重新计算更准的价格”。
