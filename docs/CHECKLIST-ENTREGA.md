# Checklist de entrega

## Sistemas y favicon — 23 de noviembre

- [x] Favicon sustituido por `images/Logo.png` en acceso, layout y páginas independientes; ruta `/favicon.ico` redirige al logo.
- [x] Panel exclusivo de Sistemas en `/sistemas/usuarios`: crear cuentas, cambiar usuario/nombre, activar/inactivar, restablecer contraseña y asignar roles y áreas.
- [x] Motivo obligatorio y auditoría del cambio, sin almacenar contraseñas ni hashes en la auditoría.
- [x] Invalidación de sesiones cuando cambian los permisos o datos de acceso; protección contra retirar el último administrador y contra la autoinactivación.
- [x] Respaldo `target/antes-usuarios-v34.dump` y migración V34 aplicados sobre la base actual.
- [x] Última verificación: 42 pruebas aprobadas, sin fallos ni errores; empaquetado correcto. Registro: `target/usuarios-entrega.log`.

Las áreas se asignan a cuentas con roles. COORD_AREA se limita a esas áreas; COORD_OPERACIONES conserva además el alcance implícito de Operaciones. Los roles con alcance universal mantienen acceso a todas las áreas.

## Seguridad y asignación masiva — revisión previa a producción

- [x] Ciclo de sesión, CSRF y mensajes de formulario vencido corregidos y probados.
- [x] Cambio de contraseña, revocación de sesiones y límite de intentos de acceso.
- [x] Cabeceras de seguridad, diagnóstico restringido y perfil prod sin claves locales de respaldo.
- [x] Asignación masiva por POST, conteo personas × días, selección paginada y bloqueo de doble envío.
- [x] Aptitudes masivas sin duplicación ni prolongación involuntaria de vigencias.
- [x] Interacciones discretas y reflejos animados eliminados.
- [ ] Despliegue: cambiar claves de demostración de todas las cuentas activas y configurar HTTPS/credenciales/privilegios de base. Requiere configuración del entorno real de producción.

Detalle y límites: [SEGURIDAD-PRODUCCION.md](SEGURIDAD-PRODUCCION.md).

Se trabaja sobre el proyecto y la base actuales. Sin confirmaciones nativas del navegador.

- [x] Guardado de lotes de 100 propuestas y límites de parámetros HTTP.
- [x] Validaciones de nombres, documento duplicado, longitudes y errores visibles.
- [x] Colaboradores: inactivar, vigencia temporal, renovar y comentarios con motivo.
- [x] Baja lógica de cargos y áreas con motivo, preservando el historial.
- [x] Aptitudes: botones alineados y detalle de la persona fuera del selector.
- [x] Horarios de entrada y salida AM/PM, importes COP y estado ajustado naranja.
- [x] Motivos al eliminar listas de alimentación y viajes.
- [x] Seguimiento del día, notificaciones por área y campana.
- [x] Alimentación: responsable programado, salida, en camino y recepción con resultado.
- [x] Transporte: salida, en camino y entrega, con trazabilidad.
- [x] Historial diario de incidencias, actor y motivos.
- [x] Parámetros laborales editables por Sistemas con vigencia y motivo.
- [x] Diseño móvil y optimización de consultas/formularios.
- [x] Compilación y pruebas de regresión, permisos y mapeos con la base actual.

## Validación y alcance

- Base actual: programacion_db. Migración V33 aplicada y validada. Respaldo previo en target/antes-entrega-v33.dump.
- 79 pruebas Java aprobadas y 10 pruebas JavaScript aprobadas. Incluye 100 fichas por HTTP real, guardado de 100 domingos de 7 AM a 7 PM, permisos, vigencia temporal y entrega de alimentación/transporte.
- Los datos creados por las nuevas pruebas de negocio se revierten al terminar; la auditoría de intentos usa la política existente de transacciones independientes.
- Sin navegador ni vista previa. Los ajustes responsive están implementados; queda la revisión visual en dispositivos reales por el equipo de entrega.
- Los controles nativos de hora conservan valores ISO para el servidor y muestran una ayuda AM/PM. Las tablas, reportes, chips y mensajes usan 12 horas.
- Inactivar o vencer la vigencia bloquea nuevas propuestas; no cancela automáticamente programaciones históricas o aprobadas.
- Cargos y áreas se dan de baja lógicamente, conservando referencias e historial.
- Incidencias está restringida a Sistemas. Notificaciones conserva el alcance por área. La campana cuenta propuestas enviadas pendientes (ENVIADA/EN_REVISION_TH), excluye INGRESO y borradores; disminuye al resolverlas. No es un contador de mensajes sin leer.

