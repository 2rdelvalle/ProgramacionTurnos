# Revisión del informe de pruebas v1 — 1 de diciembre de 2026

Proyecto de programación de turnos de Sociedad Portuaria Mardique. Revisión local para la sesión de aceptación de Sistemas. La numeración sigue el orden del PDF de ocho páginas entregado por QA.

| N.º | Página | Hallazgo del informe | Resultado y evidencia |
| --- | --- | --- | --- |
| 1 | 1 | Notificar el horario al teléfono del colaborador | WhatsAppPortTest verifica contra un servidor HTTP de prueba que se envía al celular de la ficha con prefijo de país y que un motivo largo se conserva completo. RecepcionGestionTest comprueba ajustes y reenvíos. Falta la prueba de recepción física con el teléfono corporativo en la VM de la reunión. |
| 2 | 2 | Error al guardar 100 propuestas dominicales | EntregaOperativaTest crea 100 personas y guarda las 100 fichas del domingo de 7 a. m. a 7 p. m. Comprueba el incremento exacto y la ausencia de borradores. LoteHttpTest comprueba el envío grande por HTTP. |
| 3 | 3 | Inactivar al colaborador e impedir nuevas gestiones | La inactivación exige motivo. El perfil oculta la vigencia previa y bloquea cambios de datos, salario, aptitudes y novedades. Al elegir reactivación se habilita una nueva vigencia opcional. El retiro conserva historial y fecha, impide renovar y excluye de nuevas asignaciones. EstadosLaboralesTest y EntregaOperativaTest cubren el estado, la selección, la consulta de retirados y la renovación. |
| 4 | 3 | Controlar caracteres, longitud y errores visibles | limites-texto.test.cjs comprueba límites en el cliente. BloquesRutasValidacionTest y EntregaOperativaTest cubren el filtrado del servidor, los duplicados y los nombres demasiado largos. Son pruebas representativas de los validadores compartidos. |
| 5 | 4 | Editar y eliminar cargos | EstadosLaboralesTest verifica permisos, rechazo de duplicados y conservación de las relaciones al renombrar. BajaDeCatalogosTest y EntregaOperativaTest cubren el retiro lógico del catálogo y su motivo. |
| 6 | 4 | Entrada y salida con a. m. o p. m. | Revisión de las plantillas de Programaciones, Personal del día y Transporte. Se muestran las horas efectivas y se distinguen entrada y salida. La presentación del control nativo de edición de hora depende de la configuración regional del dispositivo. |
| 7 | 5 | Mostrar los importes en pesos colombianos | PerfilColaboradorPantallaTest y NivelacionPantallaTest comprueban el prefijo COP y el formato de importes. |
| 8 | 5 | Mostrar al líder el estado laboral de su personal | EstadosLaboralesTest comprueba alcance por área, períodos de ausencia, licencia de maternidad, retiro y privacidad de las observaciones. En Colaboradores, el filtro de retirados es independiente del listado habitual. |
| 9 | 6 | Distinguir «Ajustada» con una etiqueta naranja | FlujoProgramacionTest comprueba el estado y el horario ajustado. La hoja entrega.css asigna el tono naranja a la etiqueta de ajuste. La aprobación del contraste visual por QA se realiza en la interfaz. |
| 10 | 7 | Ver cena, merienda y avisos del área | Personal del día consulta alimentación y vehículo por persona. ActualizacionesCoordinadoresTest verifica el alcance de los avisos, la actualización por eventos y el historial de leídos. |
| 11 | 7 | Recepción de alimentos y seguimiento de salida, en camino y entrega | Cobertura parcial respecto al texto original. RecepcionGestionTest valida responsable, resultado, observación e historial por día. Por la decisión posterior de operación, Recepción de alimentos muestra recepción completa o con novedad y se retiró Transporte de esa pantalla. Falta que QA acepte este alcance en lugar de exigir tres etapas visibles para ambos servicios. |
| 12 | 8 | Visualizar la ruta programada del vehículo | TransportePantallaTest y BloquesRutasValidacionTest verifican el reporte, la residencia, el sentido de la ruta y la compatibilidad del horario. El reporte del día distingue vehículos y horarios. La implementación es un listado operativo de pasajeros y destinos. |
| 13 | 8 | Manual del usuario, manual técnico y funciones del negocio | Manual de usuario de 13 páginas organizado por rol con 18 capturas. El manual técnico documenta arquitectura, reglas de consistencia, mensajería, diagnóstico y pruebas. Ambos se entregan en Word y PDF. |

## Evidencia y límites

- 424 pruebas de Maven (unitarias, web e integración) y 29 pruebas JavaScript. La suite Java se ejecutó sobre una copia aislada de PostgreSQL. El envío de WhatsApp en pruebas usa un servidor local simulado.
- Para la aceptación, Sistemas puede abrir un perfil inactivo, elegir Activar / renovar para ver el campo de fecha, consultar un perfil retirado y verificar que allí solo queda el dato de retiro en el resumen del estado.
- Para cerrar el caso de mensajería, en la versión instalada en la VM se requiere una programación de prueba, un celular autorizado y la confirmación de recepción. Registre el día, horario efectivo y resultado. No incluya el teléfono completo en el acta.
- La instalación de esta compilación en la VM y la certificación formal corresponden a etapas posteriores a esta revisión local.
