#!/usr/bin/env bash
set -euo pipefail

release=$(cd "$(dirname "$0")" && pwd)
cd "$release/.."
jar="$release/programacion-0.0.1-SNAPSHOT.jar"
sha=${1:?Indique el SHA256 del JAR}
base=${2:?Indique el commit base}
printf '%s  %s\n' "$sha" "$jar" | sha256sum --check --status
test -f "$release/ActualizarEsquema.java"
cp -p app.jar "$release/app-anterior.jar"
cp -p VERSION.txt "$release/VERSION-anterior.txt"

cambio=0
recuperar() {
  codigo=$?
  if [ "$codigo" -ne 0 ]; then
    if [ "$cambio" -eq 1 ]; then
      cp -p "$release/app-anterior.jar" app.jar.restaurar
      mv -f app.jar.restaurar app.jar
      cp -p "$release/VERSION-anterior.txt" VERSION.txt
    fi
    docker compose up -d --no-deps --force-recreate app || true
    echo 'La actualización falló. Se intentó recuperar la aplicación anterior. Revisar el estado de las migraciones.' >&2
  fi
}
trap recuperar EXIT
docker compose stop app
docker compose --profile preparacion run --rm --no-deps --entrypoint sh inicializar -c \
  'cd /tmp && jar xf /work/'"$(basename "$release")"'/programacion-0.0.1-SNAPSHOT.jar && java -cp "BOOT-INF/lib/*" /work/'"$(basename "$release")"'/ActualizarEsquema.java'
cp "$jar" app.jar.siguiente
chmod 644 app.jar.siguiente
mv -f app.jar.siguiente app.jar
cambio=1
printf '%s + cambios locales; sha256=%s\n' "$base" "$sha" > VERSION.txt
docker compose up -d --no-deps --force-recreate app
for intento in $(seq 1 60); do
  if docker compose logs --no-color app 2>&1 | grep -q 'Started ProgramacionApplication'; then
    echo 'Aplicación iniciada con la nueva versión.'
    exit 0
  fi
  sleep 2
done
echo 'La aplicación no confirmó su arranque a tiempo.' >&2
exit 1
