$ErrorActionPreference = 'Stop'
$targetUrl = if ($env:APP_BASE_URL) { $env:APP_BASE_URL } else { 'http://localhost' }
Invoke-RestMethod "$targetUrl/healthz"
Invoke-RestMethod "$targetUrl/api/v1/health"
Invoke-RestMethod "$targetUrl/actuator/health"
