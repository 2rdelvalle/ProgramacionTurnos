#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
umask 077
python3 - <<'PY'
import pathlib, secrets
p = pathlib.Path('.env')
if not p.exists():
    p.write_text(''.join(k+'='+secrets.token_hex(32)+'\n' for k in
        ['DB_OWNER_PASSWORD','DB_APP_PASSWORD','EVOLUTION_KEY','EVOLUTION_DB_PASSWORD']))
PY
chmod 600 .env
if [ -f programacion-0.0.1-SNAPSHOT.jar ]; then mv programacion-0.0.1-SNAPSHOT.jar app.jar; fi
docker compose config --quiet
docker compose pull
docker compose up -d db evolution-db redis
