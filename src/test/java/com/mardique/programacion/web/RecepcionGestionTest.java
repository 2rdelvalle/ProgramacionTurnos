package com.mardique.programacion.web;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import com.mardique.programacion.service.*;
@SpringBootTest(properties={"app.datosDemostracion=false","app.inicializador.habilitado=false"}) @AutoConfigureMockMvc @Transactional @WithUserDetails("talentohumano")
class RecepcionGestionTest {
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    com.mardique.programacion.notification.NotificacionSmsPort proveedor;

 @Autowired MockMvc mvc;@Autowired JdbcTemplate db;@Autowired GestionProgramacionService gestion;@Autowired SeguimientoOperativoService seguimiento;@Autowired ActualizacionesAreaService avisos;@Autowired jakarta.persistence.EntityManager em;

 @Autowired HoraExtraService horasReales;
 @Autowired ProgramacionService programacion;
 @Autowired PanelEquipoService panel;
 @Autowired com.mardique.programacion.repository.HoraExtraEjecutadaRepository horasRepo;
 @Test void confirmarCorregirYCerrarNoDuplicaHistorialNiNivelacion() throws Exception {
  long p=programa();
  db.update("UPDATE programacion_extendido SET inicio_programado=localtimestamp-interval '8 hours',fin_programado=localtimestamp-interval '1 hour' WHERE id=?",p);
  long persona=persona(p);
  var fecha=db.queryForObject("SELECT inicio_programado::date FROM programacion_extendido WHERE id=?",java.sql.Date.class,p).toLocalDate();
  var tipo=com.mardique.programacion.domain.TipoHoraExtra.TURNO_DIURNO;
  horasReales.confirmarEjecucion(p,new java.math.BigDecimal("7"),tipo,null);
  horasReales.confirmarEjecucion(p,new java.math.BigDecimal("7"),tipo,null);
  horasReales.confirmarEjecucion(p,new java.math.BigDecimal("6"),tipo,"Correccion de las horas reales");
  em.flush();
  assertThat(db.queryForObject("SELECT count(*) FROM hora_extra_ejecutada WHERE programacion_id=?",Long.class,p)).isEqualTo(1);
  var antes=panel.indicadores(persona,fecha);
  var suma=horasRepo.sumarHorasPorColaborador(fecha.withDayOfMonth(1),fecha.withDayOfMonth(fecha.lengthOfMonth()));
  programacion.cerrar(p);em.flush();
  assertThat(panel.indicadores(persona,fecha).get("horas")).isEqualTo(antes.get("horas"));
  assertThat(horasRepo.sumarHorasPorColaborador(fecha.withDayOfMonth(1),fecha.withDayOfMonth(fecha.lengthOfMonth()))).usingRecursiveComparison().isEqualTo(suma);
  assertThat(db.queryForObject("SELECT horas FROM hora_extra_ejecutada WHERE programacion_id=?",java.math.BigDecimal.class,p)).isEqualByComparingTo("6");
  assertThatThrownBy(()->horasReales.confirmarEjecucion(p,new java.math.BigDecimal("8"),tipo,"Intento tras cierre")).isInstanceOf(RuntimeException.class);
 }

 @Autowired CierreTurnosService cierreDirecto;
 @Test void cierreDirectoGuardaHorasAprobadasUnaSolaVez(){
  long p=programa();
  db.update("UPDATE programacion_extendido SET inicio_programado=localtimestamp-interval '9 hours',fin_programado=localtimestamp-interval '1 hour' WHERE id=?",p);
  cierreDirecto.cerrar(p);em.flush();
  assertThat(db.queryForObject("SELECT estado FROM programacion_extendido WHERE id=?",String.class,p)).isEqualTo("CERRADA");
  assertThat(db.queryForObject("SELECT horas FROM hora_extra_ejecutada WHERE programacion_id=?",java.math.BigDecimal.class,p)).isEqualByComparingTo("8");
  assertThat(db.queryForObject("SELECT count(*) FROM hora_extra_ejecutada WHERE programacion_id=?",Long.class,p)).isEqualTo(1);
 }

