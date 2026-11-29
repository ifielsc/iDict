#!/usr/bin/env bash
# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
die() { echo "$*" >&2; exit 1; }
say() { if [[ ${IDICT_LANG:-zh} == en ]]; then echo "$1"; else echo "$2"; fi; }
data_home=${IDICT_HOME:-"$(dirname -- "$bundle")/idict-data"}
[[ $data_home == /* && $(realpath -m -- "$data_home") == "$data_home" ]] || die 'IDICT_HOME must be absolute without links / 数据目录必须是绝对路径且不含链接。'
case "$data_home/" in "$bundle/"*) die 'Data must be outside the release folder / 数据目录必须在安装包外。';; esac
[[ $data_home != *$'\n'* && $data_home != *$'\r'* && $data_home != *'"'* && $data_home != *'%'* ]] || die 'Unsupported data path / 不支持的目录字符。'
export IDICT_HOME="$data_home"
pid_file="$data_home/native.pid"
require_unmanaged() { [[ ! -e $data_home/.service-owner ]] || die 'Use the registered service controller / 请通过已注册服务管理。'; }
lock_control() { exec 9>"$data_home/.native-control.lock"; flock -n 9 || die 'Another control command is running / 另一个控制命令正在运行。'; }
process_ticks() {
  local stat fields
  [[ -r /proc/$1/stat ]] || return 1
  stat=$(cat "/proc/$1/stat") || return 1
  stat=${stat##*) }
  read -ra fields <<< "$stat"
  [[ ${fields[0]} != Z ]] || return 1
  printf '%s' "${fields[19]}"
}
owned_process() {
  [[ -f $pid_file && ! -L $pid_file ]] || return 1
  local ticks boot extra arg found=0
  read -r native_pid ticks boot extra < "$pid_file" || return 1
  [[ $native_pid =~ ^[1-9][0-9]*$ && $ticks =~ ^[0-9]+$ && -z ${extra:-} ]] || die 'Invalid process record / 进程记录格式错误。'
  [[ $boot == "$(cat /proc/sys/kernel/random/boot_id)" && $(process_ticks "$native_pid") == "$ticks" ]] || return 1
  [[ $(stat -c %u "/proc/$native_pid") == "$EUID" ]] || die 'Process owner changed / 进程归属已改变。'
  while IFS= read -r -d '' arg; do [[ $arg != "-Didict.native.home=$data_home" ]] || found=1; done < "/proc/$native_pid/cmdline"
  [[ $found == 1 ]] || die 'PID ownership mismatch; no signal sent / 进程身份不符，未发送信号。'
}
select_java() {
  java=${JAVA_HOME:+"$JAVA_HOME/bin/java"}
  java=${java:-$(command -v java || true)}
  [[ -x $java ]] || die 'Java 21 is required / 需要 Java 21。'
  local version
  version=$("$java" -version 2>&1 | awk -F '"' '/version "/ {print $2; exit}')
  [[ ${version%%.*} == 21 ]] || die 'Java 21 is required / 需要 Java 21。'
}
file_uri() {
  local LC_ALL=C value=$1 char index
  printf 'file:'
  for ((index=0; index<${#value}; index++)); do
    char=${value:index:1}
    case "$char" in [a-zA-Z0-9/._~-]) printf '%s' "$char";; *) printf '%%%02X' "'$char";; esac
  done
}
launch_arguments() {
  arguments=("-Didict.native.home=$data_home" "-Dloader.path=$(file_uri "$data_home/drivers/")" -jar "$bundle/idict-starter-1.0.0.jar"
    "--spring.config.additional-location=$(file_uri "$data_home/config/application.yml"),optional:$(file_uri "$data_home/secrets/bootstrap.properties")"
    "--logging.config=$(file_uri "$bundle/support/logging.xml")" "--idict.launch-id=${session:-service}")
}