## Acceso a las funciones

| Función | Ruta | Perfil |
|---|---|---|
| Personal y asignaciones del día | /programaciones/dia | Usuarios autenticados, según área |
| Notificaciones y gestiones | /notificaciones/area | Usuarios autenticados, según área |
| Historial diario | /incidencias | Sistemas (ADMIN) |
| Inactivación y renovación | /colaboradores/{id}/editar, sección Acción y vigencia | Talento Humano |
| Baja de cargos y áreas | /catalogos/organizacion | Sistemas (ADMIN) |
| Responsables, recepción y rutas | /entregas | Talento Humano / Sistemas |
| Parámetros y vigencias | /sistemas/parametros | Sistemas (ADMIN) |

El ejecutable de esta revisión es `target/programacion-actualizado.jar`, generado con `mvn package -Pentrega`. El perfil de entrega evita el bloqueo de Windows al intentar renombrar un JAR que está abierto. Hay que detener la instancia anterior y arrancar este artefacto para cargar las modificaciones.

## Revisión de diseño y flujos del 20 de noviembre

- [x] Acción, vigencia y motivo dentro de la edición de cada colaborador.
- [x] Retirados el HTML independiente de vigencias, su enlace lateral y el botón de la lista. La ruta anterior redirige a Colaboradores.
- [x] Personal inactivo o vencido accesible desde el listado para renovarlo.
- [x] Guardar datos del perfil conserva el estado; los cambios de estado se realizan en su formulario específico.
- [x] Áreas y cargos: un selector por catálogo y motivo obligatorio para la baja.
- [x] Recepción y rutas: selección por día y registro, mostrando únicamente el detalle seleccionado; responsables consultados solo para esa lista.
- [x] Parámetros con nombres comprensibles, unidades, porcentajes, valor vigente e historial plegable sin opciones repetidas.
- [x] Iconos locales, estado activo del menú, cabeceras, tarjetas y estilos móviles siguiendo la identidad existente.
- [x] Aptitud repetida informa que ya está asignada, sin aviso falso de éxito.
- [x] La edición conserva áreas y cargos históricos dados de baja, sin admitir nuevas asignaciones a esos elementos.

No se abrió navegador ni vista previa. Las pruebas de esta revisión usan la base actual y revierten sus datos de negocio al finalizar.

Validación de esta revisión: **37 pruebas Java aprobadas**, sin fallos ni errores (`target/revision-ux-final.log`); empaquetado aprobado (`target/revision-ux-empaquetado.log`). Incluyen selección de responsables y viajes, aptitud repetida, porcentaje 25 → 0,25 en base, baja con motivo e inactivación con regreso al perfil.

## Revisión del 23 de noviembre: permisos, extensiones y avisos

- [x] Contraseñas administradas únicamente por Sistemas; retirada la entrada lateral «Mi contraseña».
- [x] Incidencias y áreas/cargos exclusivos de Sistemas, con controles HTTP y de servicio.
- [x] INGRESO no pasa por el tope de horas extra; EXTENDIDO conserva su validación.
- [x] Preparar extensión devuelve una ficha de tipo EXTENDIDO, sin crear borradores. Cancelar y repetir no persiste datos; Guardar usa el flujo validado del formulario.
- [x] Corregidas expresiones de estado en programaciones, revisión y lote que podían interrumpir el renderizado. AJUSTADA se presenta en naranja.
- [x] Resultado de formularios mostrado en diálogo central con OK, manteniendo errores visibles y sin confirmaciones nativas del navegador.
- [x] Campana con apertura por hover/clic, recientes y enlace a todas las actualizaciones; retirada la navegación lateral duplicada. Consulta cada 20 segundos mientras la pestaña está visible.
- [x] Botones de personal del día y recepción/rutas separados de las cabeceras, extensión con espacio y texto explícito; cabeceras y tarjetas nuevas con identidad compartida y adaptación móvil.

