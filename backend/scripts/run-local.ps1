$ErrorActionPreference = "Stop"

$backendDir = Split-Path -Parent $PSScriptRoot
$rootDir = Split-Path -Parent $backendDir

$envFile = Join-Path $rootDir ".env"
$mavenWrapper = Join-Path $backendDir "mvnw.cmd"

Push-Location $backendDir

try {
    Get-Content $envFile | ForEach-Object {
        if ($_ -match '^([^#=]+)=(.*)$') {
            Set-Item -Path "Env:$($matches[1])" -Value $matches[2]
        }
    }

    Write-Host "Working directory: $(Get-Location)"
    Write-Host "Maven Wrapper: $mavenWrapper"

    & $mavenWrapper spring-boot:run

    if ($LASTEXITCODE -ne 0) {
        throw "Backend startup failed."
    }
}
finally {
    Pop-Location
}