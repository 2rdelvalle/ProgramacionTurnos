package com.mardique.programacion.service;
import java.time.*;
import java.math.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.jdbc.core.JdbcTemplate;
import com.mardique.programacion.domain.*;
import com.mardique.programacion.repository.*;
import com.mardique.programacion.security.ActualUsuario;
import jakarta.persistence.EntityManager;
@Service @RequiredArgsConstructor @Transactional @PreAuthorize("hasAnyRole('COORD_OPERACIONES','COORD_AREA','TALENTO_HUMANO','ADMIN')")
public class GestionProgramacionService {
 private final ProgramacionService programacion;
 private final ProgramacionExtendidoRepository repo;
 private final ColaboradorNoDisponibleRepository ausencias;
 private final ColaboradorRepository colaboradores;
 private final com.mardique.programacion.service.asignacion.ValidarLimiteHorasSemanalesRule semanal;
 private final JdbcTemplate db;
 private final SeguimientoOperativoService seguimiento;
 private final ActualUsuario usuario;
 private final EntityManager em;
 private final NotificacionSmsService sms;
 private final ConfiguracionNotificacionThService notificacionesTh;
 public ProgramacionExtendido obtener(Long id){
  var turno = programacion.obtener(id);
  verificarAreaDeEdicion(turno);
  return turno;
 }
 private void verificarAreaDeEdicion(ProgramacionExtendido turno) {
  var actor = usuario.principal();
  if (actor.tieneRol(TipoUsuarioRol.ADMIN) || actor.tieneRol(TipoUsuarioRol.TALENTO_HUMANO)) return;
  for (var area : List.of(turno.getArea().getId(), turno.getColaborador().getArea().getId())) {
   if (!actor.areaIds().contains(area))
    throw new com.mardique.programacion.security.AccesoFueraDeAlcanceException(actor.getUsername(), area);
  }
 }
 private ProgramacionExtendido bloquear(Long id){
  var p = obtener(id);
  em.refresh(p, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
  verificarAreaDeEdicion(p);
  return p;
 }
 private void editable(ProgramacionExtendido p){if(!Set.of(EstadoProgramacion.APROBADA,EstadoProgramacion.AJUSTADA,EstadoProgramacion.NOTIFICADA).contains(p.getEstado()))throw new IllegalArgumentException("Solo puede modificar programaciones aprobadas que aún no se hayan ejecutado o cerrado.");}
 private boolean pendiente(ProgramacionExtendido p) {
  return p.getEstado()==EstadoProgramacion.ENVIADA || p.getEstado()==EstadoProgramacion.EN_REVISION_TH;
 }

 public int cambiarBloque(List<String> seleccion, String accion, String campo, Integer minutos, String motivo) {
  if (seleccion == null || seleccion.isEmpty() || seleccion.size() > 100)
   throw new IllegalArgumentException("Seleccione entre 1 y 100 turnos.");
  boolean retirar = "retirar".equals(accion);
  if (!retirar && (!Set.of("adelantar","atrasar").contains(accion) || campo == null || !Set.of("completo","entrada","salida").contains(campo) || minutos == null || minutos < 1 || minutos > 1440))
   throw new IllegalArgumentException("Indique un desplazamiento de 1 a 1440 minutos.");
  var filas = new TreeMap<Long,String[]>();
  for (String fila : seleccion) {
   var partes = fila.split("/",-1);
   if (partes.length != 4 || filas.put(Long.valueOf(partes[0]), partes) != null)
    throw new IllegalArgumentException("Selección inválida. Actualice el listado.");
  }
  var turnos = new ArrayList<ProgramacionExtendido>();
  for (var fila : filas.entrySet()) {
   var turno = bloquear(fila.getKey());
   var inicio = turno.getInicioEfectivo();
   var fin = turno.getFinEfectivo();
   var datos = fila.getValue();
   if (!inicio.equals(LocalDateTime.parse(datos[1])) || !fin.equals(LocalDateTime.parse(datos[2]))
       || !turno.getEstado().name().equals(datos[3]))
    throw new IllegalStateException("Uno de los turnos cambió. Revise el listado y vuelva a seleccionarlo.");
   turnos.add(turno);
  }
  long ajuste = retirar ? 0 : "adelantar".equals(accion) ? -minutos : minutos;
  // Al mover tramos contiguos de una persona, liberar primero el extremo de destino.
  var orden = Comparator.comparing(ProgramacionExtendido::getInicioEfectivo);
  turnos.sort(ajuste > 0 ? orden.reversed() : orden);
  for (var turno : turnos) {
   LocalDateTime inicio = turno.getInicioEfectivo();
   LocalDateTime fin = turno.getFinEfectivo();
   if (!retirar) {
    if (campo.equals("completo") || campo.equals("entrada")) inicio = inicio.plusMinutes(ajuste);
    if (campo.equals("completo") || campo.equals("salida")) fin = fin.plusMinutes(ajuste);
   }
   aplicar(turno, retirar ? "retirar" : "editar", inicio, fin, motivo);
  }
  return filas.size();
 }

 public void cambiar(Long id,String accion,LocalDateTime inicio,LocalDateTime fin,String motivo){
  aplicar(bloquear(id), accion, inicio, fin, motivo);
 }
 @PreAuthorize("hasAnyRole('COORD_OPERACIONES','COORD_AREA') and !hasAnyRole('TALENTO_HUMANO','ADMIN')")
 public int notificarCambioATh(Long id) {
  var turno = bloquear(id);
  var actor = usuario.principal();
  if (turno.getEstado() != EstadoProgramacion.AJUSTADA && turno.getEstado() != EstadoProgramacion.CANCELADA)
   throw new IllegalStateException("Solo se notifican turnos ajustados o cancelados.");
  String celular = notificacionesTh.telefono();
  if (celular == null || celular.isBlank())
   throw new IllegalStateException("Configure el celular de Talento Humano en Sistemas → Usuarios y accesos antes de enviar avisos.");
  // Fallar aquí con un aviso visible en pantalla. Si se dejaba solo en cola,
  // el coordinador veía éxito aunque Evolution estuviera apagado o sin vincular.
  sms.verificarConexionWhatsapp();
  String cambio;
  if (turno.getEstado() == EstadoProgramacion.CANCELADA) cambio = "Turno cancelado";
  else if (turno.getInicioEfectivo().isBefore(turno.getInicioProgramado())
      || turno.getFinEfectivo().isBefore(turno.getFinProgramado())) cambio = "Horario adelantado";
  else if (turno.getInicioEfectivo().isAfter(turno.getInicioProgramado())
      || turno.getFinEfectivo().isAfter(turno.getFinProgramado())) cambio = "Horario atrasado";
  else cambio = "Horario ajustado";
  var formato = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy hh:mm a");
  String horario = turno.getInicioEfectivo().format(formato) + " → " + turno.getFinEfectivo().format(formato);
  String motivo;
  if (turno.getEstado() == EstadoProgramacion.CANCELADA) {
   // La cancelación no reemplaza el motivo original del extendido. Su motivo
   // propio queda en la incidencia operativa asociada a este turno.
   var motivosCancelacion = db.queryForList("""
       SELECT motivo FROM incidencia_operativa
        WHERE entidad='programacion_extendido' AND entidad_id=? AND evento='RETIRO INDIVIDUAL'
        ORDER BY fecha DESC, id DESC LIMIT 1
       """, String.class, id);
   motivo = motivosCancelacion.isEmpty() ? "No se registró el motivo de cancelación."
       : motivosCancelacion.get(0);
  } else {
   motivo = turno.getMotivoAjuste() == null ? turno.getMotivo() : turno.getMotivoAjuste();
  }
  String detalleServicios = turno.getEstado() == EstadoProgramacion.CANCELADA
      ? "Transporte y alimentación se liberaron automáticamente."
      : "Revisar transporte y alimentación: las asignaciones anteriores se liberaron.";
  String mensaje = "*SOCIEDAD PORTUARIA MARDIQUE*\n"
      + "Talento Humano | Novedad de turno\n\n"
      + "*" + turno.getColaborador().getNombreCompleto() + "*\n"
      + "• Área: " + turno.getArea().getNombre() + "\n"
      + "• Cambio: " + cambio + "\n"
      + "• Horario: " + horario + "\n"
      + "• Motivo: " + motivo + "\n"
      + "• Reportó: " + actor.nombreCompleto() + "\n\n"
      + detalleServicios;
  int existentes = db.queryForObject("SELECT count(*) FROM notificacion_sms WHERE programacion_id=? AND colaborador_id IS NULL AND tipo='AVISO_TALENTO_HUMANO' AND envio_whatsapp AND celular_destino=? AND estado IN ('PENDIENTE','ENVIADO') AND mensaje=?", Integer.class, id, celular, mensaje);
  if (existentes > 0) throw new IllegalStateException("Este aviso ya fue enviado o sigue en cola para Talento Humano.");
  db.update("INSERT INTO notificacion_sms(colaborador_id,programacion_id,tipo,celular_destino,mensaje,estado,envio_whatsapp) VALUES(NULL,?,'AVISO_TALENTO_HUMANO',?,?,'PENDIENTE',true)", id, celular, mensaje);
  return 1;
 }
 private void aplicar(ProgramacionExtendido p, String accion, LocalDateTime inicio, LocalDateTime fin, String motivo) {
  Long id = p.getId();
  motivo = TextoSeguro.motivo(motivo);
  boolean enRevision = pendiente(p);
  if (!enRevision) editable(p);
  if(!Set.of("editar","retirar").contains(accion))throw new IllegalArgumentException("Acción no válida.");
  if(accion.equals("editar")){
   if(inicio==null||fin==null||!fin.isAfter(inicio)||Duration.between(inicio,fin).compareTo(Duration.ofHours(24))>0)throw new IllegalArgumentException("Indique un horario válido de hasta 24 horas.");
   if(inicio.equals(p.getInicioEfectivo()) && fin.equals(p.getFinEfectivo()))throw new IllegalArgumentException("El horario coincide con el actual. Modifique la entrada o la salida.");
   if(!p.getColaborador().disponibleEn(inicio.toLocalDate())||!p.getColaborador().disponibleEn(fin.minusNanos(1).toLocalDate()))throw new IllegalArgumentException("El colaborador no está disponible en esas fechas.");
   colaboradores.bloquearPorId(p.getColaborador().getId());
   var persona=List.of(p.getColaborador().getId());
   if(!ausencias.findSolapadosDe(persona,inicio,fin).isEmpty())throw new IllegalArgumentException("El horario coincide con una ausencia.");
   if(repo.findChoqueDeHorarioEfectivo(persona,inicio,fin,List.of(EstadoProgramacion.CANCELADA,EstadoProgramacion.RECHAZADA)).stream().anyMatch(o->!o.getId().equals(id)))throw new IllegalArgumentException("El horario coincide con otra programación.");
   var errores=semanal.validar(new PropuestaNueva(p.getColaborador().getId(),p.getArea().getId(),p.getTipo(),null,inicio,fin,motivo,false,null,null));
   if(!errores.isEmpty())throw new PropuestaIncompletaException(errores);
  }
  // La confirmación de servicios no puede seguir asociada a un horario anterior.
  var servicios=db.queryForList("SELECT 'Alimentación' AS tipo,lista_id AS referencia FROM lista_alimentacion_persona WHERE programacion_id=? UNION ALL SELECT 'Transporte',viaje_id FROM viaje_pasajero WHERE programacion_id=?",id,id);
  db.update("UPDATE lista_alimentacion SET responsable_id=NULL WHERE responsable_id=? AND id IN(SELECT lista_id FROM lista_alimentacion_persona WHERE programacion_id=?)",p.getColaborador().getId(),id);
  db.update("DELETE FROM lista_alimentacion_persona WHERE programacion_id=?",id);
  db.update("UPDATE viaje_transporte SET responsable_recepcion_id=NULL WHERE responsable_recepcion_id=? AND id IN(SELECT viaje_id FROM viaje_pasajero WHERE programacion_id=?)",p.getColaborador().getId(),id);
  db.update("DELETE FROM viaje_pasajero WHERE programacion_id=?",id);
  boolean yaNotificado = db.queryForObject("SELECT EXISTS(SELECT 1 FROM notificacion_sms WHERE programacion_id=? AND envio_whatsapp AND estado='ENVIADO' AND tipo IN ('CONFIRMACION','ASIGNACION','ACTUALIZACION'))",Boolean.class,id);
  db.update("UPDATE notificacion_sms SET estado='CANCELADO',ultimo_error='Programación modificada; aviso anterior anulado' WHERE programacion_id=? AND estado='PENDIENTE'",id);
  if(accion.equals("retirar"))p.setEstado(EstadoProgramacion.CANCELADA);
  else {p.setInicioAjustado(inicio);p.setFinAjustado(fin);p.setHorasAjustadas(BigDecimal.valueOf(Duration.between(inicio,fin).toMinutes()).divide(BigDecimal.valueOf(60),2,RoundingMode.HALF_UP));p.setMotivoAjuste(motivo);if (!enRevision) p.setEstado(EstadoProgramacion.AJUSTADA);}
  repo.saveAndFlush(p);
  // Editar o retirar una programación que aún no se notificó no debe crear
  // un aviso de WhatsApp ni mostrar un falso estado FALLIDO en Personal de hoy.
  if (yaNotificado) {
   if(accion.equals("retirar")) sms.crearCancelacion(p); else sms.crearActualizacion(p);
  }
  seguimiento.evento(p.getArea().getId(),"programacion_extendido",id,accion.equals("retirar")?"RETIRO INDIVIDUAL":"AJUSTE INDIVIDUAL",motivo);
  for(var servicio:servicios)seguimiento.evento(p.getArea().getId(),"programacion_extendido",id,"SERVICIO DESVINCULADO",servicio.get("tipo")+" "+servicio.get("referencia")+": "+motivo.substring(0,Math.min(400,motivo.length())));
  var actor = usuario.principal();
  if (!actor.tieneRol(TipoUsuarioRol.ADMIN) && !actor.tieneRol(TipoUsuarioRol.TALENTO_HUMANO)) {
   String verbo = accion.equals("retirar") ? "canceló" : "editó";
   var formato = java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
   String mensaje = actor.nombreCompleto()+" ("+actor.getUsername()+") "+verbo+" el turno de "+p.getColaborador().getNombreCompleto()
     +" ("+p.getInicioEfectivo().format(formato)+" – "+p.getFinEfectivo().format(formato)+"). Motivo: "+motivo;
   db.update("INSERT INTO actualizacion_area(area_id,titulo,mensaje,dia,emisor_id) VALUES(?,?,left(?,500),?,?)",
     p.getArea().getId(),"Turno actualizado por coordinación",mensaje,p.getInicioEfectivo().toLocalDate(),actor.usuarioId());
  }
  if(accion.equals("retirar"))db.update("INSERT INTO actualizacion_area(area_id,titulo,mensaje,dia,emisor_id) VALUES(?,?,?,?,?)",p.getArea().getId(),"Cambio de programación",p.getColaborador().getNombreCompleto()+": "+(accion.equals("retirar")?"retirado del bloque":"horario actualizado; revisar comida y transporte"),p.getInicioEfectivo().toLocalDate(),usuario.principal().usuarioId());
 }
 @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
 public Long agregar(Long referencia,Long colaborador,String motivo,String excepcion){
  motivo=TextoSeguro.motivo(motivo);var base=bloquear(referencia);editable(base);
  var nueva=programacion.crear(new PropuestaNueva(colaborador,base.getArea().getId(),base.getTipo(),base.getTipoOperacion()==null?null:base.getTipoOperacion().getId(),base.getInicioEfectivo(),base.getFinEfectivo(),motivo,false,null,excepcion));
  nueva.setBloqueId(base.getBloqueId());repo.saveAndFlush(nueva);programacion.enviar(nueva.getId());programacion.aprobar(nueva.getId(),motivo);
  seguimiento.evento(base.getArea().getId(),"programacion_extendido",nueva.getId(),"AÑADIDO AL BLOQUE",motivo);return nueva.getId();
 }
 @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
 public List<Map<String,Object>> candidatos(Long id){var p=obtener(id);return db.queryForList("SELECT id,nombres || ' ' || apellidos AS nombre FROM colaborador WHERE area_id=? AND activo=true AND fecha_retiro IS NULL ORDER BY apellidos,nombres",p.getArea().getId());}
 @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
 public void notificar(Long id){var p=bloquear(id);if(p.getEstado()==EstadoProgramacion.APROBADA||p.getEstado()==EstadoProgramacion.AJUSTADA){programacion.notificar(id);return;}
  if(p.getEstado()!=EstadoProgramacion.NOTIFICADA)throw new IllegalArgumentException("Esta programación no está pendiente de notificación.");
  var ultimo=db.queryForList("SELECT id,estado FROM notificacion_sms WHERE envio_whatsapp AND programacion_id=? ORDER BY id DESC LIMIT 1",id);
  if(ultimo.isEmpty() || "CANCELADO".equals(ultimo.getFirst().get("estado"))){sms.crearAsignacion(p);return;}
  if(!"FALLIDO".equals(ultimo.getFirst().get("estado")))throw new IllegalArgumentException("El mensaje ya fue enviado o sigue en cola.");
  sms.reintentar(((Number)ultimo.getFirst().get("id")).longValue());
 }
}
