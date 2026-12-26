#!/bin/sh
set -eu
cd "$(dirname "$0")"
if [ "$(id -u)" = 0 ]; then
    echo 'Run prepare.sh as the VM deployment user without sudo.' >&2
    exit 1
fi
umask 077
test -s ../docs/sql/init.sql
mkdir -p .private
chmod 700 .private
if [ ! -e .env ]; then
    if [ -e .private/users.acl ]; then
        echo 'Missing .env. Restore the original VM credentials before starting.' >&2
        exit 1
    fi
    python3 - <<'PY'
import secrets

with open(".env", "x", encoding="ascii") as out:
    for name in ("MYSQL_ROOT_PASSWORD", "DB_PASSWORD", "REDIS_PASSWORD"):
        out.write(f"{name}={secrets.token_hex(32)}\n")
PY
fi
chmod 600 .env
mkdir -p uploads
python3 - <<'PY'
import base64
import hashlib
import os
import re
import secrets
from pathlib import Path

values = dict(re.findall(r"^(\w+)=([0-9a-f]{64})$", Path(".env").read_text(), re.M))
passwords = {values.get(k) for k in ("MYSQL_ROOT_PASSWORD", "DB_PASSWORD", "REDIS_PASSWORD")}
if None in passwords or len(passwords) != 3:
    raise SystemExit("Invalid credentials. Restore the original .env.")
digest = hashlib.sha256(values["REDIS_PASSWORD"].encode()).hexdigest()
acl = Path(".private/users.acl")
line = f"user default on #{digest} ~* &* +@all\n"
if acl.exists() and acl.read_text() != line:
    raise SystemExit("Redis ACL and .env disagree. Verify the original credentials.")
if not acl.exists():
    acl.write_text(line)
# The Redis container reads this single bind-mounted file as a non-root user.
acl.chmod(0o444)

env = Path(".env")
server = Path(".private/server.env")
if "VM_UID=" in env.read_text() and not server.exists():
    raise SystemExit("Restore .private/server.env before restarting the server.")
for key, value in (("VM_UID", os.getuid()), ("VM_GID", os.getgid())):
    match = re.search(rf"^{key}=(.*)$", env.read_text(), re.M)
    if not match:
        with env.open("a") as out:
            out.write(f"{key}={value}\n")
    elif match[1] != str(value):
        raise SystemExit("Run as the original VM deployment user.")

if not server.exists():
    with server.open("x") as out:
        out.write(f"JWT_SECRET={secrets.token_hex(48)}\n")
        for name, size in (("AES_KEY", 32), ("AES_IV", 16)):
            encoded = base64.b64encode(secrets.token_bytes(size)).decode("ascii")
            out.write(f"{name}={encoded}\n")
        out.write(f"APP_AUTH_DEMO_CODE={secrets.randbelow(900000) + 100000}\n")
server.chmod(0o600)
settings = dict(line.split("=", 1) for line in server.read_text().splitlines() if "=" in line)
if (len(settings.get("JWT_SECRET", "")) < 32
        or not re.fullmatch(r"[0-9]{6}", settings.get("APP_AUTH_DEMO_CODE", ""))
        or any(len(base64.b64decode(settings.get(key, ""), validate=True)) != size
               for key, size in (("AES_KEY", 32), ("AES_IV", 16)))):
    raise SystemExit("Verify .private/server.env before restarting the server.")
PY
docker compose config --quiet
