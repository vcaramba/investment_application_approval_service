function New-ApiSession {
    param(
        [string]$Username,
        [string]$Password
    )

    $credentials = "${Username}:$Password"

    $encoded = [Convert]::ToBase64String(
        [Text.Encoding]::UTF8.GetBytes($credentials)
    )

    $headers = @{
        Authorization = "Basic $encoded"
    }

    $session = New-Object Microsoft.PowerShell.Commands.WebRequestSession

    $csrf = Invoke-RestMethod `
        -Uri "http://localhost:8080/api/v1/csrf" `
        -Headers $headers `
        -WebSession $session

    $headers[$csrf.headerName] = $csrf.token

    return [PSCustomObject]@{
        Headers = $headers
        Session = $session
    }
}