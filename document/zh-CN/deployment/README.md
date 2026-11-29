# 安装与运行

[English](../../en/deployment/README.md) · [设计首页](../design/README.md)

iDict 1.0.0 是单实例应用，前端包含在同一个 JAR 中。原生安装需要 Java 21；Linux 启动器需要 Bash、coreutils 和 util-linux。默认使用 SQLite，MySQL、Oracle 11g 起、SQL Server、PostgreSQL 平台通过外部配置选择。具体实测版本和边界见 [1.0.0 验收记录](../development/p6.md)。安装前核对分发包的 `SHA256SUMS` 和 `manifest.json`，首次正式数据库版本为 V1。

## Windows

解压 Native 包到固定安装目录；在 PowerShell 设置 `JAVA_HOME` 和安装包外的 `IDICT_HOME`。例如安装包在 `C:/apps/idict-1.0.0-native`，数据在 `C:/data/idict`：

```powershell
$env:JAVA_HOME = 'C:/Java/jdk-21'
$env:IDICT_HOME = 'C:/data/idict'
./idict.cmd configure
./idict.cmd start
./idict.cmd status
./idict.cmd logs
./idict.cmd stop
```

`configure` 仅创建缺失配置，不覆盖已有配置和初始密码。初始管理员为 `admin`；随机密码保存在数据目录的 `secrets/bootstrap.properties`，不打印到控制台。首次登录后修改密码，并把该文件的 `idict.bootstrap.enabled` 改为 `false`、清空初始密码。已有账号不会在重启时重置。默认访问 `http://127.0.0.1:8080/admin`；阅读入口为 `/portal`。

长期运行可在管理员 PowerShell 中执行 `idict.cmd service-install`、`service-start`、`service-stop`、`service-status`、`service-remove`。先停止原生进程，确认已退出后把 `native-process.json` 移到备份目录。服务使用包内已校验的 WinSW 2.12.0 和低权限 LocalService；确保它能读取安装包、Java 和 Word 引擎。服务运行配置应写入 `config/application.yml`，不要依赖交互窗口中的临时环境变量。移除服务保留全部数据。服务托管期间原生启动器拒绝管理该数据目录。

## Linux

以独立低权限账号拥有数据目录；解压后执行 `chmod +x idict.sh support/*.sh`。设置 `JAVA_HOME` 与绝对路径 `IDICT_HOME`，然后执行 `./idict.sh configure`、`start`、`status`、`logs`、`restart`、`stop`。原生进程按 PID、启动时刻、系统启动身份及命令行标记核对；停止超时不会强制终止。

systemd 托管使用 `sudo env IDICT_HOME=/srv/idict-data JAVA_HOME=/opt/java21 ./idict.sh service-install`，然后 `service-start`。安装前确认原生进程停止并归档 `native.pid`。数据目录必须属于非 root 账号，服务路径只使用字母、数字、`/._-`；`service-remove` 停止并移除服务，保留业务目录。服务限制写入到数据目录，使用独立临时空间。安装包、Java 和 LibreOffice 必须可被服务账号读取/执行。

## 最少配置

维护数据目录中的 `config/application.yml`。默认监听本机 8080、SQLite、连接池 1、登录会话 1 天。对外访问按实际反向代理设置监听地址、HTTPS 和 `server.servlet.session.cookie.secure`。运行目录和平台数据库只能由一个 iDict 实例使用。

| 配置 | 用途 |
|---|---|
| `server.address` / `server.port` | 监听地址、端口 |
| `idict.platform-db` | `sqlite/mysql/oracle/sqlserver/postgresql` |
| `spring.datasource.url/username/password` | 平台 JDBC 连接；不用于源库回退 |
| `idict.export.word-engine` | 原生 LibreOffice 可执行文件绝对路径 |
| `spring.data.redis.*` | 选择 Redis 存储样例时的独立 Redis 连接 |

