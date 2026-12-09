# Installation and operation

[简体中文](../../zh-CN/deployment/README.md) · [Design home](../design/README.md)

iDict 1.1.0 is a single-instance application with its frontend embedded in one JAR and SQLite by default. Native Windows/Linux installs require Java 21; Linux also requires Bash, coreutils and util-linux. Native Word export requires LibreOffice. The Linux/amd64 Docker image includes Java, LibreOffice and Chinese fonts.

Download matching files from the [1.1.0 Release](https://github.com/ifielsc/iDict/releases/tag/v1.1.0). Choose `idict-1.1.0-native.zip` for Windows or `idict-1.1.0-native.tar.gz` for Linux; their contents are identical. Docker ZIP/TAR.GZ includes companion files and `images/idict-1.1.0-linux-amd64.tar`. Project source and third-party source are separate assets.

Before extraction, use `Get-FileHash -Algorithm SHA256 <file>` or `sha256sum --check --ignore-missing SHA256SUMS.txt` against the release's `SHA256SUMS.txt`. External checksums cover archives; each package's `MANIFEST.json` covers extracted files. Hashes verify byte integrity, not digital signatures.

Support baselines are MySQL 8+, PostgreSQL 12+, Oracle 11g+ and SQL Server 2016+; SQLite is platform storage only. See [compatibility and verification](../development/p6.md) for exact tested versions and limits. Published V1 is immutable. Fresh 1.1.0 installations apply V1 then V2; existing 1.0.0 installations apply V2 only. Never share a platform database or data directory between running instances.

## Windows

Extract the ZIP to a stable path such as `C:/apps/idict-1.1.0-native`. Open PowerShell there and set Java and a data directory outside the installation:

```powershell
$env:JAVA_HOME = 'C:/Java/jdk-21'
$env:IDICT_HOME = 'C:/data/idict'
./idict.cmd configure
./idict.cmd start
./idict.cmd status
```

`configure` only creates missing files; existing configuration, keys and initial passwords are preserved. The initial administrator is `admin`, with a random password in the data home's `secrets/bootstrap.properties`, never printed in startup logs. Open `http://127.0.0.1:8080/admin`, change the password after the first login, set `idict.bootstrap.enabled=false` and clear the initial password in that file. Restarting never resets existing accounts. The reader entry is `/portal`.

`start` launches an independent background process. After a local command reports readiness and returns, the terminal can be closed. `logs` only follows logs; Ctrl+C or closing its window does not stop the application. Ordinary `start` does not register automatic startup. Use `./idict.cmd stop` or `./idict.cmd restart` to stop/restart. Set the same `JAVA_HOME` and `IDICT_HOME` in a new terminal. For WinRM/PowerShell remote administration, use the service commands below: ordinary child processes may be reclaimed when the remote session closes and are not a remote daemon mechanism.

For persistent operation, use Windows services. Before switching the same data home, run `./idict.cmd stop` and verify `status` reports stopped (exit code 3). After verifying process exit, archive `native-process.json` from the data home in your backup directory. In Administrator PowerShell with the same environment variables:

```powershell
./idict.cmd service-install
./idict.cmd service-start
./idict.cmd service-status
```

The service uses WinSW 2.12.0 and low-privilege LocalService, with automatic startup. Closing a window or signing out does not stop it. Grant the service read/execute access to the bundle, Java and LibreOffice. Write runtime settings in the data home's `config/application.yml`, not a console's temporary variables. Use `service-stop` and `service-start`; `service-remove` stops and removes the service while retaining data. Manage service-owned installations with `service-*` commands.

## Linux

Use a dedicated non-root data owner. Extract the Native TAR.GZ and enter `idict-1.1.0-native`:

```sh
export JAVA_HOME=/opt/java21
export IDICT_HOME=/srv/idict-data
chmod +x idict.sh support/*.sh
./idict.sh configure
./idict.sh start
./idict.sh status
```

The data directory must belong to this account and stay outside the installation; an administrator can create and authorize it beforehand. The initial administrator and password file match Windows. After successful background startup the terminal can close. Use `logs`, `restart` and `stop` for logs, restart and shutdown. PID, start time, boot identity and command markers verify process ownership; shutdown timeouts do not force-kill processes.

For persistent operation use systemd. Stop and verify the native process first, archive `native.pid`, then run:

```sh
sudo env IDICT_HOME=/srv/idict-data JAVA_HOME=/opt/java21 ./idict.sh service-install
sudo env IDICT_HOME=/srv/idict-data JAVA_HOME=/opt/java21 ./idict.sh service-start
sudo env IDICT_HOME=/srv/idict-data JAVA_HOME=/opt/java21 ./idict.sh service-status
```

Installation enables automatic startup and uses the non-root owner of the data home. Service paths allow letters, digits and `/._-` only. The service must read/execute the bundle, Java and LibreOffice. Writes are restricted to the data home with private temporary space. `service-stop` stops it; `service-remove` stops and unregisters it while retaining data.

## Minimal configuration

Edit `config/application.yml` in the data home. Defaults are loopback port 8080, SQLite, a one-connection pool and one-day login sessions. For external access configure binding, reverse-proxy HTTPS and `server.servlet.session.cookie.secure`. Keep the server clock and time zone correct.

| Setting | Purpose |
| --- | --- |
| `server.address` / `server.port` | Listen address and port |
| `idict.platform-db` | `sqlite/mysql/oracle/sqlserver/postgresql` |
| `spring.datasource.url/username/password` | Platform connection; never a source fallback |
| `idict.export.word-engine` | Absolute native LibreOffice executable path |
| `spring.data.redis.*` | Independent connection for Redis samples when selected |

Flyway locations follow `idict.platform-db`; do not change migration directories separately. MySQL Connector/J and Oracle JDBC/orai18n are not included in the product JAR. Obtain versions matching the server and character set, place them in the data home's `drivers/` and restart. Consult third-party materials for versions and original licenses.

Install LibreOffice separately for native Word export and configure its executable: the actual installed `soffice.com` on Windows or `soffice` on Linux. Use a short local absolute data path and verify actual Word output. PDF and Excel do not require LibreOffice.

Optional operational defaults are source connect 5 seconds, source read 30 seconds, metadata collection 3 minutes, export retention 24 hours, Word processing 3 minutes and difference retention 30 days. Keys are `idict.source.connect-timeout/read-timeout`, `idict.metadata.collection-timeout`, `idict.export.retention/word-timeout` and `idict.differences.retention`.

Redis is optional and does not affect default health checks when unused. When selected, verify sample reads/writes and failed-task records. `/actuator/health` exposes health without connection details. Native logs rotate by server local date: 10 MB per file, 14-day retention and a 200 MB total cap.

For startup failures check Java 21, occupied ports, directory permissions, the selected data home and logs. Use `service-*` when service ownership is reported. Recover the original key if missing rather than generating a replacement. Check `drivers/` and driver versions when loading fails. Do not clear databases, migration history or accounts to address startup errors.

## Docker

Extract the Docker bundle and enter `idict-1.1.0-docker`. Create `.env` there with `IDICT_TIMEZONE=Asia/Shanghai`, replacing the zone with the server's actual local zone. Configure and start:

```sh
sudo docker load -i images/idict-1.1.0-linux-amd64.tar
sudo bash configure.sh
sudo docker compose up -d
sudo docker compose ps
```

`configure.sh` creates only missing configuration, a connection key and random initial password, setting permissions for container UID 10001. The initial password is in this directory's `secrets/bootstrap.properties`; disable bootstrap after the first login as described for Windows. Manage with `docker compose logs`, `stop` and `start`. Closing a log window does not stop the container.

Host binding defaults to `127.0.0.1:8080`. Set `IDICT_PORT` and `IDICT_BIND_ADDRESS` in `.env` as needed, with HTTPS and access control for external access. Compose uses the imported local image rather than pulling from an unspecified registry. Databases and Redis remain externally supplied.

Configuration, keys and external drivers mount read-only. Runtime data persists in the `idict-data` volume. The container runs non-root with a read-only root filesystem, 512 MB temporary space, a 2 GB memory limit and rotated logs. Do not use `down -v` as ordinary shutdown. The release manifest records image version, architecture and components; adjust limits based on measured workloads.

## Backup, recovery and upgrades

Stop the sole instance before backing up the complete `IDICT_HOME`, package checksums, service configuration and Java/Word/driver versions. Back up SQLite after shutdown, including any WAL/SHM files; use consistent backups for external platforms. Preserve connection keys, ciphertext, attachments, sample namespaces, exports and differences together. Redis samples additionally require backups of this instance's owned keys/values.

Docker backups must include the stopped data volume plus the companion `config/`, `secrets/`, `drivers/`, `.env` and Compose configuration. `connection.key` is mounted from the host; backing up only the volume is incomplete. Retain original configuration and keys when replacing packages or images.

Restore to independent directories/databases, verify hashes and permissions, then run one instance and check login, grants, source configuration, categories/rules, notes, samples and exports. Switch after validation; original and restored instances must never run against the same platform database. Keep a rollback backup.

Formal V1 is frozen; future database upgrades append V2 and later migrations. The 1.1.0 bundle supports formal empty-database initialization or an existing formal 1.1.0 instance; development-era databases are not an automatic-upgrade entry. Never rewrite executed migrations, clear migration history or use full synchronization as an upgrade substitute. Rebuilding a dictionary requires deleting its entire source and adding it again.

## Upgrading formal 1.0.0 to 1.1.0

1. Confirm the current program is the formal v1.0.0 release with its published V1 migration. Rehearse on an independent copy. Old development databases, cleared migration history or source rebuilds are not upgrade paths.
2. Stop the single application and verify process exit. Record service paths, data directory/volume names and old archive hashes. Back up all runtime resources, the platform database and optional Redis samples. Retain the old program, configuration, connection key, attachments, rules, maintained notes and external drivers.
3. Extract verified 1.1.0 into a new installation directory and retain the original data home. For ordinary native processes, use start from the new directory; verify exit before archiving any stale stopped-process record. For Windows/WinSW and Linux/systemd, run service-stop and service-remove from the old package (data retained), then service-install and service-start from the new package with the same IDICT_HOME. Recheck low-privilege service access and Java/Word paths. Do not leave the service pointing at the old installation.
4. For Docker, stop and back up the old container resources, then load the 1.1.0 image. Preserve the Compose project name, existing data volume and config/secrets/drivers mounts. Update distribution files in the backed-up deployment directory while retaining runtime configuration, explicitly set IDICT_IMAGE=idict:1.1.0 and recreate the container. Verify actual volume names first. Never use down -v or replace the connection key by rerunning configure with new secrets.
5. On first startup, V2 converts old business timestamps to their original textual representation and retains nulls; source synchronization is unnecessary. Verify health, system version 1.1.0, successful V2, old business values, notes, permissions, categories, rules, samples, login and four export formats. Restarting must not rerun the migration.
6. Retain the verified old program and complete pre-upgrade backup. On failure or rollback, stop the new instance and restore the pre-upgrade platform database, runtime resources and old program together. Verify service/container paths before starting. MySQL/Oracle DDL cannot rely on uniform transactional rollback; never mark a failed V2 successful manually or revert only the program.

The upgrade neither writes to sources nor removes existing exports. New descriptions can contain non-date text, so external clients must adapt. See [release history](../releases.md). Database V2 and product 1.1.0 use independent numbering.
