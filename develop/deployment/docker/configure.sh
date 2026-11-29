#!/usr/bin/env bash
# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
set -euo pipefail
umask 077
cd -- "$(dirname -- "${BASH_SOURCE[0]}")"
[[ $EUID == 0 ]] || { echo 'Run sudo bash configure.sh to grant container UID 10001 access / 请用 sudo 运行以设置容器账号权限。' >&2; exit 1; }
for name in config secrets drivers; do
  [[ ! -L $name ]] || { echo 'Directory links are not supported / 不支持目录链接。' >&2; exit 1; }
  mkdir -p "$name"
  chmod 750 "$name"
  chown 10001:10001 "$name"
done
if [[ ! -e secrets/connection.key ]]; then
  [[ ! -e config/application.yml ]] || { echo 'Restore the original encryption key / 请恢复现有实例的原密钥。' >&2; exit 1; }
  od -An -N32 -tx1 /dev/urandom | tr -d ' \n' > secrets/connection.key
  chown 10001:10001 secrets/connection.key
  chmod 600 secrets/connection.key
fi
if [[ ! -e config/application.yml ]]; then cp application.example.yml config/application.yml; chown 10001:10001 config/application.yml; chmod 640 config/application.yml; fi
if [[ ! -e secrets/bootstrap.properties ]]; then
  password=$(od -An -N24 -tx1 /dev/urandom | tr -d ' \n')
  printf 'idict.bootstrap.enabled=true\nidict.bootstrap.username=admin\nidict.bootstrap.password=%s\n' "$password" > secrets/bootstrap.properties
  chown 10001:10001 secrets/bootstrap.properties
  chmod 600 secrets/bootstrap.properties
fi
echo 'Configuration preserved/created. Set IDICT_TIMEZONE, then docker compose up -d. Initial password is in secrets/bootstrap.properties; change after login. / 配置已保留或创建，请设置服务器时区后启动；初始密码见 secrets 文件。'