模板的 Flyway 路径引用 `idict.platform-db`，不要单独修改迁移目录。MySQL Connector/J、Oracle JDBC/orai18n 按实际服务器与字符集匹配，放入数据目录 `drivers/`，重启后加载；它们不随产品 JAR 分发。其他驱动版本和许可证见第三方清单。

六项预算可省略：源连接 5 秒、源读取 30 秒、元数据采集 3 分钟、导出文件保留 24 小时、Word 处理 3 分钟、差异日志保留 30 天。对应键为 `idict.source.connect-timeout/read-timeout`、`idict.metadata.collection-timeout`、`idict.export.retention/word-timeout`、`idict.differences.retention`。完整业务规则见开发文档，预算不是增加查询写权限或全量同步的开关。

Redis 为可选依赖，默认应用健康检查不因未安装 Redis 失败；选择 Redis 后仍需验证样例读写与故障任务记录。健康接口为 `/actuator/health`，不公开连接详情。原生日志按服务器本地日期轮转，单文件 10 MB、保留 14 天且总量最多 200 MB。

## Docker

使用 Linux/amd64 Docker Engine 与 Compose。从已交付离线归档执行 `docker load -i idict-1.0.0-image.tar`，解压 Docker 配套包，执行 `sudo bash configure.sh`。这只创建缺失配置和随机初始密码，并授予容器 UID 10001 必要权限。按服务器本地时区设置 `IDICT_TIMEZONE`（例如 `Asia/Shanghai`），执行 `docker compose up -d`，使用 `docker compose ps/logs/stop/start` 管理。

默认端口仅绑定宿主 127.0.0.1；更改宿主端口使用 `IDICT_PORT`，更改宿主监听使用 `IDICT_BIND_ADDRESS`。配置和外置驱动只读挂载，数据保存在 `idict-data` volume。不要用 `down -v` 作为日常停止方式。应用容器非 root、只读根文件系统、512 MB 临时空间、2 GB 内存上限，日志轮转；镜像内包含 LibreOffice 和 Noto Sans SC 字体。若增大合成验收规模后确有需要，再调整部署资源限制。

Docker 备份必须同时保存停止后的数据卷，以及配套目录的 `config/`、`secrets/`、`drivers/` 和 Compose 配置。`connection.key` 从宿主只读挂载，不能只备份 volume。更换镜像或配套包时沿用原配置与密钥；不要为已有密文重新生成密钥。Docker 时间通过 `TZ` 对齐服务器本地时区，原生 Java 使用服务器系统时区；操作系统时间与时区也必须正确。

镜像构建显式传入已经核验的 Java 镜像引用和 LibreOffice 精确版本；可使用内部缓存标签并禁用拉取。构建输出保留系统软件清单和依赖许可证。缓存路径不写入产品配置。数据库与 Redis 是外部依赖，默认 Compose 不创建它们。

## 备份、恢复与升级

停止已经核实的唯一应用实例后，备份完整 `IDICT_HOME`、安装包校验、Java/Word/驱动版本与服务配置。SQLite 必须在停止后备份数据库及可能存在的 WAL/SHM；外部平台使用其一致性备份工具。保留 `secrets/connection.key`、密文、附件、样例命名空间文件、导出及差异目录之间的对应关系。选择 Redis 时另行备份该实例拥有的样例键/值，不能只备份平台表，也不能清理其它应用的键。

恢复到独立目录/数据库，核对文件哈希和权限，启动一个实例验证账号、授权、源配置、分类/规则、人工说明、样例和导出。恢复成功后才切换；不同时启动原库和副本指向同一数据库。配置和密钥不得进入 Git、网站或报告。

正式 V1 冻结后升级从 V2 追加。发布前开发库的 V1–V13 不是正式 V1，不能通过修改版本号或清空迁移历史冒充升级；需停机备份、独立 V1 初始化、逐表保留转换及对照验证。运行库转换工具和旧迁移归档留在独立环境中，不随正式源码发布。
