# Despliegue de Mardique en VM

El directorio del servidor es `/home/rrodelo/turnos-produccion`.
El JAR se compila con Java 21 desde el commit registrado en `VERSION.txt`.
No copiar configuraciones locales ni contraseñas al repositorio.

## Primera instalación

1. Instalar Docker y Compose. Copiar los archivos de este directorio y el JAR como `app.jar`.
2. Ejecutar `bash preparar.sh`. Genera secretos aleatorios en `.env` (permiso 600), descarga las imágenes y prepara las bases privadas.
3. Leer la contraseña inicial sin mostrarla ni guardarla en el historial:

```bash
read -rsp 'Contraseña inicial de Sistemas: ' ADMIN_PASSWORD; echo
export ADMIN_PASSWORD
docker compose --profile preparacion run --rm inicializar
unset ADMIN_PASSWORD
docker compose up -d
```

El inicializador **rechaza una base con tablas existentes**. Nunca ejecutarlo sobre una base en uso. Aplica las migraciones del JAR, elimina los datos históricos de demostración antes de arrancar el aplicativo y crea únicamente `sistemas` con rol ADMIN. Conserva catálogos organizacionales, novedades, aptitudes, operaciones, parámetros y horarios rápidos. Los turnos, colaboradores, salarios, vehículos, asignaciones, comidas y mensajes quedan vacíos. No se inventan identificaciones para importar la planta.

La aplicación usa `programacion_app`, sin superusuario, creación de roles, bases, tablas ni TRUNCATE. Flyway permanece desactivado en la ejecución normal. Las futuras migraciones requieren una fase separada con la cuenta propietaria y un respaldo previo; este inicializador no es un actualizador.

## Acceso

Acceso interno: `https://10.10.240.7`. Caddy emite el certificado usando una CA interna. Sistemas debe distribuir su certificado raíz por un canal confiable o reemplazarlo por el certificado corporativo antes de habilitar el uso general. No desactivar la validación TLS en los navegadores.

La sesión expira tras 10 minutos de inactividad. El backend y las bases no publican puertos. Evolution solo escucha en loopback 8085: administrarlo mediante un túnel SSH, nunca exponer la clave de API en una URL pública.

```bash
ssh -L 8085:127.0.0.1:8085 -p 4223 rrodelo@10.10.240.7
```

La instancia de WhatsApp es `mardique-produccion`; necesita vincular el dispositivo. Sin conexión no se debe informar un envío exitoso. No probar mensajes contra colaboradores reales sin coordinar el destinatario.

## Respaldo y operación

`bash respaldar.sh` genera dumps privados de ambas bases y verifica su catálogo. Probar una restauración en una base separada y conservar una copia fuera de la VM. Los volúmenes de sesiones WhatsApp y certificados también deben incluirse en las copias de infraestructura; no ejecutar `docker compose down -v`.

Revisar `docker compose ps`, `docker compose logs --tail=100 app` y la disponibilidad del acceso HTTPS después de cada cambio. Mantener `.env`, respaldos y claves fuera de Git.
