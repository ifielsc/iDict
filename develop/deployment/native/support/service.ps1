# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
param([ValidateSet('install','start','stop','status','remove')][string]$Action, [string]$Bundle, [string]$DataRoot)
$ErrorActionPreference = 'Stop'
$principal = [Security.Principal.WindowsPrincipal]::new([Security.Principal.WindowsIdentity]::GetCurrent())
if (-not $principal.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)) { throw 'Service control requires Administrator / 服务操作需要管理员权限。' }
if (-not (Test-Path -LiteralPath (Join-Path $DataRoot 'config/application.yml'))) { throw 'Run configure first / 请先 configure。' }
$lock = [IO.File]::Open((Join-Path $DataRoot '.native-control.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
try {
    $marker = Join-Path $DataRoot '.service-owner'
    $control = Join-Path $DataRoot 'service'
    $hash = [Security.Cryptography.SHA256]::Create()
    try { $id = 'idict-' + ([BitConverter]::ToString($hash.ComputeHash([Text.Encoding]::UTF8.GetBytes($DataRoot.ToLowerInvariant())))).Replace('-','').Substring(0,12).ToLowerInvariant() } finally { $hash.Dispose() }
    $exe = Join-Path $control "$id.exe"
    if ($Action -eq 'install') {
        if ((Test-Path -LiteralPath $marker) -or (Get-Service -Name $id -ErrorAction SilentlyContinue)) { throw 'Service already exists / 服务已存在。' }
        if (Test-Path -LiteralPath (Join-Path $DataRoot 'native-process.json')) { throw 'Verify native process stopped, then archive its process record / 请确认原生进程已停止后归档其记录。' }
        $wrapper = Join-Path $Bundle 'support/winsw.exe'
        if (-not (Test-Path -LiteralPath $wrapper)) { throw 'WinSW 2.12.0 is absent; use the service-enabled distribution / 缺少 WinSW，请使用包含服务组件的分发包。' }
        if ((Get-FileHash -LiteralPath $wrapper -Algorithm SHA256).Hash -ne '923111C7142B3DC783A3C722B19B8A21BCB78222D7A136AC33F0CA8A29F4CB66') { throw 'WinSW checksum mismatch / WinSW 校验失败。' }
        $java = if ($env:JAVA_HOME) { Join-Path $env:JAVA_HOME 'bin/java.exe' } else { (Get-Command java.exe -ErrorAction Stop).Source }
        if ((& $java --version | Out-String) -notmatch '(?m)^(openjdk|java) 21[. ]') { throw 'Java 21 is required / 需要 Java 21。' }
        New-Item -ItemType Directory -Path $control -Force | Out-Null
        Copy-Item -LiteralPath $wrapper -Destination $exe
        function Escape([string]$Value) { [Security.SecurityElement]::Escape($Value) }
        $arguments = @(('-Dloader.path=' + ([uri](Join-Path $DataRoot 'drivers/')).AbsoluteUri), '-jar', (Join-Path $Bundle 'idict-starter-1.1.0.jar'),
            ('--spring.config.additional-location=' + ([uri](Join-Path $DataRoot 'config/application.yml')).AbsoluteUri + ',optional:' + ([uri](Join-Path $DataRoot 'secrets/bootstrap.properties')).AbsoluteUri),
            ('--logging.config=' + ([uri](Join-Path $Bundle 'support/logging.xml')).AbsoluteUri))
        $argsXml = ($arguments | ForEach-Object { '<argument>' + (Escape $_) + '</argument>' }) -join ''
        $xml = '<service><id>' + $id + '</id><name>iDict ' + $id + '</name><description>iDict single-instance data dictionary</description><executable>' + (Escape $java) + '</executable>' + $argsXml +
            '<env name="IDICT_HOME" value="' + (Escape $DataRoot.Replace('\','/')) + '"/><workingdirectory>' + (Escape $DataRoot) + '</workingdirectory><startmode>Automatic</startmode><stoptimeout>120 sec</stoptimeout>' +
            '<serviceaccount><domain>NT AUTHORITY</domain><user>LocalService</user><password></password></serviceaccount><logpath>' + (Escape (Join-Path $DataRoot 'logs')) + '</logpath><log mode="roll-by-size"><sizeThreshold>10240</sizeThreshold><keepFiles>3</keepFiles></log></service>'
        [IO.File]::WriteAllText((Join-Path $control "$id.xml"), $xml, [Text.UTF8Encoding]::new($false))
        # The low-privilege service account receives access only to this installation.
        foreach ($folder in @($DataRoot, (Join-Path $DataRoot 'config'), (Join-Path $DataRoot 'secrets'), (Join-Path $DataRoot 'data'))) {
            $directory = [IO.DirectoryInfo]::new($folder)
            $acl = $directory.GetAccessControl()
            $acl.AddAccessRule([Security.AccessControl.FileSystemAccessRule]::new([Security.Principal.SecurityIdentifier]::new('S-1-5-19'),'Modify','ContainerInherit,ObjectInherit','None','Allow'))
            $directory.SetAccessControl($acl)
        }
        & $exe install
        if ($LASTEXITCODE -ne 0) { throw 'Service installation failed / 服务安装失败。' }
        [IO.File]::WriteAllText($marker, $exe, [Text.UTF8Encoding]::new($false))
        Write-Host 'Installed; use service-start / 已安装，请用 service-start 启动。'
    } else {
        if (-not (Test-Path -LiteralPath $marker) -or [IO.File]::ReadAllText($marker) -ne $exe) { throw 'Service ownership mismatch / 服务归属不符。' }
        if ($Action -eq 'remove') {
            & $exe stop
            if ((Get-Service -Name $id).Status -ne 'Stopped') { throw 'Service still running / 服务仍在运行。' }
            & $exe uninstall
            if ($LASTEXITCODE -ne 0) { throw 'Uninstall failed / 服务移除失败。' }
            Remove-Item -LiteralPath $marker
            Write-Host 'Service removed; data retained / 服务已移除，数据保留。'
        } else {
            & $exe $Action
            if ($LASTEXITCODE -ne 0) { throw 'Service command failed / 服务操作失败。' }
        }
    }
} finally { $lock.Dispose() }
