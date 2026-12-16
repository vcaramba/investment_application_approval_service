param(
    [Parameter(Mandatory = $true)]
    $Requester,

    [string]$Title = "RabbitMQ normal flow",
    [string]$Description = "Testing notification delivery",
    [decimal]$Amount = 500
)

$ErrorActionPreference = "Stop"
$baseUrl = "http://localhost:8080"

# Get category
$categories = Invoke-RestMethod `
    -Uri "$baseUrl/api/v1/categories" `
    -Headers $Requester.Headers

$category = $categories |
    Where-Object { $_.name -eq "IT" } |
    Select-Object -First 1

if (-not $category) {
    throw "IT category not found."
}

# Get cost center
$centers = Invoke-RestMethod `
    -Uri "$baseUrl/api/v1/categories/$($category.id)/cost-centers" `
    -Headers $Requester.Headers

$center = $centers | Select-Object -First 1

if (-not $center) {
    throw "Cost center not found."
}

# Create investment application
$body = @{
    title = $Title
    description = $Description
    amount = $Amount
    currency = "EUR"
    categoryId = $category.id
    costCenterId = $center.id
} | ConvertTo-Json

Invoke-RestMethod `
    -Method Post `
    -Uri "$baseUrl/api/v1/applications" `
    -Headers $Requester.Headers `
    -WebSession $Requester.Session `
    -ContentType "application/json" `
    -Body $body

# Invoke: $normalIA = .\backend\scripts\new-test-ia.ps1 `
#    -Requester $requester `
#    -Title "RabbitMQ normal flow"