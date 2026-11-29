# Installation and operation

[简体中文](../../zh-CN/deployment/README.md) · [Design home](../design/README.md)

iDict 1.0.0 is a single-instance application with its frontend embedded in the JAR. Native installations require Java 21; the Linux launcher also requires Bash, coreutils and util-linux. SQLite is the default platform. MySQL, Oracle starting with 11g, SQL Server and PostgreSQL are selected through external configuration. See the [1.0.0 acceptance record](../development/p6.md) for exact tested versions and limits. Verify `SHA256SUMS` and `manifest.json` before installation. The first formal database baseline is V1.

## Windows

Extract the Native bundle to a stable installation directory. Set `JAVA_HOME` and an `IDICT_HOME` outside the bundle in PowerShell. For example, with the bundle at `C:/apps/idict-1.0.0-native` and data at `C:/data/idict`:

```powershell
$env:JAVA_HOME = 'C:/Java/jdk-21'
$env:IDICT_HOME = 'C:/data/idict'
./idict.cmd configure
./idict.cmd start
./idict.cmd status
./idict.cmd logs
./idict.cmd stop
```

`configure` creates missing files without overwriting existing configuration or the initial password. The initial administrator is `admin`; a random password is stored in `secrets/bootstrap.properties` in the data directory and is never printed. Change the password after the first login, set `idict.bootstrap.enabled=false` and clear the initial password in that file. Restarting never resets an existing account. The default management URL is `http://127.0.0.1:8080/admin`; the reader entry is `/portal`.

For persistent operation, use an Administrator PowerShell to run `idict.cmd service-install`, `service-start`, `service-stop`, `service-status` and `service-remove`. Stop the native process first; verify its exit and archive `native-process.json`. The service uses the checksum-verified WinSW 2.12.0 bundle and low-privilege LocalService. Grant it read/execute access to the bundle, Java and Word engine. Put service settings in `config/application.yml` rather than relying on a console's temporary environment variables. Removing the service retains all data. Native control refuses a service-managed data home.

## Linux

Use a dedicated unprivileged data owner and run `chmod +x idict.sh support/*.sh` after extraction. Set `JAVA_HOME` and an absolute `IDICT_HOME`, then run `./idict.sh configure`, `start`, `status`, `logs`, `restart` and `stop`. Native process ownership checks the PID, start ticks, boot identity and command-line marker. A shutdown timeout never triggers a forced kill.

For systemd, run `sudo env IDICT_HOME=/srv/idict-data JAVA_HOME=/opt/java21 ./idict.sh service-install`, followed by `service-start`. Verify that the native process has stopped and archive `native.pid` first. The data owner must be non-root; service paths support letters, digits and `/._-` only. `service-remove` stops and unregisters the service while retaining data. Service writes are restricted to the data home with a private temporary directory. The service user must be able to read/execute the bundle, Java and LibreOffice.

## Minimal configuration

Edit `config/application.yml` in the data home. Defaults are loopback port 8080, SQLite, a one-connection pool and one-day login sessions. For external access, configure binding, HTTPS and `server.servlet.session.cookie.secure` according to the reverse proxy. Only one iDict instance may own a runtime directory or platform database.

| Setting | Purpose |
|---|---|
| `server.address` / `server.port` | Listening address and port |
| `idict.platform-db` | `sqlite/mysql/oracle/sqlserver/postgresql` |
| `spring.datasource.url/username/password` | Platform JDBC connection; never a source fallback |
| `idict.export.word-engine` | Absolute native LibreOffice executable path |
| `spring.data.redis.*` | Independent Redis connection when using Redis samples |

The template Flyway location references `idict.platform-db`; do not change migration locations separately. Match MySQL Connector/J and Oracle JDBC/orai18n to the server and character set, place them in the data home's `drivers/` and restart. They are not bundled in the product JAR. Other driver versions and licenses are recorded in third-party notices.

Six operational budgets may be omitted: source connect 5 seconds, source read 30 seconds, metadata collection 3 minutes, export retention 24 hours, Word processing 3 minutes and difference retention 30 days. Keys are `idict.source.connect-timeout/read-timeout`, `idict.metadata.collection-timeout`, `idict.export.retention/word-timeout` and `idict.differences.retention`. Business rules remain in development documentation; these budgets never enable source writes or full synchronization.

Redis is optional, so its absence does not fail the default application health check. When selected, verify sample reads/writes and failed task records separately. `/actuator/health` exposes no connection details. Native logs rotate by server local date with 10 MB files, 14-day retention and a 200 MB total cap.

## Docker

Use Linux/amd64 Docker Engine and Compose. Load the delivered offline archive with `docker load -i idict-1.0.0-image.tar`, extract the Docker bundle and run `sudo bash configure.sh`. It creates only missing configuration and a random initial password, granting container UID 10001 necessary access. Set `IDICT_TIMEZONE` to the server local zone (for example `Asia/Shanghai`), then run `docker compose up -d`. Manage it with `docker compose ps/logs/stop/start`.

The host port binds to 127.0.0.1 by default; change the host port with `IDICT_PORT` or binding with `IDICT_BIND_ADDRESS`. Configuration and external drivers mount read-only; the `idict-data` volume persists data. Do not use `down -v` for ordinary shutdown. The non-root container has a read-only root filesystem, 512 MB temporary space, a 2 GB memory limit and rotated logs. The image includes LibreOffice and Noto Sans SC. Adjust deployment limits only when measured workload requirements justify it.

Image builds explicitly receive a verified Java image reference and an exact LibreOffice version; verified internal cache tags can be used without pulling. Outputs retain system package inventories and licenses. Cache paths do not belong in product configuration. Databases and Redis remain external; the default Compose does not provision them.

## Backup, recovery and upgrades

Docker backups must include the stopped data volume and the companion `config/`, `secrets/`, `drivers/` and Compose configuration. `connection.key` is mounted read-only from the host; a volume-only backup is incomplete. Keep the original configuration and key when changing images or companion bundles. Never generate a replacement key for existing ciphertext. Set container `TZ` to the server local time zone; native Java uses the operating-system zone. The system clock and zone must both be correct.

Stop the verified sole application instance, then back up the complete `IDICT_HOME`, bundle checksum, Java/Word/driver versions and service configuration. Back up SQLite after shutdown, including any WAL/SHM files; use consistent vendor backups for external platforms. Preserve the relationship among `secrets/connection.key`, encrypted credentials, attachments, the sample namespace file, exports and difference files. Redis samples additionally require backups of this instance's owned sample keys and values; platform tables alone are insufficient, and other applications' keys must remain untouched.

Restore to independent directories/databases, verify hashes and permissions, then start one instance and check accounts, grants, source configuration, classification/rules, notes, samples and exports. Switch only after validation. Never start both original and restored instances against one platform. Configuration and secrets must not enter Git, the website or reports.

After formal V1 is frozen, append upgrades beginning at V2. Pre-release V1–V13 development databases are not formal V1; renumbering or clearing migration history is not a conversion. They require stopped backups, a separately initialized V1, lossless table transfer and comparisons. Environment-owned conversion tools and historical migration archives stay outside formal source distributions.
