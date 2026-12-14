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
@Service @RequiredArgsConstructor @Transactional @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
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
 public ProgramacionExtendido obtener(Long id){return programacion.obtener(id);}
 private ProgramacionExtendido bloquear(Long id){var p=obtener(id);em.lock(p,jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);em.refresh(p);return p;}
 private void editable(ProgramacionExtendido p){if(!Set.of(EstadoProgramacion.APROBADA,EstadoProgramacion.AJUSTADA,EstadoProgramacion.NOTIFICADA).contains(p.getEstado()))throw new IllegalArgumentException("Solo puede modificar programaciones aprobadas que aún no se hayan ejecutado o cerrado.");}
 public void cambiar(Long id,String accion,LocalDateTime inicio,LocalDateTime fin,String motivo){
  motivo=TextoSeguro.motivo(motivo);var p=bloquear(id);editable(p);
  if(!Set.of("editar","retirar").contains(accion))throw new IllegalArgumentException("Acción no válida.");
  if(accion.equals("editar")){
   if(inicio==null||fin==null||!fin.isAfter(inicio)||Duration.between(inicio,fin).compareTo(Duration.ofHours(24))>0)throw new IllegalArgumentException("Indique un horario válido de hasta 24 horas.");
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
  db.update("UPDATE notificacion_sms SET estado='CANCELADO',ultimo_error='Programación modificada; aviso anterior anulado' WHERE programacion_id=? AND estado IN ('PENDIENTE','FALLIDO')",id);
  if(accion.equals("retirar"))p.setEstado(EstadoProgramacion.CANCELADA);
  else {p.setInicioAjustado(inicio);p.setFinAjustado(fin);p.setHorasAjustadas(BigDecimal.valueOf(Duration.between(inicio,fin).toMinutes()).divide(BigDecimal.valueOf(60),2,RoundingMode.HALF_UP));p.setMotivoAjuste(motivo);p.setEstado(EstadoProgramacion.AJUSTADA);}
  repo.saveAndFlush(p);
  if(accion.equals("retirar")) sms.crearCancelacion(p); else sms.crearActualizacion(p);
  seguimiento.evento(p.getArea().getId(),"programacion_extendido",id,accion.equals("retirar")?"RETIRO INDIVIDUAL":"AJUSTE INDIVIDUAL",motivo);
  for(var servicio:servicios)seguimiento.evento(p.getArea().getId(),"programacion_extendido",id,"SERVICIO DESVINCULADO",servicio.get("tipo")+" "+servicio.get("referencia")+": "+motivo.substring(0,Math.min(400,motivo.length())));
  if(accion.equals("retirar"))db.update("INSERT INTO actualizacion_area(area_id,titulo,mensaje,dia,emisor_id) VALUES(?,?,?,?,?)",p.getArea().getId(),"Cambio de programación",p.getColaborador().getNombreCompleto()+": "+(accion.equals("retirar")?"retirado del bloque":"horario actualizado; revisar comida y transporte"),p.getInicioEfectivo().toLocalDate(),usuario.principal().usuarioId());
 }
 public Long agregar(Long referencia,Long colaborador,String motivo,String excepcion){
  motivo=TextoSeguro.motivo(motivo);var base=bloquear(referencia);editable(base);
  var nueva=programacion.crear(new PropuestaNueva(colaborador,base.getArea().getId(),base.getTipo(),base.getTipoOperacion()==null?null:base.getTipoOperacion().getId(),base.getInicioEfectivo(),base.getFinEfectivo(),motivo,false,null,excepcion));
  nueva.setBloqueId(base.getBloqueId());repo.saveAndFlush(nueva);programacion.enviar(nueva.getId());programacion.aprobar(nueva.getId(),motivo);
  seguimiento.evento(base.getArea().getId(),"programacion_extendido",nueva.getId(),"AÑADIDO AL BLOQUE",motivo);return nueva.getId();
 }
 public List<Map<String,Object>> candidatos(Long id){var p=obtener(id);return db.queryForList("SELECT id,nombres || ' ' || apellidos AS nombre FROM colaborador WHERE area_id=? AND activo=true AND fecha_retiro IS NULL ORDER BY apellidos,nombres",p.getArea().getId());}
 public void notificar(Long id){var p=bloquear(id);if(p.getEstado()==EstadoProgramacion.APROBADA||p.getEstado()==EstadoProgramacion.AJUSTADA){programacion.notificar(id);return;}
  if(p.getEstado()!=EstadoProgramacion.NOTIFICADA)throw new IllegalArgumentException("Esta programación no está pendiente de notificación.");
  var ultimo=db.queryForList("SELECT id,estado FROM notificacion_sms WHERE envio_whatsapp AND programacion_id=? ORDER BY id DESC LIMIT 1",id);
  if(ultimo.isEmpty() || "CANCELADO".equals(ultimo.getFirst().get("estado"))){sms.crearAsignacion(p);return;}
  if(!"FALLIDO".equals(ultimo.getFirst().get("estado")))throw new IllegalArgumentException("El mensaje ya fue enviado o sigue en cola.");
  sms.reintentar(((Number)ultimo.getFirst().get("id")).longValue());
 }
}
