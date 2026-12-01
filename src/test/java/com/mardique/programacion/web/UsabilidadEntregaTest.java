package com.mardique.programacion.web;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import java.time.*;import java.math.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import com.mardique.programacion.service.*;
import com.mardique.programacion.security.ActualUsuario;
import com.mardique.programacion.domain.*;
@SpringBootTest(properties={"app.datosDemostracion=false","app.inicializador.habilitado=false"}) @AutoConfigureMockMvc @Transactional
class UsabilidadEntregaTest {
 @Autowired jakarta.persistence.EntityManager em;
 @Autowired MockMvc mvc;@Autowired JdbcTemplate db;@Autowired ActualUsuario usuario;@Autowired PanelEquipoService panel;@Autowired ProgramacionService programacion;@Autowired HoraExtraService horas;@Autowired RutaRapidaService rutas;
 @Test @WithUserDetails("basculas") void panelSoloMuestraSuEquipo() throws Exception {
  var areas=usuario.principal().areaIds();for(var c:panel.equipo(LocalDate.now()))assertThat(areas).contains(db.queryForObject("SELECT area_id FROM colaborador WHERE id=?",Long.class,c.get("id")));
  Long ajeno=db.queryForObject("SELECT id FROM colaborador WHERE area_id<>? LIMIT 1",Long.class,areas.iterator().next());
  assertThat(panel.historial(ajeno,LocalDate.now())).isEmpty();
  mvc.perform(get("/")).andExpect(status().isOk()).andExpect(view().name("inicio"));
  mvc.perform(get("/mi-equipo")).andExpect(status().isOk());mvc.perform(get("/pendientes")).andExpect(status().isNotFound());
  mvc.perform(get("/transporte/vehiculos/disponibles").param("dia","2079-01-03").param("hora","19:00")).andExpect(status().isForbidden());
 }
 @Test @WithUserDetails("talentohumano") void cerrarAntesDelFinSeRechazaEnServidor() throws Exception {
  Long id=db.queryForObject("SELECT id FROM programacion_extendido ORDER BY id LIMIT 1",Long.class);
  LocalDateTime fin=LocalDateTime.now(ZoneId.of("America/Bogota")).plusHours(3);
  db.update("UPDATE programacion_extendido SET estado='EJECUTADA',inicio_programado=?,fin_programado=?,inicio_ajustado=null,fin_ajustado=null WHERE id=?",fin.minusHours(8),fin,id);
  em.clear();
  var entidad=em.find(ProgramacionExtendido.class,id);entidad.setInicioProgramado(fin.minusHours(8));entidad.setFinProgramado(fin);entidad.setInicioAjustado(null);entidad.setFinAjustado(null);em.flush();
  assertThatThrownBy(()->programacion.cerrar(id)).isInstanceOf(IllegalStateException.class).hasMessageContaining("aún no termina");
  assertThat(db.queryForObject("SELECT estado FROM programacion_extendido WHERE id=?",String.class,id)).isEqualTo("EJECUTADA");
  mvc.perform(get("/horas-extra/ejecucion").param("q",db.queryForObject("SELECT c.documento FROM colaborador c JOIN programacion_extendido p ON p.colaborador_id=c.id WHERE p.id=?",String.class,id))).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("action=\"/programaciones/"+id+"/cerrar\""))));
 }
 @Test @WithUserDetails("talentohumano") void ajustarHorasNoDuplicaRegistros(){
  var h=db.queryForMap("SELECT id,programacion_id,tipo_hora FROM hora_extra_ejecutada WHERE programacion_id IS NOT NULL LIMIT 1");
  Long id=((Number)h.get("programacion_id")).longValue();
  db.update("UPDATE programacion_extendido SET estado='EJECUTADA',inicio_programado=localtimestamp-interval '5 hours',fin_programado=localtimestamp-interval '1 hour',inicio_ajustado=null,fin_ajustado=null WHERE id=?",id);
  db.update("UPDATE hora_extra_ejecutada SET corte_nomina_id=null WHERE id=?",h.get("id"));
  var tipo=TipoHoraExtra.valueOf(h.get("tipo_hora").toString());
  horas.confirmarEjecucion(id,new BigDecimal("5"),tipo,"Ajuste autorizado por revisión de salida");
  horas.confirmarEjecucion(id,new BigDecimal("3"),tipo,"Corrección según registro de salida");
  assertThat(horas.porProgramacion(java.util.List.of(id)).get(id).getHoras()).isEqualByComparingTo("3");
  assertThatThrownBy(()->horas.confirmarEjecucion(id,new BigDecimal("25"),tipo,"Fuera del límite")).isInstanceOf(IllegalArgumentException.class);
 }
 @Test @WithUserDetails("talentohumano") void rutaRapidaReservaUnaPlacaYNoLaOfreceOtraVez() throws Exception {
  LocalDate dia=LocalDate.of(2079,1,3);LocalTime hora=LocalTime.of(19,0);var lista=rutas.disponibles(dia.atTime(hora));assertThat(lista).isNotEmpty();
  Long vehiculo=((Number)lista.getFirst().get("id")).longValue();Long destino=db.queryForObject("SELECT id FROM destino WHERE activo=true LIMIT 1",Long.class);
  rutas.activar(dia,hora,vehiculo,destino,TipoViaje.SALIDA);
  assertThat(rutas.disponibles(dia.atTime(hora))).noneMatch(v->((Number)v.get("id")).longValue()==vehiculo);
  assertThatThrownBy(()->rutas.activar(dia,hora,vehiculo,destino,TipoViaje.SALIDA)).isInstanceOf(IllegalStateException.class);
  mvc.perform(get("/transporte")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("ruta-dialogo")));
 }
 @Test @WithUserDetails("talentohumano") void formulariosNuevosConservanLosScriptsYNoTienenAtajoDeExtension() throws Exception {
  mvc.perform(get("/programaciones")).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Preparar extensión"))));
  String html=mvc.perform(get("/programaciones/nueva")).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
  assertThat(html).contains("data-excepcion").doesNotContain("Es una emergencia operativa");
  mvc.perform(get("/favicon.ico")).andExpect(redirectedUrl("/images/Icon180.png?v=20261123d"));
  mvc.perform(get("/images/Icon180.png")).andExpect(status().isOk());
 }
}
