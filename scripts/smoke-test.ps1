# End-to-end check against a running stack (docker compose up). Goes through the gateway.
# Usage: .\scripts\smoke-test.ps1 [-Gateway http://localhost:8080]
param([string]$Gateway = "http://localhost:8080")
$ErrorActionPreference = "Stop"

function Step($text) { Write-Host "`n== $text" -ForegroundColor Cyan }
function Check($cond, $text) {
    if (-not $cond) { Write-Host "FAIL: $text" -ForegroundColor Red; exit 1 }
    Write-Host "ok   $text" -ForegroundColor Green
}

Step "Merchants"
$merchants = Invoke-RestMethod "$Gateway/api/merchants"
Check ($merchants.Count -ge 4) "$($merchants.Count) merchants seeded"

Step "Create KHQR (with Idempotency-Key)"
$key = [guid]::NewGuid().ToString()
$headers = @{ "Idempotency-Key" = $key; "X-Merchant-Id" = "M-1001" }
$body = @{ merchantId = "M-1001"; amount = 2.5; currency = "USD" } | ConvertTo-Json
$p = Invoke-RestMethod -Method Post "$Gateway/api/payments/qr" -Headers $headers -ContentType "application/json" -Body $body
Check ($p.status -eq "PENDING") "payment $($p.id) is PENDING"
Check ($p.qrString.StartsWith("000201")) "QR starts with payload format 000201"
$again = Invoke-RestMethod -Method Post "$Gateway/api/payments/qr" -Headers $headers -ContentType "application/json" -Body $body
Check ($again.id -eq $p.id) "retry with the same Idempotency-Key returns the same payment"

Step "Reject a forged callback"
$forged = @{ md5 = $p.md5; transactionRef = "FAKE-1"; amount = 2.5; currency = "USD"; paidAt = (Get-Date).ToUniversalTime().ToString("o") } | ConvertTo-Json
try {
    Invoke-RestMethod -Method Post "$Gateway/api/payments/callback" -Headers @{ "X-Bakong-Signature" = "00" } -ContentType "application/json" -Body $forged | Out-Null
    Check $false "forged callback should be rejected"
} catch {
    Check ($_.Exception.Response.StatusCode.value__ -eq 401) "forged callback rejected with 401"
}

Step "Customer pays (sandbox bank callback)"
$r = Invoke-RestMethod -Method Post "$Gateway/api/sandbox/pay/$($p.md5)"
Check ($r.result -eq "ACCEPTED") "callback accepted: $($r.transactionRef)"
$s = Invoke-RestMethod "$Gateway/api/payments/qr/$($p.md5)/status"
Check ($s.status -eq "PAID") "status endpoint says PAID"

Step "Pay QRs for a flaky (M-1003) and a down (M-1004) merchant"
foreach ($m in @("M-1003", "M-1004", "M-1002")) {
    $b = @{ merchantId = $m; amount = 10000; currency = "KHR" } | ConvertTo-Json
    $q = Invoke-RestMethod -Method Post "$Gateway/api/payments/qr" -ContentType "application/json" -Body $b
    Invoke-RestMethod -Method Post "$Gateway/api/sandbox/pay/$($q.md5)" | Out-Null
}
Check $true "3 more payments made"

Step "Ledger receives the events"
$today = (Get-Date).ToUniversalTime().AddHours(7).ToString("yyyy-MM-dd")
$deadline = (Get-Date).AddSeconds(20)
do {
    Start-Sleep -Milliseconds 500
    $day = Invoke-RestMethod "$Gateway/api/settlements/days/$today"
} until ($day.ledgerCount -ge 4 -or (Get-Date) -gt $deadline)
Check ($day.ledgerCount -ge 4) "ledger has $($day.ledgerCount) payments for $today"

Step "Reconcile against a sandbox bank statement"
$st = Invoke-RestMethod -Method Post "$Gateway/api/settlements/sandbox/statements/$today"
Check ($st.imported -ge 1) "imported $($st.imported) statement lines"
$rep = Invoke-RestMethod -Method Post "$Gateway/api/settlements/reports/$today/run"
Check ($rep.matchedCount -ge 1) "matched $($rep.matchedCount), discrepancies $($rep.discrepancyCount)"
Check ($rep.discrepancyCount -ge 1) "injected discrepancies were found"
Check ($rep.payouts.Count -ge 1) "$($rep.payouts.Count) merchant payout line(s)"

Step "Webhooks: delivered, retried, parked (takes ~20 s)"
$deadline = (Get-Date).AddSeconds(45)
do {
    Start-Sleep -Seconds 2
    $d = Invoke-RestMethod "$Gateway/api/notifications/deliveries"
    $parked = (Invoke-RestMethod "$Gateway/api/notifications/parking-lot").messages
    $flakyOk = @($d | Where-Object { $_.merchantId -eq "M-1003" -and $_.outcome -eq "DELIVERED" }).Count
} until (($parked -ge 1 -and $flakyOk -ge 1) -or (Get-Date) -gt $deadline)
Check (@($d | Where-Object { $_.merchantId -eq "M-1001" -and $_.outcome -eq "DELIVERED" }).Count -ge 1) "M-1001 webhook delivered first time"
Check ($flakyOk -ge 1) "M-1003 webhook delivered after retries"
Check ($parked -ge 1) "M-1004 webhook parked after max attempts ($parked in parking lot)"

Write-Host "`nAll checks passed." -ForegroundColor Green
