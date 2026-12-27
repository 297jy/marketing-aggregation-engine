# API 说明

基础地址：`http://127.0.0.1:8090`，基础路径 `/api/v1`。请求和响应均为 JSON，金额均为**分**。

> 当前没有登录鉴权与租户隔离；`userId`、`orderId` 由调用方传入，仅适合本地开发/演示。接入生产前必须由网关或服务鉴权确定用户身份。

## 1. 发放权益

`POST /api/v1/benefits`，成功返回 `201`。

```json
{
  "ownerId": "user-1001",
  "type": "COUPON",
  "title": "满 100 减 20",
  "rule": {
    "kind": "FIXED_AMOUNT",
    "value": 2000,
    "maxDiscountCents": null
  },
  "minimumSpendCents": 10000,
  "productLine": "ride",
  "validFrom": "2026-12-01T00:00:00Z",
  "validUntil": "2026-12-31T23:59:59Z"
}
```

- `type`：`COUPON` 或 `CARD`。
- 比例减免示例：`{"kind":"PERCENTAGE","value":1500,"maxDiscountCents":3000}`，表示减原价 15%，最高减 30 元。
- 发放成功返回 `AssetView`，包含 `assetId`、`status`、创建/更新时间。`status` 对外可见值见下文。

## 2. 查询优惠券

### 我的券列表

`GET /api/v1/users/{userId}/coupons?status=AVAILABLE`

- `status` 可省略；可选 `AVAILABLE`、`LOCKED`、`USED`、`REVOKED`、`EXPIRED`。
- 返回数组；按 `validUntil` 升序、`assetId` 升序。

### 券详情

`GET /api/v1/users/{userId}/coupons/{assetId}`

- 不属于该用户或不是券时返回 `404 ASSET_NOT_FOUND`。

### 我的卡 / 通用权益

- `GET /api/v1/users/{userId}/cards?status=`：我的卡列表。
- `GET /api/v1/users/{userId}/benefits?type=COUPON&status=`：不区分券/卡的通用列表。
- `GET /api/v1/users/{userId}/benefits/{assetId}`：任意权益详情。

`AssetView` 示例：

```json
{
  "assetId": "f771145a-23cd-4cf8-8b99-342c34586cc4",
  "ownerId": "user-1001",
  "type": "COUPON",
  "title": "满 100 减 20",
  "rule": {"kind": "FIXED_AMOUNT", "value": 2000, "maxDiscountCents": null},
  "minimumSpendCents": 10000,
  "productLine": "ride",
  "validFrom": "2026-12-01T00:00:00Z",
  "validUntil": "2026-12-31T23:59:59Z",
  "status": "AVAILABLE",
  "createdAt": "2026-12-27T15:00:00Z",
  "updatedAt": "2026-12-27T15:00:00Z"
}
```

## 3. 结算页权益列表

`GET /api/v1/pricing/checkout-benefits?userId=user-1001&productLine=ride&originalAmountCents=15000`

返回该用户所有券/卡及可用性说明，不创建报价、不锁定资产。先用 `eligible` 倒序，再按 `estimatedDiscountCents` 倒序。

```json
[
  {
    "benefitId": "f771145a-23cd-4cf8-8b99-342c34586cc4",
    "type": "COUPON",
    "title": "满 100 减 20",
    "rule": {"kind": "FIXED_AMOUNT", "value": 2000, "maxDiscountCents": null},
    "minimumSpendCents": 10000,
    "productLine": "ride",
    "validFrom": "2026-12-01T00:00:00Z",
    "validUntil": "2026-12-31T23:59:59Z",
    "status": "AVAILABLE",
    "eligible": true,
    "reasonCode": null,
    "estimatedDiscountCents": 2000
  }
]
```

不可用原因码：

| reasonCode | 含义 |
| --- | --- |
| `ASSET_EXPIRED` | 已过期，或可用状态但查询时间已到有效期之后 |
| `ASSET_NOT_AVAILABLE` | 当前状态不是 `AVAILABLE`（如 `LOCKED`、`USED`、`REVOKED`） |
| `ASSET_NOT_YET_VALID` | 尚未到 `validFrom` |
| `ASSET_PRODUCT_LINE_MISMATCH` | 不适用于本次产品线 |
| `ASSET_BELOW_MINIMUM_SPEND` | 原价未达到最低消费 |
| `ASSET_ZERO_DISCOUNT` | 规则计算出的优惠额为 0 |

## 4. 优惠计算（询价）

`POST /api/v1/pricing/quotes`，成功返回 `201`。

```json
{
  "userId": "user-1001",
  "productLine": "ride",
  "originalAmountCents": 15000,
  "benefitId": "f771145a-23cd-4cf8-8b99-342c34586cc4"
}
```

- `benefitId` 可省略：自动选预计优惠最大的可用权益；没有可用权益也成功，优惠为 0。
- 指定了 `benefitId` 但不可用时返回 `422` 和对应原因码；不是该用户的权益时返回 `404 ASSET_NOT_FOUND`。
- 报价有效期取配置 `QUOTE_TTL`（默认 15 分钟）。询价不会锁定权益。

响应：

