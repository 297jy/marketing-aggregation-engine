param(
    [string]$BaseUrl = "http://127.0.0.1:8090"
)

$ErrorActionPreference = "Stop"

function Invoke-JsonPost {
    param([string]$Path, [object]$Payload)
    $json = $Payload | ConvertTo-Json -Depth 8
    $bytes = [System.Text.Encoding]::UTF8.GetBytes($json)
    Invoke-RestMethod -Method Post -Uri ($BaseUrl + $Path) -ContentType "application/json; charset=utf-8" -Body $bytes
}

$health = Invoke-RestMethod -Method Get -Uri ($BaseUrl + "/actuator/health")
if ($health.status -ne "UP") {
    throw "Service health is not UP: $($health.status)"
}

$suffix = [Guid]::NewGuid().ToString("N").Substring(0, 8)
$user = "smoke-user-$suffix"
$order = "smoke-order-$suffix"
$now = (Get-Date).ToUniversalTime()

$asset = Invoke-JsonPost "/api/v1/benefits" @{
    ownerId = $user
    type = "COUPON"
    title = "Ride 20 off over 100"
    rule = @{ kind = "FIXED_AMOUNT"; value = 2000; maxDiscountCents = $null }
    minimumSpendCents = 10000
    productLine = "ride"
    validFrom = $now.AddHours(-1).ToString("o")
    validUntil = $now.AddHours(4).ToString("o")
}
if ($asset.status -ne "AVAILABLE") { throw "Unexpected issued status: $($asset.status)" }

$coupons = @(Invoke-RestMethod -Method Get -Uri ("$BaseUrl/api/v1/users/$user/coupons"))
if ($coupons.Count -ne 1) { throw "Expected one coupon, got $($coupons.Count)" }

$detail = Invoke-RestMethod -Method Get -Uri ("$BaseUrl/api/v1/users/$user/coupons/$($asset.assetId)")
if ($detail.assetId -ne $asset.assetId) { throw "Coupon detail mismatch" }

$checkout = @(Invoke-RestMethod -Method Get -Uri ("$BaseUrl/api/v1/pricing/checkout-benefits?userId=$user&productLine=ride&originalAmountCents=15000"))
if ($checkout.Count -ne 1 -or -not $checkout[0].eligible -or $checkout[0].estimatedDiscountCents -ne 2000) {
    throw "Unexpected checkout benefits"
}

$quote = Invoke-JsonPost "/api/v1/pricing/quotes" @{
    userId = $user
    productLine = "ride"
    originalAmountCents = 15000
    benefitId = $asset.assetId
}
if ($quote.discountAmountCents -ne 2000 -or $quote.payableAmountCents -ne 13000) {
    throw "Unexpected quote amounts"
}

$recharged = Invoke-JsonPost "/api/v1/discount-ledgers/recharge" @{
    quoteId = $quote.quoteId
    orderId = $order
    idempotencyKey = "smoke-recharge-$suffix"
}
if ($recharged.status -ne "RECHARGED" -or $recharged.payableAmountCents -ne 13000) {
    throw "Unexpected recharge result"
}

$paid = Invoke-JsonPost "/api/v1/discount-ledgers/$order/pay" @{
    idempotencyKey = "smoke-pay-$suffix"
}
if ($paid.status -ne "PAID" -or $paid.entries.Count -ne 2) {
    throw "Unexpected payment result"
}

$refunded = Invoke-JsonPost "/api/v1/discount-ledgers/$order/refund" @{
    idempotencyKey = "smoke-refund-$suffix"
    reason = "smoke full refund"
}
if ($refunded.status -ne "REFUNDED" -or $refunded.entries.Count -ne 3) {
    throw "Unexpected refund result"
}

$ledger = Invoke-RestMethod -Method Get -Uri ("$BaseUrl/api/v1/discount-ledgers/$order")
$timeline = ($ledger.entries | ForEach-Object { $_.type }) -join " -> "
if ($timeline -ne "RECHARGED -> PAID -> REFUNDED") {
    throw "Unexpected ledger timeline: $timeline"
}

Write-Output "PASS: coupon=$($asset.assetId)"
Write-Output "PASS: quote=$($quote.quoteId) original=15000 discount=2000 payable=13000"
Write-Output "PASS: order=$order ledger=$($ledger.ledgerId) timeline=$timeline"
