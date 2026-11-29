# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
param([Parameter(Mandatory=$true)][string]$Bundle, [Parameter(Mandatory=$true)][string]$DataRoot)
$ErrorActionPreference = 'Stop'
New-Item -ItemType Directory -Path $DataRoot -Force | Out-Null
$lock = [IO.File]::Open((Join-Path $DataRoot '.native-control.lock'), 'OpenOrCreate', 'ReadWrite', 'None')
try {
    foreach ($name in @('config','secrets','data','drivers','logs')) {
        $path = Join-Path $DataRoot $name
        if ((Test-Path -LiteralPath $path) -and ((Get-Item -Force -LiteralPath $path).Attributes -band [IO.FileAttributes]::ReparsePoint)) { throw 'Unexpected directory link / 目录不能是链接。' }
        New-Item -ItemType Directory -Path $path -Force | Out-Null
    }
    $identity = [Security.Principal.WindowsIdentity]::GetCurrent().User
    foreach ($name in @('config','secrets','data')) {
        $acl = New-Object Security.AccessControl.DirectorySecurity
        $acl.SetAccessRuleProtection($true, $false)
        foreach ($sid in @($identity, [Security.Principal.SecurityIdentifier]::new('S-1-5-18'), [Security.Principal.SecurityIdentifier]::new('S-1-5-32-544'))) {
            $acl.AddAccessRule([Security.AccessControl.FileSystemAccessRule]::new($sid,'FullControl','ContainerInherit,ObjectInherit','None','Allow'))
        }
        [IO.DirectoryInfo]::new((Join-Path $DataRoot $name)).SetAccessControl($acl)
    }
    $config = Join-Path $DataRoot 'config/application.yml'
    $keyFile = Join-Path $DataRoot 'secrets/connection.key'
    if (-not (Test-Path -LiteralPath $keyFile)) {
        if (Test-Path -LiteralPath $config) { throw 'Existing installation has no encryption key; restore its original key / 现有配置缺少连接密钥，请恢复原密钥。' }
        $key = New-Object byte[] 32
        $generator = [Security.Cryptography.RandomNumberGenerator]::Create()
        try { $generator.GetBytes($key) } finally { $generator.Dispose() }
        [IO.File]::WriteAllText($keyFile, [BitConverter]::ToString($key).Replace('-','').ToLowerInvariant(), [Text.UTF8Encoding]::new($false))
    }
    if (-not (Test-Path -LiteralPath $config)) { Copy-Item -LiteralPath (Join-Path $Bundle 'config/application.yml') -Destination $config }
    $secret = Join-Path $DataRoot 'secrets/bootstrap.properties'
    if (-not (Test-Path -LiteralPath $secret)) {
        $random = New-Object byte[] 24
        $generator = [Security.Cryptography.RandomNumberGenerator]::Create()
        try { $generator.GetBytes($random) } finally { $generator.Dispose() }
        $password = [Convert]::ToBase64String($random)
        [IO.File]::WriteAllText($secret, "idict.bootstrap.enabled=true`nidict.bootstrap.username=admin`nidict.bootstrap.password=$password`n", [Text.UTF8Encoding]::new($false))
    }
    Write-Host 'Configuration retained/created. Read the initial password in IDICT_HOME/secrets/bootstrap.properties; change it after login. / 配置已保留或创建。初始密码见上述 secrets 文件；登录后请修改。'
} finally { $lock.Dispose() }
