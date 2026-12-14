#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
directorio=$(pwd)
# A las 07:00 UTC (02:00 de Colombia); conserva otras tareas del usuario.
tarea="0 7 * * * /bin/bash $directorio/respaldar.sh >> $directorio/respaldos.log 2>&1"
{ crontab -l 2>/dev/null || true; printf '%s\n' "$tarea"; } | awk '!seen[$0]++' | crontab -
echo 'Respaldo diario programado a las 02:00 de Colombia.'