No se limpiaron borradores existentes: podrían corresponder a trabajo legítimo. No se abrió navegador; la comprobación visual en dispositivos sigue pendiente.

Validación final: **92 pruebas Java y 17 pruebas JavaScript aprobadas**, sin fallos. Incluye guardado de 100 propuestas, enlace HTTP de 100 fichas, preparar/cancelar/repetir, permisos, contador de campana y sesiones. Ejecutable actualizado generado correctamente. Evidencia: target/entrega-final-interfaz.log y target/js-regresiones.log.

## Corrección de campana y tarjetas del 23 de noviembre

- [x] Causa de campana inactiva identificada: script situado dentro de un comentario HTML. Movido al bloque real de scripts del layout.
- [x] Recursos de campana, avisos y estilos con versión para renovar la caché.
- [x] Prueba de regresión que elimina comentarios del HTML y exige que los scripts estén realmente incluidos; prueba de hover, clic, contador y enlaces.
- [x] NOTIFICADA y distintivo Notificado en gris; AJUSTADA conserva naranja.
- [x] Personal del día e incidencias con tarjetas de registros, encabezados con iconos y filtros en tarjeta, espacios y estilos móviles compartidos.
- [x] Conservados y verificados permisos exclusivos de Sistemas, avisos centrales con OK y enlace de recepción/rutas debajo de la cabecera de alimentación.

El log adjunto por el usuario registra la expresión inválida de programacion-revision.html de las 07:37/07:41. Esa expresión ya está corregida y se vuelve a comprobar con el renderizado de revisión completo.

Validación de esta corrección: 58 pruebas Java y 19 pruebas JavaScript aprobadas; empaquetado correcto en target/programacion-actualizado.jar. Sin navegador ni base temporal. Evidencia: target/campana-entrega.log y target/js-campana.log.

## Horas ejecutadas y avisos para coordinadores

- Horas ejecutadas muestra únicamente EJECUTADA, las horas registradas y el cierre por Talento Humano/Sistemas. Eliminada la opción Notificada de esa pantalla.
- Registrar horas trabajadas se mantiene accesible desde Programaciones, en una pantalla separada, para conservar la confirmación real antes del cierre.
- Talento Humano/Sistemas puede enviar «Recordar a encargados de área enviar extendidos» desde Notificaciones y actualizaciones.
- Los coordinadores reciben recordatorios, aprobaciones/ajustes aprobados, asignaciones de alimentación, asignaciones de transporte y cierres de turno en su campana y en el historial de actualizaciones por día.
- Los avisos respetan el área y disponen de lectura individual por usuario mediante «Marcar actualizaciones como leídas». La campana de TH conserva el contador de propuestas enviadas pendientes.
- Los avisos automáticos se guardan en la misma transacción del cambio, mediante disparadores de base de datos; un rollback no deja un aviso de una operación fallida. Guardar el mismo estado no repite el aviso.
- Migración V35 aplicada a la base actual; respaldo previo en target/antes-avisos-v35.dump. No se recrea el historial anterior: los nuevos avisos corresponden a cambios posteriores a la migración.

Validación: 52 pruebas Java y 19 JavaScript aprobadas. Repetidas y aprobadas las 3 pruebas específicas tras añadir la comprobación del HTML de registro de horas. Evidencia: target/coord-entrega-final.log, target/registro-horas-final.log, target/js-coordinadores.log. JAR de entrega generado; sin navegador ni base temporal.

## Usabilidad, equipo y vehículos — 23 de noviembre