```json
{
  "quoteId": "f7d5a56b-e46c-4e00-a3ac-130a3b780900",
  "userId": "user-1001",
  "productLine": "ride",
  "originalAmountCents": 15000,
  "discountAmountCents": 2000,
  "payableAmountCents": 13000,
  "appliedDiscounts": [
    {
      "benefitId": "f771145a-23cd-4cf8-8b99-342c34586cc4",
      "benefitType": "COUPON",
      "title": "满 100 减 20",
      "discountKind": "FIXED_AMOUNT",
      "ruleValue": 2000,
      "maxDiscountCents": null,
      "discountAmountCents": 2000
    }
  ],
  "calculatedAt": "2026-12-27T15:00:00Z",
  "expiresAt": "2026-12-27T15:15:00Z"
}
```

`GET /api/v1/pricing/quotes/{quoteId}` 可查询已保存的报价快照。

## 5. 优惠流水生命周期

### 5.1 充值（订单派发落库）

`POST /api/v1/discount-ledgers/recharge`，成功返回 `201`。

```json
{
  "quoteId": "f7d5a56b-e46c-4e00-a3ac-130a3b780900",
  "orderId": "order-20261227-0001",
  "idempotencyKey": "dispatch-order-20261227-0001-v1"
}
```

效果：创建流水、保存报价金额与权益明细快照、把所用权益变为 `LOCKED`。这是“订单派发落库”，不是给用户余额充值。

可能失败：

- `QUOTE_EXPIRED`：报价已过期，需要重新询价；
- `ASSET_EXPIRED` / `ASSET_NOT_AVAILABLE` / 其他可用性原因码：报价后券已失效，充值失败；
- `ORDER_ALREADY_RECHARGED`：订单已有其他报价/幂等键的流水；
- `QUOTE_ALREADY_RECHARGED`：报价已被其他订单使用。

### 5.2 查询流水

`GET /api/v1/discount-ledgers/{orderId}`

响应 `LedgerView`：

```json
{
  "ledgerId": "2d0d6b74-16b3-482a-ac2b-7188a00ea9fb",
  "orderId": "order-20261227-0001",
  "quoteId": "f7d5a56b-e46c-4e00-a3ac-130a3b780900",
  "userId": "user-1001",
  "productLine": "ride",
  "originalAmountCents": 15000,
  "discountAmountCents": 2000,
  "payableAmountCents": 13000,
  "appliedDiscounts": [
    {
      "benefitId": "f771145a-23cd-4cf8-8b99-342c34586cc4",
      "benefitType": "COUPON",
      "title": "满 100 减 20",
      "discountKind": "FIXED_AMOUNT",
      "ruleValue": 2000,
      "maxDiscountCents": null,
      "discountAmountCents": 2000
    }
  ],
  "status": "PAID",
  "entries": [
    {"sequence": 1, "type": "RECHARGED", "reason": "ORDER_DISPATCHED", "occurredAt": "2026-12-27T15:00:10Z"},
    {"sequence": 2, "type": "PAID", "reason": null, "occurredAt": "2026-12-27T15:01:00Z"}
  ],
  "createdAt": "2026-12-27T15:00:10Z",
  "updatedAt": "2026-12-27T15:01:00Z"
}
```

### 5.3 撤销（充值后、支付前）

`POST /api/v1/discount-ledgers/{orderId}/revoke`

```json
{"idempotencyKey": "cancel-order-0001-v1", "reason": "order cancelled"}
```

状态 `RECHARGED -> REVOKED`，释放锁定的券/卡。已支付订单不可撤销，应走退款。同键重放无副作用。

### 5.4 支付

`POST /api/v1/discount-ledgers/{orderId}/pay`

```json
{"idempotencyKey": "pay-order-0001-v1"}
```

状态 `RECHARGED -> PAID`，核销锁定权益。支付不重新选券或计算优惠；即使券此时已过有效期，也按充值快照完成。

### 5.5 退款

`POST /api/v1/discount-ledgers/{orderId}/refund`

```json
{"idempotencyKey": "refund-order-0001-v1", "reason": "rider cancelled"}
```

状态 `PAID -> REFUNDED`，整单退款一次。券在退款时仍有效则回到 `AVAILABLE`，否则为 `EXPIRED`。当前不支持部分退款。

## 6. 错误响应

```json
{"code": "ASSET_EXPIRED", "message": "asset has expired: ...", "timestamp": "2026-12-27T15:00:00Z"}
```

HTTP 状态映射：

| HTTP | 错误码 |
| --- | --- |
| 400 | `VALIDATION_ERROR`、请求参数/JSON 解析错误 |
| 404 | `ASSET_NOT_FOUND`、`QUOTE_NOT_FOUND`、`LEDGER_NOT_FOUND` |
| 409 | `QUOTE_EXPIRED`、`ORDER_ALREADY_RECHARGED`、`QUOTE_ALREADY_RECHARGED`、`LEDGER_STATE_CONFLICT`、`IDEMPOTENCY_KEY_REUSED`、`CONCURRENT_MODIFICATION` |
| 422 | `ASSET_NOT_AVAILABLE`、`ASSET_EXPIRED`、`ASSET_NOT_YET_VALID`、`ASSET_PRODUCT_LINE_MISMATCH`、`ASSET_BELOW_MINIMUM_SPEND`、`ASSET_ZERO_DISCOUNT` |
| 500 | `INTERNAL_ERROR` |

业务错误码是稳定契约，`message` 仅用于诊断。
