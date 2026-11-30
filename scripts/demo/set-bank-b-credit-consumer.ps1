param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("true", "false")]
    [string]$Enabled
)

$ErrorActionPreference = "Stop"

$repoRoot = (Resolve-Path (Join-Path $PSScriptRoot "../..")).Path

$previousValue = [Environment]::GetEnvironmentVariable(
    "PAYMENT_B_CREDIT_CONSUMER_ENABLED",
    "Process"
)

Push-Location $repoRoot

try {
    # Override Compose interpolation only for this command.
    [Environment]::SetEnvironmentVariable(
        "PAYMENT_B_CREDIT_CONSUMER_ENABLED",
        $Enabled,
        "Process"
    )

    Write-Host ""
    Write-Host "Bank B credit consumer: $Enabled" -ForegroundColor Cyan
    Write-Host "Recreating Payment Service B..." -ForegroundColor Yellow

    & docker compose up -d --force-recreate payment-service-b

    if ($LASTEXITCODE -ne 0) {
        throw "Payment Service B could not be recreated."
    }

    $actualValue = (
        & docker compose exec -T payment-service-b printenv PAYMENT_B_CREDIT_CONSUMER_ENABLED |
        Out-String
    ).Trim()

    if ($LASTEXITCODE -ne 0) {
        throw "Could not verify the consumer configuration."
    }

    if ($actualValue -ne $Enabled) {
        throw "Configuration mismatch. Expected: $Enabled, Actual: $actualValue"
    }

    Write-Host ""
    Write-Host "Consumer configuration verified: $actualValue" -ForegroundColor Green

    & docker compose ps payment-service-b
}
finally {
    # Restore the PowerShell process environment.
    # The recreated container keeps the value passed to Docker Compose.
    [Environment]::SetEnvironmentVariable(
        "PAYMENT_B_CREDIT_CONSUMER_ENABLED",
        $previousValue,
        "Process"
    )

    Pop-Location
}