- [x] Favicon reemplazado por Icon180.png proporcionado por el usuario, conservando el logo principal.
- [x] Aviso falso al abrir Colaboradores corregido: no se generan diálogos a partir de campos vacíos o mensajes ocultos.
- [x] Cerrar deshabilitado hasta el fin efectivo del turno (incluye ajustes y cruce de medianoche); servidor aplica el mismo bloqueo usando America/Bogota.
- [x] Horas reales editables en Ejecutadas, con motivo, límite de 24 horas y actualización del registro existente.
- [x] Mi equipo: entrada de coordinadores, colaboradores de sus áreas, horas del mes e historial de turnos, alimentación y transporte. Historial limitado a 100 turnos del mes; alcance validado en consultas.
- [x] Vehículos: horarios rápidos de ingreso/salida, cuadro de placa y destino, disponibilidad por horario y exclusión de vehículos en camino. Crear requiere guardar; cancelar no genera ruta. Hora y fecha se pueden ajustar. La disponibilidad no supone duración del trayecto cuando no está registrada.
- [x] Retirado Preparar extensión del listado.
- [x] Retirada emergencia del formulario; excepción visible y bloqueada hasta que el candidato requiera nivelación o aptitud, entonces obligatoria. Servidor conserva sus validaciones.
- [x] Selector de personal muestra horas ejecutadas y signos −, =, + respecto al promedio del área en el mes de la propuesta. Compatibilidad primero, menor acumulado después; refresca al regresar a la ventana.
- [x] Pendientes de hoy eliminada por petición posterior del usuario: sin pantalla, ruta ni enlaces.

Sin navegador ni base temporal. Ajustes visuales implementados; inspección visual en dispositivos pendiente.

Entrega final de usabilidad: 64 pruebas Java y 22 JavaScript aprobadas. Ejecutable target/programacion-actualizado.jar generado correctamente. Evidencia: target/entrega-usabilidad.log y target/usabilidad-js.log. Pendientes de hoy retirada y ruta comprobada como no disponible.

## Reorganización e historial con demostración — 23 de noviembre

- Inicio de sesión devuelve Inicio para todos los perfiles. Retirado Mi equipo del menú.
- Historial accesible junto a Turno en Colaboradores, con cifras del mes, gráfica de seis meses y turnos/servicios. Respeta el alcance por área y explica cuando un mes no tiene datos.
- Retirada la pantalla y enlace Registrar horas trabajadas. Se conserva la edición de horas de registros ejecutados.
- Ruta trasladada a Transporte; retiradas las tarjetas Nueva salida y Nuevo ingreso. Vehículos conserva su catálogo.
- Cabeceras alineadas a la izquierda, texto y motivo de horas distribuido en filas y columnas legibles, aviso de recordatorio con destinatarios y explicación.
- Límites en campos de escritura: maxlength, truncado al pegar y control de etiquetas/caracteres de control; nombres admiten letras (incluidas tildes) y espacios, documentos alfanuméricos. Contraseñas conservan sus símbolos. Servidor rechaza longitudes excesivas incluso sin JavaScript.
- Menú Datos de Sistemas con accesos visibles. Horarios de alimentación configurables solo por Sistemas, con motivo auditado; selección usa las horas configuradas y las listas previas no se alteran.
- Cuenta sololectura (rol AUDITOR) desactivada, sesiones revocadas; rol retirado de altas. Referencias históricas conservadas.
- V36 aplicada: configuración de alimentación y marca/modelo de vehículo.

### Datos de presentación solicitados

Respaldo anterior: target/antes-demostracion-20261123.dump. Carga explícita en docs/carga-demostracion-20261123.sql, transaccional y sin SMS. No se ejecuta automáticamente al arrancar.

24 colaboradores ficticios DEMO26; 816 turnos entre junio y noviembre de 2026; 744 registros de horas; 4 vehículos con modelos Toyota Hiace, Renault Master, Chevrolet N300 y Mercedes-Benz Sprinter y placas DEMO; 760 listas de alimentación con responsables y estados; rutas y pasajeros para mostrar trazabilidad. Personas de demostración separadas del personal previo.

Los cursos de seguridad portuaria y control de carga y sus asociaciones son ejemplos de demostración identificados como tales: no certifican requisitos reales de trabajo. Los datos ficticios no deben usarse para liquidación real. La cuenta auditor se desactivó conservando auditoría.

No se abrió navegador ni se creó base temporal. La inspección visual en dispositivos reales sigue pendiente.