 @Test void cierreMasivoDeCienTurnosConAjustesActualizaTodoSinDuplicar(){
  LocalDate dia=LocalDate.of(1998,3,17);
  var personas=db.queryForList("SELECT id FROM colaborador WHERE activo ORDER BY id LIMIT 50",Long.class);
  var ids=new ArrayList<Long>();
  var esperadas=new HashMap<Long,java.math.BigDecimal>();
  var bases=new HashMap<Long,java.math.BigDecimal>();
  for(long persona:personas) bases.put(persona,(java.math.BigDecimal)panel.indicadores(persona,dia).get("horas"));
  for(int i=0;i<100;i++){
   long persona=personas.get(i%personas.size());
   long id=db.queryForObject("INSERT INTO programacion_extendido(colaborador_id,area_id,tipo,inicio_programado,fin_programado,horas_programadas,motivo,estado,solicitante_id) SELECT id,area_id,'EXTENDIDO',timestamp '1998-03-17 07:00',timestamp '1998-03-17 14:00',7,'Verificacion cierre masivo','APROBADA',(SELECT id FROM usuario WHERE username='talentohumano') FROM colaborador WHERE id=? RETURNING id",Long.class,persona);
   ids.add(id);
   var cantidad=new java.math.BigDecimal(i%3==0?"5.5":"7");
   if(i%3==0)horasReales.confirmarEjecucion(id,cantidad,com.mardique.programacion.domain.TipoHoraExtra.EXTRA_DIURNA,"Ajuste de horas antes del cierre masivo");
   esperadas.merge(persona,cantidad,java.math.BigDecimal::add);
  }
  assertThat(cierreDirecto.cerrarTodos(null,dia)).isEqualTo(100);em.flush();em.clear();
  for(long id:ids){
   assertThat(db.queryForObject("SELECT estado FROM programacion_extendido WHERE id=?",String.class,id)).isEqualTo("CERRADA");
   assertThat(db.queryForObject("SELECT count(*) FROM hora_extra_ejecutada WHERE programacion_id=?",Long.class,id)).isEqualTo(1);
  }
  var nivelacion=horasRepo.sumarHorasPorColaborador(dia,dia);
  for(var e:esperadas.entrySet()){
   assertThat((java.math.BigDecimal)panel.indicadores(e.getKey(),dia).get("horas")).isEqualByComparingTo(bases.get(e.getKey()).add(e.getValue()));
   var total=nivelacion.stream().filter(f->((Number)f[0]).longValue()==e.getKey()).findFirst().orElseThrow();
   assertThat((java.math.BigDecimal)total[1]).isEqualByComparingTo(e.getValue());
   var historial=panel.historial(e.getKey(),dia).stream().filter(f->ids.contains(((Number)f.get("id")).longValue())).toList();
   assertThat(historial).allMatch(f->"CERRADA".equals(f.get("estado")));
   assertThat(historial.stream().map(f->(java.math.BigDecimal)f.get("horas")).reduce(java.math.BigDecimal.ZERO,java.math.BigDecimal::add)).isEqualByComparingTo(e.getValue());
  }
  assertThat(cierreDirecto.cerrarTodos(null,dia)).isZero();
  assertThat(horasRepo.sumarHorasPorColaborador(dia,dia)).usingRecursiveComparison().isEqualTo(nivelacion);
 }

 @Test void notificarConservaAjusteYMensajeNuevo(){
  long id=programa();
  db.update("UPDATE colaborador SET celular='3001234567' WHERE id=?",persona(id));
  var inicio=LocalDateTime.of(2079,4,7,9,0);var fin=inicio.plusHours(5);
  gestion.cambiar(id,"editar",inicio,fin,"Cambio de horario operativo");
  em.flush();em.clear();
  gestion.notificar(id);em.flush();em.clear();
  var p=programacion.obtener(id);
  var filaDia=seguimiento.dia(inicio.toLocalDate()).stream().filter(f->((Number)f.get("id")).longValue()==id).findFirst().orElseThrow();
  assertThat(filaDia.get("entrada")).isEqualTo(inicio);
  assertThat(filaDia.get("salida")).isEqualTo(fin);
  assertThat(p.getInicioEfectivo()).isEqualTo(inicio);
  assertThat(p.getFinEfectivo()).isEqualTo(fin);
  assertThat(p.getHorasEfectivas()).isEqualByComparingTo("5");
  assertThat(p.getEstado()).isEqualTo(com.mardique.programacion.domain.EstadoProgramacion.NOTIFICADA);
  assertThat(db.queryForObject("SELECT mensaje FROM notificacion_sms WHERE programacion_id=? ORDER BY id DESC LIMIT 1",String.class,id)).contains("09:00","02:00");
 }

