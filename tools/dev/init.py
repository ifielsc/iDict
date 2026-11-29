# Copyright (c) 2026 ifielsc
# SPDX-License-Identifier: MIT
"""Register and initialize an isolated SQLite development environment."""
import argparse
import json
import os
from pathlib import Path
import secrets
import subprocess

ROOT = Path(__file__).resolve().parents[2]
parser = argparse.ArgumentParser()
parser.add_argument("--env", required=True, help="New environment ID, or a registered empty environment")
parser.add_argument("--port", type=int, default=8080)
args = parser.parse_args()
if not args.env or any(c not in "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_" for c in args.env):
    parser.error("Environment ID must contain letters, digits, hyphens or underscores")
if not 1024 <= args.port <= 65535:
    parser.error("Port must be between 1024 and 65535")
runtime = ROOT.parent / "runtime" / args.env
if (runtime / "data" / "platform.db").exists() or (runtime / "secrets" / "bootstrap.properties").exists():
    parser.error("Environment already initialized; configuration and passwords are never overwritten")
runtime.mkdir(parents=True, exist_ok=True)
registration = runtime / "resources.md"
if not registration.exists():
    registration.write_text(f"# iDict environment {args.env}\n\nRegistered before provisioning.\n\n- Runtime: {runtime.as_posix()}\n- SQLite: data/platform.db (new)\n- Backend: 127.0.0.1:{args.port}\n- Accounts: independent generated administrator\n- Reports: runs/verify-001/reports\n- No source databases, Redis or shared services.\n", encoding="utf-8")
for name in ("data", "config", "secrets", "runs/verify-001/temp", "runs/verify-001/reports"):
    (runtime / name).mkdir(parents=True, exist_ok=True)
secret_dir = runtime / "secrets"
if os.name == "nt":
    owner = subprocess.check_output(["whoami"], text=True).strip()
    subprocess.run(["icacls", str(secret_dir), "/inheritance:r", "/grant:r", owner + ":(OI)(CI)F"], check=True, capture_output=True)
else:
    secret_dir.chmod(0o700)
password = secrets.token_urlsafe(24)
bootstrap = secret_dir / "bootstrap.properties"
bootstrap.write_text("idict.bootstrap.enabled=true\nidict.bootstrap.username=administrator\nidict.bootstrap.password=" + password + "\n", encoding="utf-8")
key_file = secret_dir / "connection.key"
if not key_file.exists():
    key_file.write_text(secrets.token_hex(32) + "\n", encoding="utf-8")
if os.name != "nt":
    bootstrap.chmod(0o600)
    key_file.chmod(0o600)
config = runtime / "config" / "application.properties"
config.write_text(
    f"spring.datasource.url=jdbc:sqlite:{runtime.as_posix()}/data/platform.db\n"
    f"idict.runtime-directory={runtime.as_posix()}\n"
    "idict.platform-db=sqlite\n"
    f"server.port={args.port}\n"
    f"spring.config.import=file:{bootstrap.as_posix()}\n",
    encoding="utf-8",
)
(runtime / "environment.json").write_text(json.dumps({"environment": args.env, "status": "INITIALIZED", "platform": "sqlite", "port": args.port, "external_services": []}, indent=2) + "\n", encoding="utf-8")
print(f"Initialized {runtime}. Credentials are in secrets/bootstrap.properties (not printed).")

