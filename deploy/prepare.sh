#!/bin/sh
set -eu
cd "$(dirname "$0")"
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
python3 - <<'PY'
import hashlib
import re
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
PY
docker compose config --quiet