 @Test void cierreDirectoDeExtendidoElDomingoAplicaRecargoDiurno() {
  long id = programa();
  db.update("UPDATE programacion_extendido SET tipo='EXTENDIDO', inicio_programado=timestamp '1998-11-29 12:00', fin_programado=timestamp '1998-11-29 20:00' WHERE id=?", id);
  cierreDirecto.cerrar(id);
  em.flush();
  assertThat(db.queryForObject("SELECT tipo_hora FROM hora_extra_ejecutada WHERE programacion_id=?", String.class, id))
    .isEqualTo("EXTRA_DOMINICAL_DIURNA");
 }

 @Test void cierreMasivoDeFestivoAjustadoUsaHorarioYMesEfectivos() {
  long id = programa();
  long colaborador = persona(id);
  LocalDate noviembre = LocalDate.of(1998,11,30);
  LocalDate diciembre = noviembre.plusDays(1);
  // La propuesta comienza a las 11 p. m. del 30 en Colombia, ya 1 de diciembre en UTC.
  db.update("UPDATE programacion_extendido SET tipo='FESTIVO', inicio_programado=timestamp '1998-12-01 04:00', fin_programado=timestamp '1998-12-01 06:00' WHERE id=?", id);
  assertThat(panel.historial(colaborador,noviembre)).anyMatch(f -> f.get("id").equals(id));
  db.update("UPDATE programacion_extendido SET estado='AJUSTADA', inicio_ajustado=timestamp '1998-12-02 00:00', fin_ajustado=timestamp '1998-12-02 02:00', horas_ajustadas=2 WHERE id=?", id);
  assertThat(cierreDirecto.cerrarTodos(null,diciembre)).isEqualTo(1);
  em.flush();
  assertThat(db.queryForObject("SELECT tipo_hora FROM hora_extra_ejecutada WHERE programacion_id=?", String.class,id))
    .isEqualTo("EXTRA_DOMINICAL_NOCTURNA");
  assertThat(panel.historial(colaborador,noviembre)).noneMatch(f -> f.get("id").equals(id));
  assertThat(panel.historial(colaborador,diciembre)).anyMatch(f -> f.get("id").equals(id));
  assertThat((java.math.BigDecimal)panel.indicadores(colaborador,noviembre).get("horas")).isEqualByComparingTo("0");
  assertThat((java.math.BigDecimal)panel.indicadores(colaborador,diciembre).get("horas")).isEqualByComparingTo("2");
 }
 long programa(){return db.queryForObject("INSERT INTO programacion_extendido(colaborador_id,area_id,tipo,inicio_programado,fin_programado,horas_programadas,motivo,estado,solicitante_id) SELECT id,area_id,'INGRESO',timestamp '2079-04-07 07:00',timestamp '2079-04-07 15:00',8,'Prueba transaccional','APROBADA',(SELECT id FROM usuario WHERE username='talentohumano') FROM colaborador WHERE activo AND fecha_retiro IS NULL AND vigente_hasta IS NULL ORDER BY colaborador.id LIMIT 1 RETURNING id",Long.class);}
 long lista(long p){long l=db.queryForObject("INSERT INTO lista_alimentacion(fecha,tipo,creado_por) SELECT date '2079-04-07','MERIENDA',id FROM usuario WHERE username='talentohumano' RETURNING id",Long.class);db.update("INSERT INTO lista_alimentacion_persona(lista_id,colaborador_id,area_id,programacion_id) SELECT ?,colaborador_id,area_id,id FROM programacion_extendido WHERE id=?",l,p);return l;}
 long viaje(long p){long v=db.queryForObject("INSERT INTO viaje_transporte(salida,vehiculo_id,creado_por,estado,tipo) SELECT timestamp '2079-04-07 15:00',id,(SELECT id FROM usuario WHERE username='talentohumano'),'PROGRAMADO','SALIDA' FROM vehiculo LIMIT 1 RETURNING id",Long.class);db.update("INSERT INTO viaje_pasajero(viaje_id,colaborador_id,programacion_id) SELECT ?,colaborador_id,id FROM programacion_extendido WHERE id=?",v,p);return v;}
 long persona(long p){return db.queryForObject("SELECT colaborador_id FROM programacion_extendido WHERE id=?",Long.class,p);}
 @Test void recepcionDirectaResumenYNoDuplicados() throws Exception {
  long p=programa(),l=lista(p),v=viaje(p),persona=persona(p);
  seguimiento.entregaAlimentacion(l,persona,"CON_NOVEDAD","Falta una unidad en la entrega");
  seguimiento.entregaTransporte(v,persona,"ENTREGADO","Personal recibido sin novedades");
  assertThat(seguimiento.resumenRecepcion(LocalDate.of(2079,4,7))).hasSize(2);
  assertThat(seguimiento.viajes(LocalDate.of(2079,4,7))).anyMatch(r->((Number)r.get("id")).longValue()==v);
  assertThatThrownBy(()->seguimiento.entregaAlimentacion(l,persona,"RECIBIDA","Intento de confirmar dos veces")).isInstanceOf(IllegalArgumentException.class);
  mvc.perform(get("/entregas").param("dia","2079-04-07").param("lista",Long.toString(l)).param("viaje",Long.toString(v))).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Recibido con novedad")));

 }
 @Test void historialConsultaElDiaSeleccionado() throws Exception {
  long p=programa(),l=lista(p);
  seguimiento.entregaAlimentacion(l,persona(p),"CON_NOVEDAD","Falta una unidad en la entrega");
  mvc.perform(get("/entregas/historial").param("dia","2079-04-07"))
   .andExpect(status().isOk()).andExpect(view().name("entregas-historial"))
   .andExpect(content().string(org.hamcrest.Matchers.containsString("Falta una unidad en la entrega")));
  mvc.perform(get("/entregas/historial").param("dia","2079-04-06"))
   .andExpect(status().isOk()).andExpect(model().attribute("resumen",org.hamcrest.Matchers.empty()));
  mvc.perform(get("/entregas/historial"))
   .andExpect(status().isOk()).andExpect(model().attribute("dia",LocalDate.now(ZoneId.of("America/Bogota")).minusDays(1)));
 }
 @Test @WithUserDetails("basculas") void coordinadorNoPuedeEntrarAlHistorialDeRecepcion() throws Exception {
  mvc.perform(get("/entregas/historial")).andExpect(status().isForbidden());
 }
 @Test void retirarLimpiaComidaTransporteYColaConservandoResumen() throws Exception {
  long p=programa(),l=lista(p),v=viaje(p);seguimiento.entregaAlimentacion(l,persona(p),"RECIBIDA","Entrega completa al responsable");
  db.update("INSERT INTO notificacion_sms(colaborador_id,programacion_id,tipo,celular_destino,mensaje,estado) SELECT colaborador_id,id,'ASIGNACION','3001234567','No enviar','PENDIENTE' FROM programacion_extendido WHERE id=?",p);
  gestion.cambiar(p,"retirar",null,null,"No realizará el extendido por ausencia");em.flush();
  assertThat(db.queryForObject("SELECT estado FROM programacion_extendido WHERE id=?",String.class,p)).isEqualTo("CANCELADA");
  assertThat(db.queryForObject("SELECT count(*) FROM lista_alimentacion_persona WHERE programacion_id=?",Integer.class,p)).isZero();
  assertThat(db.queryForObject("SELECT count(*) FROM viaje_pasajero WHERE programacion_id=?",Integer.class,p)).isZero();
  assertThat(db.queryForList("SELECT estado FROM notificacion_sms WHERE programacion_id=? AND tipo='ASIGNACION'",String.class,p)).containsExactly("CANCELADO");
  assertThat(db.queryForList("SELECT estado FROM notificacion_sms WHERE programacion_id=? AND tipo='CANCELACION'",String.class,p)).containsExactly("PENDIENTE");
  assertThat(seguimiento.resumenRecepcion(LocalDate.of(2079,4,7))).hasSize(1);
 }
 @Test void editarHorarioIndividualYLiberarServicios() throws Exception {
  long p=programa();lista(p);viaje(p);gestion.cambiar(p,"editar",LocalDateTime.of(2079,4,7,8,0),LocalDateTime.of(2079,4,7,16,0),"Cambio solicitado del horario individual");em.flush();
  assertThat(db.queryForObject("SELECT estado FROM programacion_extendido WHERE id=?",String.class,p)).isEqualTo("AJUSTADA");
  mvc.perform(get("/programaciones/"+p+"/gestionar")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Añadir persona a este bloque")));
  mvc.perform(get("/programaciones/dia").param("dia","2079-04-07")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Editar / gestionar bloque")));
 }
 @Test void recordatoriosNoVuelvenAThAunqueTieneRolCoordinador() {
  long antes=avisos.pendientes();int areas=avisos.recordar();assertThat(areas).isPositive();assertThat(avisos.pendientes()).isEqualTo(antes);assertThat(avisos.listar(null,500)).noneMatch(r->"Enviar extendidos".equals(r.get("nombre")));assertThat(avisos.coordinador()).isFalse();assertThat(avisos.recordar()).isEqualTo(areas);
 }
 @Test @WithUserDetails("sistemas")
 void sistemasPuedeRepetirElRecordatorioDeInmediato() {
  int areas = avisos.recordar();
  assertThat(areas).isPositive();
  assertThat(avisos.recordar()).isEqualTo(areas);
 }
 @Test @WithUserDetails("sistemas") void editarAreaConservaIdentificador() throws Exception {
  long area=db.queryForObject("SELECT id FROM area ORDER BY id LIMIT 1",Long.class);
  seguimiento.editarArea(area,"Nombre revisado de prueba","Corrección solicitada del nombre");
  assertThat(db.queryForObject("SELECT nombre FROM area WHERE id=?",String.class,area)).isEqualTo("Nombre revisado de prueba");
  mvc.perform(get("/catalogos/organizacion")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("/catalogos/area/editar")));
 }

 @Test void incorporaOtraPersonaSinCambiarElBloqueYConServiciosPendientes() {
  long p=programa();long otra=db.queryForObject("SELECT c.id FROM colaborador c JOIN programacion_extendido p ON p.area_id=c.area_id WHERE p.id=? AND c.id<>p.colaborador_id AND c.activo AND c.fecha_retiro IS NULL AND c.vigente_hasta IS NULL ORDER BY c.id LIMIT 1",Long.class,p);
  long nuevo=gestion.agregar(p,otra,"Incorporación de personal al bloque","Excepción documentada por cobertura operativa");em.flush();
  assertThat(db.queryForObject("SELECT bloque_id FROM programacion_extendido WHERE id=?",String.class,nuevo)).isEqualTo(db.queryForObject("SELECT bloque_id FROM programacion_extendido WHERE id=?",String.class,p));
  assertThat(db.queryForObject("SELECT estado FROM programacion_extendido WHERE id=?",String.class,nuevo)).isEqualTo("APROBADA");
 }
 @Test void personalDeHoyIgnoraEnviosHistoricosDeOtroCanal() throws Exception {
  long id=programa();
  db.update("INSERT INTO notificacion_sms(colaborador_id,programacion_id,tipo,celular_destino,mensaje,estado,envio_android) SELECT colaborador_id,id,'ASIGNACION','3001234567','Histórico','ENVIADO',true FROM programacion_extendido WHERE id=?",id);
  assertThat(seguimiento.dia(LocalDate.of(2079,4,7))).filteredOn(f -> ((Number)f.get("id")).longValue()==id)
          .singleElement().satisfies(f -> assertThat(f.get("notificacion")).isNull());
  mvc.perform(get("/programaciones/estado-avisos").param("ids",String.valueOf(id)))
          .andExpect(status().isOk()).andExpect(content().json("{}"));
 }
 @Test void smsFallidoOfreceReenvioYConfirmadoQuedaDeshabilitado() throws Exception {
  long p=programa();db.update("UPDATE programacion_extendido SET estado='NOTIFICADA' WHERE id=?",p);
  db.update("INSERT INTO notificacion_sms(colaborador_id,programacion_id,tipo,celular_destino,mensaje,estado,envio_whatsapp) SELECT colaborador_id,id,'ASIGNACION','3001234567','Mensaje pendiente','FALLIDO',true FROM programacion_extendido WHERE id=?",p);
  mvc.perform(get("/programaciones/dia").param("dia","2079-04-07")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Reenviar")));
  mvc.perform(post("/programaciones/"+p+"/avisar").with(csrf())).andExpect(flash().attributeExists("mensaje"));
  em.flush();
  assertThat(db.queryForObject("SELECT estado FROM notificacion_sms WHERE programacion_id=?",String.class,p)).isEqualTo("PENDIENTE");
  db.update("UPDATE notificacion_sms SET estado='ENVIADO',enviado_at=now(),id_mensaje_proveedor='acuse-prueba' WHERE programacion_id=?",p);
  mvc.perform(get("/programaciones/dia").param("dia","2079-04-07")).andExpect(content().string(org.hamcrest.Matchers.containsString("Enviado ✓")));
 }
 @Test @WithUserDetails("basculas") void coordinadorNoPuedeModificarAprobadosDirectamente() throws Exception {
  mvc.perform(post("/programaciones/1/gestionar").with(csrf()).param("accion","retirar").param("motivo","Intento de modificar el bloque")).andExpect(status().isForbidden());
 }
}
