#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
umask 077
mkdir -p respaldos
fecha=$(date -u +%Y%m%dT%H%M%SZ)
for servicio in db evolution-db; do
  if [ "$servicio" = db ]; then usuario=turnos_owner; base=turnos; else usuario=evolution; base=evolution; fi
  archivo="respaldos/${base}-${fecha}.dump"
  docker compose exec -T "$servicio" pg_dump -U "$usuario" -Fc "$base" > "${archivo}.parcial"
  docker compose exec -T "$servicio" pg_restore --list < "${archivo}.parcial" > /dev/null
  mv "${archivo}.parcial" "$archivo"
done
echo "Respaldos completados: $fecha"