Validación final: 69 pruebas Java verificadas entre la ejecución general y la repetición de las 9 pruebas de administración tras corregir la expectativa del favicon; 23 pruebas JavaScript aprobadas. Empaquetado BUILD SUCCESS. Evidencia: target/reorganizacion-entrega.log, target/reorganizacion-empaquetado.log y target/reorganizacion-js.log. Ejecutable generado: target/programacion-actualizado.jar.

## Ajustes de notificaciones, listas y presentación — 23/11/2026
- [x] Guardar propuestas crea y envía el lote en una sola transacción; cancelar no escribe registros.
- [x] Retirados el selector de borrador y sus textos del flujo actual; registros antiguos ocultos en consultas operativas y actividad, conservando el respaldo histórico.
- [x] Auditoría de cambios de estado confirmada junto con la operación de negocio.
- [x] Notificaciones leídas visibles durante cinco minutos; historial separado con búsqueda, fechas y paginación.
- [x] Entrada y salida con hora AM/PM y fecha separadas; corregido texto `ñ}` y espacio de errores de envío.
- [x] Ajustada con etiqueta naranja suave, tarjetas de aprobación sin resúmenes por área y tonos amarillos atenuados.
- [x] Estilo compartido para horarios, recepción/rutas, organización, usuarios y parámetros; menú activo en horarios.
- [x] Ventanas con texto ajustable, espacio interior y desplazamiento en móvil; paginadores con contraste legible.
- [x] Grupo Datos oculto para Sistemas.
- [x] Eliminación de alimentación conserva la elegibilidad para reasignar aun con cambio de horarios.
- [x] Transporte admite reasignar turnos ejecutados/cerrados tras eliminar el viaje.
- [x] Regresión: 67 pruebas Java y 23 JavaScript aprobadas. Repetición final focalizada tras filtro histórico.
- [x] Base actual: migración V37; respaldo previo `target/antes-ajustes-notificaciones-20261123.dump`.
- [x] Sin navegador ni base de datos temporal.

## Retirada de demostración — 23/11/2026
- [x] Respaldo completo antes de la limpieza: target/antes-retirar-demo-20261123.dump.
- [x] Retirados 24 colaboradores DEMO26, 816 programaciones, 744 registros de horas, 758 listas de alimentación, 64 rutas, 4 vehículos y 2 destinos ficticios.
- [x] Retiradas las 2 aptitudes ilustrativas y sus asociaciones; limpiados avisos y eventos vinculados a la demostración.
- [x] Conservados los 68 colaboradores anteriores; todos sus nombres y apellidos en mayúsculas.
- [x] Ejecutado en una transacción de la base actual; validación final sin restos DEMO26 en personas, vehículos, programación, listas, rutas ni avisos.
- [x] Carga automática de demostración continúa deshabilitada. No requiere recompilar ni reiniciar.

## Estados laborales, cargos y retiro — 23/11/2026
- [x] Colaboradores muestra estado laboral al coordinador: activo, inactivo, vigencia vencida, retirado y novedades vigentes con fechas.
- [x] Ingreso/extendido informa la etiqueta concreta de la ausencia y su rango (vacaciones, incapacidad, maternidad, etc.), sin exponer observaciones privadas.
- [x] Catálogo incorpora licencia de maternidad.
- [x] Sistemas edita nombre de cargo con motivo, rechazo de duplicados y auditoría del antes/después; conserva relaciones.
- [x] Retirada la barra, casillas y selección masiva de aptitudes del listado de colaboradores; aptitudes individuales permanecen en el perfil.
- [x] Retiro lógico desde perfil: fecha efectiva y motivo obligatorios, inactivación y conservación del historial. Renovar vigencia no revierte un retiro.
- [x] Restricciones para nuevas propuestas, aprobación, turno, alimentación y transporte de personal no disponible por estado/vigencia.
- [x] Migración V38 aplicada a la base actual, con respaldo previo antes-retiro-laboral-20261123.dump.
- [x] 29 pruebas Java y 23 JavaScript aprobadas; JAR actualizado generado.
- [x] Base final conserva 68 colaboradores, cero DEMO26 y cero retiros introducidos por pruebas. Las pruebas de retiro se revirtieron.
