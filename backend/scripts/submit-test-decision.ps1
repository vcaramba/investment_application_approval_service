param(
    [Parameter(Mandatory = $true)]
    $Approver,

    [Parameter(Mandatory = $true)]
    [long]$ApplicationId,

    [ValidateSet("APPROVE", "REJECT")]
    [string]$Decision = "APPROVE",

    [string]$Comment = "Integration smoke test"
)

$ErrorActionPreference = "Stop"

$body = @{
    decision = $Decision
    comment = $Comment
} | ConvertTo-Json

Invoke-RestMethod `
    -Method Post `
    -Uri "http://localhost:8080/api/v1/applications/$ApplicationId/decisions" `
    -Headers $Approver.Headers `
    -WebSession $Approver.Session `
    -ContentType "application/json" `
    -Body $body

# $result = .\backend\scripts\submit-test-decision.ps1 `
#    -Approver $approver `
#    -ApplicationId $normalIA.id