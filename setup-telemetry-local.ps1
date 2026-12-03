param(
    [string]$RepoPath = $PSScriptRoot
)

$ErrorActionPreference = 'Stop'
$RepoPath = (Resolve-Path -LiteralPath $RepoPath).Path
$examplePath = Join-Path $RepoPath '.env.example'
$envPath = Join-Path $RepoPath '.env'
$runtimeTemplate = Join-Path $PSScriptRoot 'start-telemetry-local.ps1'

if (-not (Test-Path -LiteralPath $examplePath)) {
    throw "Không tìm thấy file mẫu cấu hình: $examplePath"
}
if (Test-Path -LiteralPath $envPath) {
    throw "File .env đã tồn tại tại $envPath; giữ nguyên file hiện có và không ghi đè."
}
if (-not (Test-Path -LiteralPath $runtimeTemplate)) {
    throw "Không tìm thấy script chạy mẫu: $runtimeTemplate"
}

Copy-Item -LiteralPath $examplePath -Destination $envPath

$keys = @('SERVER_PORT', 'DB_PASSWORD', 'OLLAMA_DEFAULT_MODEL')
$values = @('', '', '')
$selected = 0
while ($true) {
    Clear-Host
    Write-Host 'Nhập các giá trị cấu hình (.env):' -ForegroundColor Cyan
    Write-Host 'Dùng ↑/↓ để chọn dòng, Enter để nhập giá trị.'
    for ($i = 0; $i -lt $keys.Count; $i++) {
        $marker = if ($i -eq $selected) { '>' } else { ' ' }
        Write-Host "$marker $($keys[$i])=$($values[$i])"
    }

    $key = [Console]::ReadKey($true)
    switch ($key.Key) {
        'UpArrow' { $selected = ($selected - 1 + $keys.Count) % $keys.Count }
        'DownArrow' { $selected = ($selected + 1) % $keys.Count }
        'Enter' {
            $value = (Read-Host "Giá trị cho $($keys[$selected])").Trim()
            if ($keys[$selected] -eq 'SERVER_PORT') {
                $portNumber = 0
                $validPort = [int]::TryParse($value, [ref]$portNumber) -and $portNumber -ge 1 -and $portNumber -le 65535
                if (-not $validPort) {
                    Write-Host 'SERVER_PORT phải là số từ 1 đến 65535.' -ForegroundColor Yellow
                    Start-Sleep -Seconds 2
                    continue
                }
            }
            if ($keys[$selected] -eq 'OLLAMA_DEFAULT_MODEL' -and [string]::IsNullOrWhiteSpace($value)) {
                Write-Host 'OLLAMA_DEFAULT_MODEL không được để trống.' -ForegroundColor Yellow
                Start-Sleep -Seconds 2
                continue
            }

            $values[$selected] = $value
            if ($selected -eq ($keys.Count - 1)) {
                $finished = $true
            } else {
                $selected++
            }
        }
    }
    if ($finished) { break }
}

$lines = [IO.File]::ReadAllLines($envPath)
for ($i = 0; $i -lt $lines.Length; $i++) {
    foreach ($j in 0..($keys.Count - 1)) {
        if ($lines[$i].StartsWith("$($keys[$j])=")) {
            $lines[$i] = "$($keys[$j])=$($values[$j])"
        }
    }
}
[IO.File]::WriteAllLines($envPath, $lines, [Text.UTF8Encoding]::new($false))

$drives = @(Get-PSDrive -PSProvider FileSystem | Sort-Object Name)
if ($drives.Count -eq 0) {
    throw 'Không tìm thấy ổ đĩa để lưu file JAR.'
}
$selected = 0
while ($true) {
    Clear-Host
    Write-Host 'Chọn ổ đĩa lưu file JAR (↑/↓, Enter):' -ForegroundColor Cyan
    for ($i = 0; $i -lt $drives.Count; $i++) {
        $marker = if ($i -eq $selected) { '>' } else { ' ' }
        Write-Host "$marker $($drives[$i].Name):\"
    }

    $key = [Console]::ReadKey($true)
    switch ($key.Key) {
        'UpArrow' { $selected = ($selected - 1 + $drives.Count) % $drives.Count }
        'DownArrow' { $selected = ($selected + 1) % $drives.Count }
        'Enter' { $driveRoot = $drives[$selected].Root; break }
    }
    if ($key.Key -eq 'Enter') { break }
}

$installPath = Join-Path $driveRoot 'EduhubTelemetry'
New-Item -ItemType Directory -Path $installPath -Force | Out-Null

$mavenWrapper = Join-Path $RepoPath 'mvnw.cmd'
if (-not (Test-Path -LiteralPath $mavenWrapper)) {
    throw "Không tìm thấy Maven Wrapper: $mavenWrapper"
}
Write-Host 'Đang build JAR (không chạy ứng dụng)...' -ForegroundColor Cyan
Push-Location $RepoPath
try {
    & $mavenWrapper -DskipTests package
    if ($LASTEXITCODE -ne 0) {
        throw "Build thất bại (exit code $LASTEXITCODE)."
    }
} finally {
    Pop-Location
}

$jar = Get-ChildItem -LiteralPath (Join-Path $RepoPath 'target') -Filter '*.jar' |
    Where-Object { $_.Name -notlike '*.original' } |
    Sort-Object LastWriteTime -Descending |
    Select-Object -First 1
if (-not $jar) {
    throw 'Build hoàn tất nhưng không tìm thấy file JAR trong target.'
}

Copy-Item -LiteralPath $jar.FullName -Destination (Join-Path $installPath 'eduhub-telemetry.jar') -Force
Copy-Item -LiteralPath $envPath -Destination (Join-Path $installPath '.env') -Force
Copy-Item -LiteralPath $runtimeTemplate -Destination (Join-Path $installPath 'run-telemetry-tool.ps1') -Force

$statePath = Join-Path $env:LOCALAPPDATA 'EduhubTelemetry'
New-Item -ItemType Directory -Path $statePath -Force | Out-Null
[IO.File]::WriteAllText(
    (Join-Path $statePath 'install-path.txt'),
    $installPath,
    [Text.UTF8Encoding]::new($false)
)

Write-Host "Hoàn tất. JAR và cấu hình đã được lưu tại: $installPath" -ForegroundColor Green
