package com.mardique.programacion.web;
import static org.assertj.core.api.Assertions.*;import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import java.time.*;import org.junit.jupiter.api.Test;import org.springframework.beans.factory.annotation.Autowired;import org.springframework.boot.test.context.SpringBootTest;import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.security.test.context.support.WithUserDetails;import org.springframework.test.web.servlet.MockMvc;import org.springframework.transaction.annotation.Transactional;import com.mardique.programacion.service.*;import com.mardique.programacion.security.ActualUsuario;
@SpringBootTest(properties={"app.datosDemostracion=false","app.inicializador.habilitado=false"}) @AutoConfigureMockMvc @Transactional
class HistorialAlimentacionTest {
 @Autowired MockMvc mvc;@Autowired JdbcTemplate db;@Autowired ActualUsuario usuario;@Autowired PanelEquipoService panel;@Autowired HorariosAlimentacionService horarios;@Autowired AlimentacionService alimentacion;
 @Test @WithUserDetails("basculas") void historialMuestraCifrasYRechazaOtraArea()throws Exception{
  Long area=usuario.principal().areaIds().iterator().next();Long id=db.queryForObject("SELECT id FROM colaborador WHERE area_id=? ORDER BY id LIMIT 1",Long.class,area);
  mvc.perform(get("/colaboradores/{id}/historial",id)).andExpect(status().isOk()).andExpect(model().attributeExists("indicadores","meses","historial")).andExpect(content().string(org.hamcrest.Matchers.containsString("<progress")));
  Long ajeno=db.queryForObject("SELECT id FROM colaborador WHERE area_id<>? LIMIT 1",Long.class,area);
  mvc.perform(get("/colaboradores/{id}/historial",ajeno)).andExpect(status().isForbidden());
  mvc.perform(get("/colaboradores")).andExpect(content().string(org.hamcrest.Matchers.containsString("Ver historial")));
 }
 @Test @WithUserDetails("sistemas") void horariosGuardanMotivoYSeAplicanALaSeleccion()throws Exception{
  var auth=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
  mvc.perform(get("/sistemas/alimentacion")).andExpect(status().isOk());
  mvc.perform(post("/sistemas/alimentacion").with(csrf()).param("merienda","18:30").param("cena","20:15").param("motivo","Cambio autorizado de horarios para prueba" )).andExpect(flash().attributeExists("mensaje"));
  assertThat(horarios.hora("merienda")).isEqualTo(LocalTime.of(18,30));assertThat(horarios.hora("cena")).isEqualTo(LocalTime.of(20,15));
  assertThat(db.queryForObject("SELECT count(*) FROM incidencia_operativa WHERE evento='HORARIOS_ALIMENTACION' AND motivo LIKE '%Cambio autorizado%'",Long.class)).isGreaterThan(0);
  org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(auth);
  var candidatos=alimentacion.candidatos(LocalDate.of(2026,11,23));assertThat(candidatos.programaciones()).allMatch(p->p.getInicioEfectivo().toLocalTime().equals(LocalTime.of(20,15))||p.getFinEfectivo().toLocalTime().equals(LocalTime.of(18,30)));
 }
 @Test @WithUserDetails("talentohumano") void soloSistemasCambiaHorarioYRutaEstaEnTransporte()throws Exception{
  mvc.perform(get("/sistemas/alimentacion")).andExpect(status().isForbidden());
  mvc.perform(post("/sistemas/alimentacion").with(csrf()).param("merienda","19:00").param("cena","15:40").param("motivo","No autorizado")).andExpect(status().isForbidden());
  mvc.perform(get("/transporte")).andExpect(content().string(org.hamcrest.Matchers.containsString("Asignar vehículo disponible"))).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("<h2>Nueva salida</h2>"))));
  mvc.perform(get("/transporte/vehiculos")).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("ruta-dialogo"))));
 }

 @Autowired com.mardique.programacion.repository.ProgramacionExtendidoRepository programas;
 @Autowired jakarta.persistence.EntityManager em;
 @Test @WithUserDetails("sistemas") void eliminarListaLiberaPersonalAunqueCambieElHorario(){
  Long id=db.queryForObject("SELECT programacion_id FROM lista_alimentacion_persona WHERE programacion_id IS NOT NULL LIMIT 1",Long.class);
  var p=programas.findById(id).orElseThrow();
  LocalDate dia=LocalDate.of(2078,4,7);
  p.setInicioProgramado(dia.atTime(15,40));p.setFinProgramado(dia.atTime(22,0));p.setInicioAjustado(null);p.setFinAjustado(null);p.setEstado(com.mardique.programacion.domain.EstadoProgramacion.EJECUTADA);em.flush();
  db.update("UPDATE configuracion_alimentacion SET cena='15:40'");
  var lista=alimentacion.crearLista(dia,com.mardique.programacion.domain.TipoAlimentacion.CENA,java.util.List.of(id));
  assertThat(lista.guardadas()).isEqualTo(1);em.flush();
  db.update("UPDATE configuracion_alimentacion SET cena='20:00'");
  alimentacion.eliminarLista(lista.lista().getId());em.flush();
  var candidatas=alimentacion.candidatos(dia);
  assertThat(candidatas.programaciones()).extracting(com.mardique.programacion.domain.ProgramacionExtendido::getId).contains(id);
  assertThat(candidatas.enListaCena()).doesNotContain(p.getColaborador().getId());
  assertThat(alimentacion.crearLista(dia,com.mardique.programacion.domain.TipoAlimentacion.CENA,java.util.List.of(id)).guardadas()).isEqualTo(1);
 }

 @Autowired TransporteService transporte;
 @Test @WithUserDetails("sistemas") void eliminarViajePermiteReasignarTurnoEjecutado(){
  Long id=db.queryForObject("SELECT id FROM programacion_extendido LIMIT 1",Long.class);
  var p=programas.findById(id).orElseThrow();LocalDate dia=LocalDate.of(2078,4,8);
  p.setInicioProgramado(dia.atTime(15,0));p.setFinProgramado(dia.atTime(19,0));p.setInicioAjustado(null);p.setFinAjustado(null);p.setEstado(com.mardique.programacion.domain.EstadoProgramacion.EJECUTADA);em.flush();
  db.update("DELETE FROM viaje_pasajero WHERE programacion_id=?",id);
  var base=db.queryForMap("SELECT vehiculo_id,destino_id FROM viaje_transporte LIMIT 1");
  var viaje=transporte.crear(dia.atTime(19,0),((Number)base.get("vehiculo_id")).longValue(),null,com.mardique.programacion.domain.TipoViaje.SALIDA);
  transporte.agregarPasajero(viaje.getId(),id);em.flush();transporte.eliminarViaje(viaje.getId());em.flush();
  assertThat(db.queryForObject("SELECT count(*) FROM viaje_pasajero WHERE programacion_id=?",Integer.class,id)).isZero();
  assertThat(transporte.programacionesAprobadas(dia.atStartOfDay(),dia.plusDays(1).atStartOfDay())).extracting(com.mardique.programacion.domain.ProgramacionExtendido::getId).contains(id);
  var nuevo=transporte.crear(dia.atTime(19,0),((Number)base.get("vehiculo_id")).longValue(),null,com.mardique.programacion.domain.TipoViaje.SALIDA);
  assertThat(transporte.agregarPasajero(nuevo.getId(),id).getColaborador().getId()).isEqualTo(p.getColaborador().getId());
 }
}
