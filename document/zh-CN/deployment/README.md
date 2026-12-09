# 安装与运行

[English](../../en/deployment/README.md) · [设计首页](../design/README.md)

iDict 1.1.0 是单实例应用，前端包含在同一个 JAR 中，默认使用 SQLite。Windows/Linux 原生安装需要 Java 21；Linux 还需要 Bash、coreutils 和 util-linux。原生 Word 导出需配置 LibreOffice。Docker 面向 Linux/amd64，离线镜像已包含 Java、LibreOffice 和中文字体。

在 [1.1.0 Release](https://github.com/ifielsc/iDict/releases/tag/v1.1.0) 下载同一批文件。Windows 选择 `idict-1.1.0-native.zip`，Linux 选择 `idict-1.1.0-native.tar.gz`，两者内容相同。Docker ZIP/TAR.GZ 包含配套文件及 `images/idict-1.1.0-linux-amd64.tar`。项目源码和第三方源码为独立附件。

解压前用 `Get-FileHash -Algorithm SHA256 <文件>` 或 `sha256sum --check --ignore-missing SHA256SUMS.txt` 对照 Release 的 `SHA256SUMS.txt`。外部校验文件针对归档；包内 `MANIFEST.json` 针对解压后的文件。校验值确认字节一致性，不是数字签名。

支持基线为 MySQL 8+、PostgreSQL 12+、Oracle 11g+、SQL Server 2016+；SQLite 仅作平台存储。具体实测版本及边界见[兼容性与验证](../development/p6.md)。已发布 V1 为冻结安装基线，新安装顺序运行 V1 和 V2，禁止多个实例共用平台库或数据目录。

## Windows

将 ZIP 解压到稳定路径，例如 `C:/apps/idict-1.1.0-native`。在该目录打开 PowerShell，指定 Java 和安装目录之外的数据目录：

```powershell
$env:JAVA_HOME = 'C:/Java/jdk-21'
$env:IDICT_HOME = 'C:/data/idict'
./idict.cmd configure
./idict.cmd start
./idict.cmd status
```

`configure` 只创建缺失配置，不覆盖已有配置、密钥和初始密码。初始管理员为 `admin`；随机密码保存在数据目录的 `secrets/bootstrap.properties`，不会打印在启动日志中。打开 `http://127.0.0.1:8080/admin`，首次登录后修改密码，在该文件设置 `idict.bootstrap.enabled=false` 并清空初始密码。重启不会重置已有账号。阅读入口为 `/portal`。

`start` 启动独立后台进程；本机提示“已就绪”并返回命令行后可以关闭窗口。`logs` 只跟随日志，Ctrl+C 或关闭日志窗口不会停止应用。普通 `start` 不注册开机启动；停止使用 `./idict.cmd stop`，重启使用 `./idict.cmd restart`。重新打开命令行时设置相同的 `JAVA_HOME` 和 `IDICT_HOME`。通过 WinRM/PowerShell 远程会话运维时使用下述服务命令；普通子进程可能随远程会话结束被回收，不能用作远程守护方式。

长期运行使用 Windows 服务。在同一个数据目录上切换前，先执行 `./idict.cmd stop`，再用 `status` 确认已停止（停止状态退出码为 3）。确认进程退出后，将数据目录的 `native-process.json` 移入自己的备份目录。在管理员 PowerShell 中设置相同环境变量，执行：

```powershell
./idict.cmd service-install
./idict.cmd service-start
./idict.cmd service-status
```

服务使用 WinSW 2.12.0 和低权限 LocalService，设置为自动启动；关闭窗口或退出登录不影响服务。确保服务账号能读取安装目录、Java 和 LibreOffice。服务运行配置写入数据目录的 `config/application.yml`，不依赖交互窗口的临时环境变量。用 `service-stop` 停止、`service-start` 启动；`service-remove` 停止并移除服务，保留数据。服务托管时使用 `service-*` 命令管理。

## Linux

以独立非 root 账号管理数据目录。解压 Native TAR.GZ，进入 `idict-1.1.0-native`：

```sh
export JAVA_HOME=/opt/java21
export IDICT_HOME=/srv/idict-data
chmod +x idict.sh support/*.sh
./idict.sh configure
./idict.sh start
./idict.sh status
```

数据目录必须由该账号拥有，且位于安装目录之外。管理员可以预先创建并授权目录。首次管理员及密码文件与 Windows 相同。后台启动成功后可以退出当前终端；用 `logs`、`restart`、`stop` 查看日志、重启和停止。PID、启动时刻、系统启动标识及命令标记共同验证进程归属，停止超时不会强制杀进程。

长期运行可由 systemd 托管。先停止原生进程并核实退出，将 `native.pid` 归档，然后执行：

```sh
sudo env IDICT_HOME=/srv/idict-data JAVA_HOME=/opt/java21 ./idict.sh service-install
sudo env IDICT_HOME=/srv/idict-data JAVA_HOME=/opt/java21 ./idict.sh service-start
sudo env IDICT_HOME=/srv/idict-data JAVA_HOME=/opt/java21 ./idict.sh service-status
```

安装会启用开机启动，服务使用数据目录的非 root 所有者。服务路径只使用字母、数字和 `/._-`；安装包、Java、LibreOffice 必须可读/可执行。写入限制在数据目录，并使用独立临时空间。用 `service-stop` 停止；`service-remove` 停止并移除服务，保留数据。

## 最少配置

编辑数据目录 `config/application.yml`。默认监听回环地址的 8080 端口、SQLite、单连接池及一天登录会话。对外访问时配置监听地址、反向代理 HTTPS 和 `server.servlet.session.cookie.secure`。服务器系统时间和时区必须正确。

| 配置 | 用途 |
| --- | --- |
| `server.address` / `server.port` | 监听地址与端口 |
| `idict.platform-db` | `sqlite/mysql/oracle/sqlserver/postgresql` |
| `spring.datasource.url/username/password` | 平台数据库；不能作为源连接回退 |
| `idict.export.word-engine` | 原生 LibreOffice 可执行文件的绝对路径 |
| `spring.data.redis.*` | 选择 Redis 样例存储时的独立连接 |

Flyway 路径根据 `idict.platform-db` 选择，不单独修改迁移目录。MySQL Connector/J、Oracle JDBC/orai18n 不随产品 JAR 分发；按服务器与字符集取得适配版本，放入数据目录 `drivers/` 后重启。驱动版本及原始许可证见第三方资料。

原生 LibreOffice 需单独安装并配置可执行文件；Windows 使用实际安装的 `soffice.com`，Linux 使用 `soffice`。选择较短的本地绝对数据路径，并实际检查 Word 导出。PDF 与 Excel 不依赖 LibreOffice。

可选预算默认值：源连接 5 秒、源读取 30 秒、元数据采集 3 分钟、导出文件保留 24 小时、Word 处理 3 分钟、差异日志保留 30 天。对应 `idict.source.connect-timeout/read-timeout`、`idict.metadata.collection-timeout`、`idict.export.retention/word-timeout`、`idict.differences.retention`。

Redis 为可选依赖；未启用时不影响默认健康检查。选择 Redis 后需验证样例读写和故障任务记录。`/actuator/health` 提供健康状态，不公开连接详情。原生日志按服务器本地日期轮转，单文件 10 MB、保留 14 天，总量最多 200 MB。

启动失败时先检查 Java 21、端口占用、目录权限、数据目录选择和日志。提示已被服务管理时改用 `service-*`；连接密钥丢失应恢复原密钥，不重新生成替代；外部驱动加载失败需核对 `drivers/` 和版本。不要通过清库、清迁移历史或重置账号处理启动问题。

## Docker

解压 Docker 包，进入 `idict-1.1.0-docker`。在该目录创建 `.env`，将 `IDICT_TIMEZONE=Asia/Shanghai` 调整为服务器实际本地时区。配置与首次启动：

```sh
sudo docker load -i images/idict-1.1.0-linux-amd64.tar
sudo bash configure.sh
sudo docker compose up -d
sudo docker compose ps
```

`configure.sh` 只创建缺失配置、密钥和随机初始密码，设置容器 UID 10001 所需权限。初始密码在当前目录 `secrets/bootstrap.properties`；首次登录后按 Windows 段落停用初始化。常用管理为 `docker compose logs`、`stop`、`start`；关闭日志窗口不会停止容器。

默认宿主监听 `127.0.0.1:8080`。可在 `.env` 设置 `IDICT_PORT` 和 `IDICT_BIND_ADDRESS`；外部访问配合 HTTPS 和访问控制。Compose 使用已导入的本地镜像，不从未指定的注册表拉取镜像。数据库和 Redis 由外部环境提供。

配置、密钥和外置驱动只读挂载，运行数据存入 `idict-data` volume。容器以非 root 运行、根文件系统只读、512 MB 临时空间、2 GB 内存上限，日志轮转。不要把 `down -v` 当作日常停止命令。镜像版本、架构和系统组件见发行清单；根据实测工作负载调整资源限制。

## 备份、恢复与升级

停止唯一实例后备份完整 `IDICT_HOME`、安装包校验、服务配置、Java/Word/驱动版本。SQLite 停止后备份数据库和可能存在的 WAL/SHM；外部平台使用一致性备份。保留连接密钥、密文、附件、样例命名空间、导出及差异目录的对应关系。使用 Redis 时另备份本实例拥有的样例键和值。

Docker 必须同时备份停止后的数据卷，以及配套目录 `config/`、`secrets/`、`drivers/`、`.env` 和 Compose 配置。`connection.key` 来自宿主只读挂载，单独备份 volume 不完整。更换安装包或镜像时沿用原配置和密钥。

恢复至独立目录/数据库，核对文件校验和权限，启动一个实例验证登录、授权、源配置、分类与规则、人工说明、样例和导出。验证成功后切换，原实例与副本不得同时连接同一平台库。恢复前保留可回退的备份。

正式安装基线 V1 冻结，后续数据库升级从 V2 追加。1.1.0 安装包面向正式空库初始化、已有正式 1.0.0 的 V1 升级或已有 1.1.0 实例；开发期数据库不属于受支持的自动升级入口。不得重写已执行迁移、清空迁移历史或运行全量重建来伪装升级。数据字典的完整重建通过删除整个数据源后重新添加完成。

## 从正式 1.0.0 升级到 1.1.0

1. 确认当前程序来自正式 v1.0.0，平台迁移为已发布 V1。先在独立副本演练以下步骤；不要使用旧开发库、清空迁移历史或重建数据源代替升级。
2. 停止唯一应用实例，确认进程退出。记录服务路径、数据目录/卷名和原安装包哈希，备份完整运行资源、平台库及可选 Redis 样例。保留旧程序；备份内容包含配置、连接密钥、附件、规则、人工资料及外置驱动。
3. 将已校验的 1.1.0 解压到新安装目录，沿用原数据目录。普通原生进程使用新目录的 start；如旧停止记录仍存在，先核验已退出再归档记录。Windows/WinSW 和 Linux/systemd 服务应先从旧包执行 service-stop、service-remove（数据保留），再在新包、相同 IDICT_HOME 下执行 service-install、service-start，重新核验低权限服务账号的目录访问和 Java/Word 路径。不要只移动新 JAR 而让服务继续指向旧目录。
4. Docker 先停止旧容器并备份，导入 1.1.0 镜像；保持原 Compose 项目名、已有数据卷和 config/secrets/drivers 挂载。可在原已备份的部署目录更新本版配套文件，保留原运行配置；将 IDICT_IMAGE 明确设为 idict:1.1.0 后重建容器。核对实际卷名再启动，禁止 down -v，不用 configure 生成新密钥替换原密钥。
5. 首次启动由应用运行 V2，将原业务日期转为原格式文字，空值保留；不需要源库同步。检查健康状态、系统版本 1.1.0、迁移 V2 成功、原业务时间/资料/权限/分类/规则/样例、登录及四格式导出；再次启动应不重复迁移。
6. 确认无误后保留升级前备份和已验证的旧安装包。若失败或需回退，停止新实例并完整恢复升级前平台库、运行资源和旧程序，核验服务/容器指向旧版本后再启动。MySQL/Oracle 等 DDL 不能依赖统一事务回滚；失败后不要手工标记 V2 成功或只更换旧程序。

升级不自动更改源库，也不清理旧导出文件。新的描述文本可包含非日期内容，外部客户端必须适配；完整变更见[发布记录](../releases.md)。数据库升级 V2 与产品 1.1.0 独立编号。
