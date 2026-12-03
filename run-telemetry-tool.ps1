$ErrorActionPreference = 'Stop'

$jarPath = Join-Path $PSScriptRoot 'eduhub-telemetry.jar'
if (Test-Path -LiteralPath $jarPath) {
    $envPath = Join-Path $PSScriptRoot '.env'
    if (-not (Test-Path -LiteralPath $envPath)) {
        throw "Không tìm thấy file cấu hình: $envPath"
    }
    if (-not (Get-Command java -ErrorAction SilentlyContinue)) {
        throw 'Không tìm thấy Java. Hãy cài Java 21 rồi chạy lại.'
    }

    $ollamaBaseUrl = 'http://localhost:11434'
    $ollamaLine = Get-Content -LiteralPath $envPath | Where-Object { $_ -match '^\s*OLLAMA_BASE_URL=' } | Select-Object -First 1
    if ($ollamaLine) {
        $ollamaBaseUrl = ($ollamaLine -replace '^\s*OLLAMA_BASE_URL=', '').Trim()
    }
    $ollamaTagsUrl = $ollamaBaseUrl.TrimEnd('/') + '/api/tags'
    try {
        Invoke-RestMethod -Uri $ollamaTagsUrl -Method Get -TimeoutSec 5 | Out-Null
    } catch {
        throw "Ollama chưa phản hồi tại $ollamaTagsUrl. Hãy khởi động Ollama trước khi chạy tool. Chi tiết: $($_.Exception.Message)"
    }

    Write-Host "Đang chạy $jarPath ..." -ForegroundColor Cyan
    Push-Location $PSScriptRoot
    try {
        & java -jar $jarPath
        if ($LASTEXITCODE -ne 0) {
            throw "Ứng dụng kết thúc với exit code $LASTEXITCODE."
        }
    } finally {
        Pop-Location
    }
    return
}

$stateFile = Join-Path $env:LOCALAPPDATA 'EduhubTelemetry\install-path.txt'
if (-not (Test-Path -LiteralPath $stateFile)) {
    throw 'Chưa tìm thấy vị trí cài đặt. Hãy chạy clone-telemetry-repo.ps1 và hoàn tất thiết lập trước.'
}

$installPath = (Get-Content -LiteralPath $stateFile -Raw).Trim()
$installedScript = Join-Path $installPath 'run-telemetry-tool.ps1'
if (-not (Test-Path -LiteralPath $installedScript)) {
    throw "Không tìm thấy script chạy tại $installedScript. Hãy chạy lại setup-telemetry-local.ps1."
}

Set-Location -LiteralPath $installPath
& $installedScript
