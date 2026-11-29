#!/usr/bin/env bash
# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
set -euo pipefail
umask 077
bundle=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd -P)
source "$bundle/support/common.sh"
action=${1:-status}
case "$action" in service-*) exec bash "$bundle/support/service.sh" "${action#service-}";; esac
require_unmanaged
if [[ $action == configure ]]; then
  mkdir -p -- "$data_home"
  lock_control
  for name in config secrets data drivers logs; do
    [[ ! -L $data_home/$name ]] || die 'Directory links are not supported / 目录不能是链接。'
    mkdir -p -- "$data_home/$name"
  done
  chmod 700 "$data_home" "$data_home/config" "$data_home/secrets" "$data_home/data"
  if [[ ! -e $data_home/secrets/connection.key ]]; then
    [[ ! -e $data_home/config/application.yml ]] || die 'Existing installation needs its original encryption key / 现有配置缺少连接密钥，请恢复原密钥。'
    od -An -N32 -tx1 /dev/urandom | tr -d ' \n' > "$data_home/secrets/connection.key"
  fi
  [[ -e $data_home/config/application.yml ]] || cp "$bundle/config/application.yml" "$data_home/config/application.yml"
  if [[ ! -e $data_home/secrets/bootstrap.properties ]]; then
    password=$(od -An -N24 -tx1 /dev/urandom | tr -d ' \n')
    printf 'idict.bootstrap.enabled=true\nidict.bootstrap.username=admin\nidict.bootstrap.password=%s\n' "$password" > "$data_home/secrets/bootstrap.properties"
  fi
  say 'Configuration retained/created. Initial password: IDICT_HOME/secrets/bootstrap.properties; change after login.' '配置已保留或创建，初始密码见 IDICT_HOME/secrets/bootstrap.properties；登录后修改。'
  exit 0
fi
if [[ ! -f $data_home/config/application.yml ]]; then
  [[ $action != stop ]] || exit 0
  [[ $action != status ]] || { say STOPPED 已停止; exit 3; }
  die 'Run ./idict.sh configure first / 请先执行 ./idict.sh configure。'
fi
if [[ $action == logs ]]; then exec tail -n 100 -F "$data_home/logs/idict.log"; fi
lock_control
require_unmanaged
case "$action" in
  status) if owned_process; then say "RUNNING (PID $native_pid)" "正在运行（PID $native_pid）"; else say STOPPED 已停止; exit 3; fi; exit 0;;
  stop|restart)
    if owned_process; then
      kill -TERM "$native_pid"
      for ((attempt=0; attempt<120; attempt++)); do owned_process || break; sleep 1; done
      owned_process && die 'Shutdown timed out; no forced kill / 停止超时，未强制结束。'
    fi
    [[ $action != stop ]] || { say 'Stopped; data retained.' '已停止，数据保留。'; exit 0; };;
  start) ;;
  *) die 'Usage: idict.sh configure|start|stop|restart|status|logs|service-{install,start,stop,status,remove}';;
esac
if owned_process; then say 'Already running.' '已经运行。'; exit 0; fi
select_java
session=$(cat /proc/sys/kernel/random/uuid)
launch_arguments
cd -- "$data_home"
# Close the controller lock in the child; ownership is guarded independently by iDict.
nohup "$java" "${arguments[@]}" 9>&- </dev/null >> "$data_home/logs/launcher.log" 2>&1 &
native_pid=$!
ticks=$(process_ticks "$native_pid")
printf '%s %s %s\n' "$native_pid" "$ticks" "$(cat /proc/sys/kernel/random/boot_id)" > "$pid_file"
for ((attempt=0; attempt<120; attempt++)); do
  owned_process || die 'Application exited; inspect logs / 应用已退出，请查看日志。'
  if [[ -f $data_home/logs/idict.log ]] && grep -F "[launch=$session]" "$data_home/logs/idict.log" | grep -Fq 'iDict initialized;'; then
    say 'Ready. Open the configured address (default http://127.0.0.1:8080/admin).' '已就绪，打开配置地址（默认 http://127.0.0.1:8080/admin）。'
    exit 0
  fi
  sleep 1
done
die 'Startup timed out; process retained / 启动超时，保留进程，请查看日志。'
