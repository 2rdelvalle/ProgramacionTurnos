# Revisión de seguridad y asignación masiva

## Ampliación del 23 de noviembre: administración por Sistemas

Sistemas dispone de **Usuarios y accesos** (`/sistemas/usuarios`), protegido tanto en controlador como en servicio por ADMIN. Permite crear/inactivar cuentas, renombrar el usuario, restablecer su contraseña, cambiar roles y asignar áreas. El motivo es obligatorio. El cambio y su auditoría se confirman en la misma transacción; los hashes y contraseñas nunca forman parte del historial.

V34 añade una versión de sesión al usuario. Cada modificación administrativa incrementa esa versión y revoca sus sesiones previas en la siguiente petición. Los cambios en su propia cuenta también cierran la sesión. El panel evita dejar la aplicación sin administrador activo e impide que Sistemas se inhabilite o se quite su propio rol.

El favicon usa el logo Mardique existente. Respaldo previo: `target/antes-usuarios-v34.dump`. V34 aplicada a la base actual. Último empaquetado y verificación: **42 pruebas aprobadas**, incluido el ciclo real de acceso por HTTP y la selección masiva; registro `target/usuarios-entrega.log`.

## Implementado

- Token CSRF ligado a la sesión, enmascarado y generado antes de escribir el HTML. No se deshabilitó la protección para resolver el 403.
- Inicio con formulario vencido vuelve al acceso con explicación. Un POST autenticado con token inválido conserva el rechazo 403 y no ejecuta la acción. El historial del navegador recarga las páginas restauradas para evitar reutilizar formularios anteriores.
- Cierre de sesión por POST, invalidación de sesión y limpieza de cookies. Cookies HttpOnly y SameSite=Lax; tiempo de sesión de 30 minutos. Las cookies Secure se activan en el perfil prod.
- Contraseña propia en **Mi contraseña**: exige la contraseña actual, confirmación y al menos 12 caracteres, con límite de 72 bytes para bcrypt. El cambio se audita sin guardar la contraseña ni el hash en la auditoría.
- Las sesiones de cuentas inactivadas o con contraseña modificada se revocan en su siguiente petición. El cambio de contraseña cierra inmediatamente la sesión que lo realizó.
- Límite de 20 intentos de inicio por minuto y dirección de conexión; responde 429 con Retry-After. Almacenamiento acotado en memoria. Configurable mediante `app.seguridad.intentos-por-minuto`.
- Endpoints de diagnóstico restringidos a ADMIN. CSP, bloqueo de marcos y objetos, política de referencia del mismo origen y permisos de cámara/micrófono/geolocalización deshabilitados.
- Errores sin trazas, excepciones ni detalles de enlace de datos en respuestas. Los logs de acceso denegado no incluyen el token CSRF.
- Datos de demostración e inicializador de usuarios deshabilitados por defecto. El perfil prod bloquea el arranque con claves compartidas de demostración o hashes inválidos.
- Preparación masiva mediante POST: motivo e identificadores no viajan en la URL. Contador personas × días, selección diferenciada de página/resultado, límite de 100 y bloqueo de doble envío.
- El servidor rechaza lotes excesivos sin truncarlos, personas inexistentes/inactivas, fechas fuera de vigencia y horas iguales. Las aptitudes masivas conservan las vigencias existentes y serializan los envíos sobre cada colaborador para evitar duplicados concurrentes.
- Retirados reflejos animados de botones/cabeceras. Selección de filas, estados de procesamiento, foco visible y transiciones discretas con respeto por movimiento reducido.

## Antes de publicar

1. Cambiar las contraseñas de **todas las cuentas activas de demostración**, incluida la de Sistemas. Puede hacerlo cada titular en **Mi contraseña**. Las pruebas de acceso confirman que aún existen credenciales de demostración en la base actual; no se cambiaron contraseñas de usuarios sin entregarles sus credenciales.
2. Configurar `DB_URL`, `DB_USER` y `DB_PASSWORD` en el entorno del servicio. Usar un usuario de aplicación con los permisos necesarios, sin privilegios de superusuario; separar la ejecución de migraciones cuando el despliegue lo permita. El perfil prod exige estas variables y no usa el valor local de respaldo.
3. Terminar HTTPS en el servidor/proxy y activar `--spring.profiles.active=prod`. No activar prod en una dirección HTTP: las cookies Secure no se enviarán.
4. Limitar el acceso directo al backend y a PostgreSQL. Con un proxy, el límite local de acceso puede agrupar conexiones por IP del proxy; complementar con limitación en el proxy y ajustar el máximo local. No se confía directamente en cabeceras X-Forwarded-For aportadas por clientes.
5. Mantener copias de seguridad, verificar una restauración y revisar cuentas/áreas/roles autorizados antes de la entrega.

