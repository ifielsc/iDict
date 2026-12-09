# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
param([ValidateSet('configure','start','stop','restart','status','logs','service-install','service-start','service-stop','service-status','service-remove')][string]$Action = 'status')
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = [Text.UTF8Encoding]::new($false)
$bundle = [IO.Path]::GetFullPath((Split-Path -Parent $PSScriptRoot))
$dataRoot = if ($env:IDICT_HOME) { [IO.Path]::GetFullPath($env:IDICT_HOME) } else { Join-Path (Split-Path $bundle) 'idict-data' }
if ($dataRoot -eq $bundle -or $dataRoot.StartsWith($bundle + '\', [StringComparison]::OrdinalIgnoreCase)) { throw 'IDICT_HOME must be outside the release folder / 数据目录必须在安装包外。' }
if ($dataRoot -match '[\r\n"%]') { throw 'Unsupported data path / 数据目录含不支持的字符。' }
for ($item = $dataRoot; $item; $item = Split-Path -Parent $item) {
    if ((Test-Path -LiteralPath $item) -and ((Get-Item -Force -LiteralPath $item).Attributes -band [IO.FileAttributes]::ReparsePoint)) { throw 'Data paths cannot contain junctions / 数据目录不能使用链接。' }
}
$env:IDICT_HOME = $dataRoot.Replace('\','/')
if ($Action.StartsWith('service-')) { & (Join-Path $PSScriptRoot 'service.ps1') -Action $Action.Substring(8) -Bundle $bundle -DataRoot $dataRoot; exit $LASTEXITCODE }
$pidPath = Join-Path $dataRoot 'native-process.json'
$log = Join-Path $dataRoot 'logs/idict.log'
function Say([string]$English, [string]$Chinese) { if ($env:IDICT_LANG -eq 'en') { Write-Host $English } else { Write-Host $Chinese } }
function Assert-Unmanaged {
    if (Test-Path -LiteralPath (Join-Path $dataRoot '.service-owner')) { throw 'Use the registered service controller / 请通过已注册服务管理。' }
}
function Get-OwnedProcess {
    if (-not (Test-Path -LiteralPath $pidPath)) { return $null }
    $record = Get-Content -Raw -LiteralPath $pidPath | ConvertFrom-Json
    $process = Get-CimInstance Win32_Process -Filter "ProcessId = $([int]$record.pid)"
    if (-not $process) { return $null }
    if ($process.CreationDate.ToUniversalTime().ToString('o') -ne $record.created -or $process.ExecutablePath -ne $record.executable -or
        -not $process.CommandLine.Contains('"-Didict.native.home=' + $dataRoot + '"')) { throw 'PID ownership mismatch; no signal sent / 进程身份不符，未发送信号。' }
    return $process
}
function Stop-OwnedProcess {
    $process = Get-OwnedProcess
    if (-not $process) { Say 'Already stopped.' '已经停止。'; return }
    # Attach from a hidden helper so Ctrl+C cannot reach the caller's console.
    $arguments = @('-NoProfile','-ExecutionPolicy','Bypass','-File',('"' + (Join-Path $PSScriptRoot 'signal-stop.ps1') + '"'),'-ProcessId',$process.ProcessId,'-Created',('"' + $process.CreationDate.ToUniversalTime().ToString('o') + '"'),'-DataRoot',('"' + $dataRoot + '"'))
    $helper = Start-Process powershell.exe -ArgumentList $arguments -WindowStyle Hidden -Wait -PassThru
    if ($helper.ExitCode -ne 0) { throw 'Graceful signal failed; process retained / 停止信号失败，保留进程。' }
    for ($attempt=0; $attempt -lt 120; $attempt++) {
        if (-not (Get-OwnedProcess)) { Say 'Stopped; data retained.' '已停止，数据保留。'; return }
        Start-Sleep -Seconds 1
    }
    throw 'Shutdown timed out; no forced kill / 停止超时，未强制结束。'
}
Assert-Unmanaged
if ($Action -eq 'configure') {
    & (Join-Path $PSScriptRoot 'configure.ps1') -Bundle $bundle -DataRoot $dataRoot
    exit 0
}
if (-not (Test-Path -LiteralPath (Join-Path $dataRoot 'config/application.yml'))) {
    if ($Action -in @('stop','status')) { Say 'STOPPED' '已停止'; if ($Action -eq 'status') { exit 3 }; exit 0 }
    throw 'Run idict.cmd configure first / 请先执行 idict.cmd configure。'
}
if ($Action -eq 'logs') { Get-Content -LiteralPath $log -Tail 100 -Wait; exit 0 }
$lock = [IO.File]::Open((Join-Path $dataRoot '.native-control.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
try {
    Assert-Unmanaged
    if ($Action -eq 'status') {
        $process = Get-OwnedProcess
        if ($process) { Say "RUNNING (PID $($process.ProcessId))" "正在运行（PID $($process.ProcessId)）"; exit 0 }
        Say 'STOPPED' '已停止'; exit 3
    }
    if ($Action -in @('stop','restart')) { Stop-OwnedProcess; if ($Action -eq 'stop') { exit 0 } }
    if (Get-OwnedProcess) { Say 'Already running.' '已经运行。'; exit 0 }
    $java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } else { (Get-Command java.exe -ErrorAction Stop).Source }
    if ((& $java --version | Out-String) -notmatch '(?m)^(openjdk|java) 21[. ]') { throw 'Java 21 is required / 需要 Java 21。' }
    $session = [guid]::NewGuid().ToString('N')
    $arguments = @("-Didict.native.home=$dataRoot", ('-Dloader.path=' + ([uri](Join-Path $dataRoot 'drivers/')).AbsoluteUri),'-jar',(Join-Path $bundle 'idict-starter-1.1.0.jar'),
        ('--spring.config.additional-location=' + ([uri](Join-Path $dataRoot 'config/application.yml')).AbsoluteUri + ',optional:' + ([uri](Join-Path $dataRoot 'secrets/bootstrap.properties')).AbsoluteUri),
        ('--logging.config=' + ([uri](Join-Path $PSScriptRoot 'logging.xml')).AbsoluteUri),"--idict.launch-id=$session")
    $process = Start-Process -FilePath $java -ArgumentList ($arguments | ForEach-Object { '"' + $_ + '"' }) -WorkingDirectory $dataRoot -WindowStyle Hidden -PassThru
    $identity = Get-CimInstance Win32_Process -Filter "ProcessId = $($process.Id)"
    if (-not $identity) { throw 'Application exited; inspect logs / 应用已退出，请查看日志。' }
    @{pid=$process.Id; created=$identity.CreationDate.ToUniversalTime().ToString('o'); executable=$identity.ExecutablePath} | ConvertTo-Json | Set-Content -LiteralPath $pidPath -Encoding UTF8
    for ($attempt=0; $attempt -lt 120; $attempt++) {
        if (-not (Get-OwnedProcess)) { throw 'Application exited; inspect logs / 应用已退出，请查看日志。' }
        if ((Test-Path -LiteralPath $log) -and (Select-String -LiteralPath $log -SimpleMatch "[launch=$session]" | Where-Object { $_.Line.Contains('iDict initialized;') })) {
            Say 'Ready. Open the configured address (default http://127.0.0.1:8080/admin).' '已就绪，打开配置的地址（默认 http://127.0.0.1:8080/admin）。'; exit 0
        }
        Start-Sleep -Seconds 1
    }
    throw 'Startup timed out; process retained, inspect logs / 启动超时，保留进程，请查看日志。'
} finally { $lock.Dispose() }
