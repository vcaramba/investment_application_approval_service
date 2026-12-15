# Allow running scripts in the current session
Set-ExecutionPolicy -ExecutionPolicy RemoteSigned -Scope Process
$ErrorActionPreference = "Stop"

Push-Location $PSScriptRoot

try {
    Get-Content ..\.env | ForEach-Object {
        if ($_ -match '^([^#=]+)=(.*)$') {
            Set-Item -Path "Env:$($matches[1])" -Value $matches[2]
        }
    }

    .\mvnw.cmd spring-boot:run

    if ($LASTEXITCODE -ne 0) {
        throw "Backend startup failed."
    }
}
finally {
    Pop-Location
}