## Alcance y límites

- No se creó una base temporal ni se usó navegador/vista previa. Las pruebas de negocio se ejecutan sobre la base actual con reversión de sus datos; la auditoría existente tiene transacciones independientes.
- La CSP mantiene `unsafe-inline` para scripts/estilos porque las plantillas actuales contienen código en línea. No equivale a una CSP estricta con nonces. Se mantiene el escape de Thymeleaf y no se agregaron representaciones HTML sin escapar de entradas del usuario.
- La limitación de acceso es por instancia; un despliegue con varias instancias requiere un límite compartido en el proxy/gateway. La sesión de 30 minutos sigue el tiempo de acceso HTTP; el sondeo de notificaciones puede mantener actividad mientras una pestaña permanece visible.
- No es una certificación de ausencia de vulnerabilidades, una prueba de penetración ni una auditoría completa de dependencias. Queda pendiente la revisión visual en dispositivos reales, conforme a la restricción de no usar navegador.

Referencia utilizada para el manejo de tokens y sesiones: [Spring Security — CSRF](https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html).

## Validación

- 56 pruebas Java de regresión aprobadas: seguridad, permisos, entrar/salir/entrar con tokens extraídos del HTML, revocación de sesiones, preparación y guardado de 100 propuestas y envío HTTP real de 100 fichas.
- 15 pruebas JavaScript aprobadas: selección paginada, límite personas × días, bloqueo de doble envío, diálogos y candidatos asíncronos.
- Registros: `target/seguridad-regresion.log` y `target/seguridad-entrega.log`.
- Ejecutable: `target/programacion-actualizado.jar`. Debe detenerse la instancia anterior antes de iniciar el nuevo JAR; no ejecutar simultáneamente el JAR e IntelliJ en el puerto 8080.

## Cuenta restringida configurada el 25/11/2026
- Cuenta de ejecución: programacion_app. Sin superusuario, creación de bases, roles, tablas ni TRUNCATE; sin escritura en flyway_schema_history.
- Se permite SELECT/INSERT/UPDATE/DELETE sobre las tablas de negocio y uso de secuencias: las funciones existentes necesitan eliminar asociaciones.
- Credencial aleatoria en config/database-local.properties, excluida de Git y protegida mediante ACL del usuario de Windows y SYSTEM. No copiarla a repositorios.
- Respaldo anterior: target/antes-seguridad-db.dump.
- Flyway desactivado para ejecución normal. Futuras migraciones deben aplicarse con una cuenta administradora en una fase separada, antes de iniciar la aplicación.
- Arranque: `java -jar target/programacion-actualizado.jar --spring.profiles.active=prod`, con DB_URL, DB_USER y DB_PASSWORD configurados en el entorno. El perfil prod exige HTTPS para las cookies y bloquea cuentas con contraseñas conocidas de demostración. Configurar HTTPS y cambiar esas claves antes de publicar.
- Revisión SQL: parámetros enlazados en JDBC/JPA; nombres dinámicos de catálogo restringidos a area/cargo; los IN dinámicos construyen únicamente marcadores ?, no valores. Las pruebas de filtros verifican rechazo de cargas de inyección sin ejecutar sentencias destructivas.

## Ajuste solicitado: conexión postgres
La configuración volvió a usar postgres. El bloqueo de arranque por cuenta administrativa se retiró y Flyway vuelve a estar habilitado para actualizar esquemas antiguos. La cuenta programacion_app queda existente, sin uso por esta configuración. En la VM, conservar DB_URL y DB_PASSWORD propios; no copiar credenciales locales. Hacer respaldo de la VM antes de aplicar el JAR, porque su versión del esquema puede diferir de esta máquina.
