# WhatsApp de turnos en la máquina virtual

El aplicativo guarda el aviso en su PostgreSQL al guardar el turno. Un proceso del aplicativo lo envía a Evolution, que usa la sesión de WhatsApp vinculada por QR. Redis y el PostgreSQL del archivo compose-whatsapp.yml son internos de Evolution. Los registros de personal y turnos siguen en la base del aplicativo.

## Instalación en una VM Linux con Docker Compose

1. Copie compose-whatsapp.yml a un directorio permanente del servidor. Desde ese directorio, cree el archivo de secretos **solo en la primera instalación**.

```sh
umask 077
test -f .env.whatsapp || {
  echo "EVOLUTION_KEY=$(openssl rand -hex 32)"
  echo "EVOLUTION_DB_PASSWORD=$(openssl rand -hex 32)"
} > .env.whatsapp
docker compose --env-file .env.whatsapp -f compose-whatsapp.yml up -d
docker compose --env-file .env.whatsapp -f compose-whatsapp.yml ps
```

2. Actualice la imagen del aplicativo con el JAR programacion-whatsapp-turnos.jar. Conserve las variables de su base de datos y añada el perfil whatsapp a los perfiles habituales. Añada EVOLUTION_INSTANCE=mardique, EVOLUTION_KEY con el mismo secreto del paso anterior y EVOLUTION_URL=http://evolution:8080 al servicio del aplicativo. Para que ese nombre resuelva, añada la red externa mardique-whatsapp_default al servicio, además de su red actual. En la sección networks del Compose del aplicativo declare esa red con external: true. Si Java corre directamente en la VM, use http://127.0.0.1:8085. Respalde la base de turnos antes de aplicar migraciones pendientes.

3. Para vincular desde su PC use un túnel privado: ssh -L 18085:127.0.0.1:8085 usuario@servidor. En otra ventana PowerShell ejecute lo siguiente. El secreto solicitado es EVOLUTION_KEY del servidor.

```powershell
$base = 'http://127.0.0.1:18085'
$clave = Read-Host 'Clave de Evolution' -AsSecureString
$h = @{apikey=[Net.NetworkCredential]::new('', $clave).Password}
$instancias = Invoke-RestMethod "$base/instance/fetchInstances" -Headers $h
if (-not ($instancias | Where-Object name -eq 'mardique')) {
    Invoke-RestMethod "$base/instance/create" -Headers $h -Method Post -ContentType application/json -Body '{"instanceName":"mardique","integration":"WHATSAPP-BAILEYS"}' | Out-Null
}
$qr = Invoke-RestMethod "$base/instance/connect/mardique" -Headers $h
$ruta = Join-Path $env:TEMP 'mardique-vm-qr.png'
if ($qr.base64) {
    [IO.File]::WriteAllBytes($ruta,[Convert]::FromBase64String(($qr.base64 -split ',')[-1]))
    Invoke-Item $ruta
}
```

4. Escanee el QR con el celular institucional en Dispositivos vinculados. Compruebe que la instancia indique open consultando /instance/connectionState/mardique con la misma clave. Elimine la imagen temporal. Apague la instancia de desarrollo que procese la misma cola antes de habilitar el nuevo aplicativo. Pruebe un turno, un ajuste y un retiro con una sola persona.

5. Conserve los volúmenes datos e instancias y respalde el archivo de secretos. Al reiniciar, Evolution reutiliza la sesión. Si el celular desvincula la VM, repita el paso del QR. Personal de hoy muestra Enviado cuando WhatsApp confirma la salida del mensaje. Mientras solo exista el identificador de Evolution, el aviso permanece pendiente. Aplique el compose actualizado para registrar los acuses en Evolution. WhatsApp en el teléfono del colaborador permite verificar la recepción real.
