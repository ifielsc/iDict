#!/usr/bin/env bash
# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
set -euo pipefail
umask 077
bundle=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd -P)
source "$bundle/support/common.sh"
action=${1:-status}
if [[ $action == run ]]; then
  [[ -f $data_home/.service-owner ]] || die 'No registered service / 未注册服务。'
  select_java
  launch_arguments
  cd -- "$data_home"
  exec "$java" "${arguments[@]}"
fi
[[ $EUID == 0 ]] || die 'Service control requires root / 服务操作需要 root。'
[[ -f $data_home/config/application.yml ]] || die 'Configure first as the dedicated service user / 请先用独立服务账号 configure。'
lock_control
id="idict-$(printf '%s' "$data_home" | sha256sum | cut -c1-12)"
unit="/etc/systemd/system/$id.service"
marker="$data_home/.service-owner"
if [[ $action == install ]]; then
  [[ ! -e $unit && ! -e $marker && ! -L $unit ]] || die 'Service already exists / 服务已存在。'
  [[ ! -f $pid_file ]] || die 'Verify native process is stopped and archive its PID record first / 请确认原生进程已停止并归档其记录。'
  user=$(stat -c %U "$data_home")
  [[ $user != root && $user != UNKNOWN ]] || die 'Use a dedicated non-root data owner / 数据目录必须属于独立非 root 用户。'
  select_java
  # systemd specifiers and escaping are avoided by restricting only service paths.
  [[ $bundle =~ ^[a-zA-Z0-9/._-]+$ && $data_home =~ ^[a-zA-Z0-9/._-]+$ && $java =~ ^[a-zA-Z0-9/._-]+$ ]] || die 'Service paths must contain letters, digits, / . _ - only / 服务目录字符受限。'
  cat > "$unit" <<EOF
[Unit]
Description=iDict data dictionary
After=network-online.target
Wants=network-online.target
[Service]
Type=simple
User=$user
Environment="IDICT_HOME=$data_home"
Environment="JAVA_HOME=$(dirname "$(dirname "$java")")"
WorkingDirectory=$data_home
ExecStart=/bin/bash $bundle/support/service.sh run
Restart=on-failure
RestartSec=5
TimeoutStopSec=120
KillSignal=SIGTERM
SendSIGKILL=no
UMask=0077
NoNewPrivileges=true
PrivateTmp=true
ProtectSystem=strict
ProtectHome=read-only
ReadWritePaths=$data_home
[Install]
WantedBy=multi-user.target
EOF
  printf '%s\n' "$unit" > "$marker"
  chmod 644 "$unit" "$marker"
  systemctl daemon-reload
  systemctl enable "$id.service"
  say 'Installed; start with service-start.' '已安装，执行 service-start 启动。'
else
  [[ -f $marker && $(cat "$marker") == "$unit" && -f $unit ]] || die 'Service ownership mismatch / 服务归属不符。'
  case "$action" in
    start|stop|status) systemctl "$action" "$id.service";;
    remove)
      systemctl stop "$id.service"
      [[ $(systemctl is-active "$id.service" || true) != active ]] || die 'Service still running / 服务仍在运行。'
      systemctl disable "$id.service"
      rm -- "$unit" "$marker"
      systemctl daemon-reload
      say 'Removed; data retained.' '服务已移除，数据保留。';;
    *) die 'Usage: service-{install,start,stop,status,remove}';;
  esac
fi
