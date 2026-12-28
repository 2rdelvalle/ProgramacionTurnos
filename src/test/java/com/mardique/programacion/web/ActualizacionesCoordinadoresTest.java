package com.mardique.programacion.web;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import com.mardique.programacion.service.ActualizacionesAreaService;
import com.mardique.programacion.security.ActualUsuario;
@SpringBootTest(properties={"app.datosDemostracion=false","app.inicializador.habilitado=false"})
@AutoConfigureMockMvc @Transactional
class ActualizacionesCoordinadoresTest {
 @Autowired MockMvc mvc; @Autowired JdbcTemplate db; @Autowired ActualizacionesAreaService servicio; @Autowired ActualUsuario usuario;
 @Test @WithUserDetails("basculas") void alcanceLecturaYPermisos() throws Exception {
  Long area=usuario.principal().areaIds().iterator().next();
  long antes=servicio.pendientes();
  db.update("INSERT INTO actualizacion_area(area_id,titulo,mensaje) VALUES(?,'Enviar extendidos','Recordatorio de prueba')",area);
  db.update("INSERT INTO actualizacion_area(area_id,titulo,mensaje) SELECT id,'Ajena','No visible' FROM area WHERE id<>? LIMIT 1",area);
  assertThat(servicio.pendientes()).isEqualTo(antes+1);
  assertThat(servicio.listar(null,500)).noneMatch(f->"Ajena".equals(f.get("nombre")));
  mvc.perform(get("/notificaciones/resumen")).andExpect(status().isOk()).andExpect(jsonPath("$.coordinador").value(true));
  mvc.perform(get("/notificaciones/area")).andExpect(status().isOk());
  mvc.perform(post("/notificaciones/recordar").with(csrf())).andExpect(status().isForbidden());
  mvc.perform(post("/notificaciones/leidas").with(csrf())).andExpect(status().is3xxRedirection());
  mvc.perform(get("/notificaciones/resumen")).andExpect(jsonPath("$.total").value(0));
 }
 @Test @WithUserDetails("talentohumano") void recordarSoloDesdeBotonYHorasSoloEjecutadas() throws Exception {
  long antes=db.queryForObject("SELECT count(*) FROM actualizacion_area",Long.class);
  mvc.perform(get("/notificaciones/area")).andExpect(status().isOk());
  assertThat(db.queryForObject("SELECT count(*) FROM actualizacion_area",Long.class)).isEqualTo(antes);
  mvc.perform(post("/notificaciones/recordar").with(csrf())).andExpect(flash().attributeExists("mensaje"));
  assertThat(db.queryForObject("SELECT count(*) FROM actualizacion_area",Long.class)).isGreaterThan(antes);
  mvc.perform(get("/horas-extra/registrar")).andExpect(status().isNotFound());
  var r=mvc.perform(get("/horas-extra/ejecucion").param("estado","NOTIFICADA")).andExpect(status().isOk())
    .andExpect(model().attribute("estadoSeleccionado",com.mardique.programacion.domain.EstadoProgramacion.EJECUTADA)).andReturn();
  String html=r.getResponse().getContentAsString().replaceAll("(?s)<!--.*?-->","");
  assertThat(html).doesNotContain("Turnos notificados","value=\"NOTIFICADA\"");
 }
 @Test @WithUserDetails("sistemas") void eventosDeAprobacionCierreComidaYTransporteSonTransaccionales(){
  var p=db.queryForMap("SELECT id,colaborador_id,area_id FROM programacion_extendido ORDER BY id LIMIT 1");
  long antes=db.queryForObject("SELECT count(*) FROM actualizacion_area",Long.class);
  db.update("UPDATE programacion_extendido SET estado='ENVIADA' WHERE id=?",p.get("id"));
  db.update("UPDATE programacion_extendido SET estado='APROBADA' WHERE id=?",p.get("id"));
  db.update("UPDATE programacion_extendido SET estado='APROBADA' WHERE id=?",p.get("id"));
  db.update("UPDATE programacion_extendido SET estado='CERRADA' WHERE id=?",p.get("id"));
  Long lista=db.queryForObject("INSERT INTO lista_alimentacion(fecha,tipo,creado_por) VALUES(current_date,'CENA',?) RETURNING id",Long.class,usuario.principal().usuarioId());
  db.update("INSERT INTO lista_alimentacion_persona(lista_id,colaborador_id,area_id,programacion_id) VALUES(?,?,?,?)",lista,p.get("colaborador_id"),p.get("area_id"),p.get("id"));
  Long viaje=db.queryForObject("INSERT INTO viaje_transporte(salida,vehiculo_id,destino_id,creado_por,estado,tipo) SELECT timestamp '2077-08-09 19:00',vehiculo_id,destino_id,creado_por,'PROGRAMADO','SALIDA' FROM viaje_transporte LIMIT 1 RETURNING id",Long.class);
  db.update("INSERT INTO viaje_pasajero(viaje_id,colaborador_id,programacion_id) VALUES(?,?,?)",viaje,p.get("colaborador_id"),p.get("id"));
  assertThat(db.queryForObject("SELECT count(*) FROM actualizacion_area",Long.class)).isEqualTo(antes+5);
 }

 @Test @WithUserDetails("basculas") void leidasSeArchivanALosCincoMinutosConFiltros() throws Exception {
  Long area=usuario.principal().areaIds().iterator().next();
  Long id=db.queryForObject("INSERT INTO actualizacion_area(area_id,titulo,mensaje) VALUES(?,'Archivo regresion','Mensaje verificable') RETURNING id",Long.class,area);
  servicio.marcarLeidas();
  assertThat(servicio.listar(null,500)).anyMatch(f->id.equals(f.get("id")));
  assertThat(servicio.historial(null,null,"Archivo regresion",0)).isEmpty();
  db.update("UPDATE actualizacion_leida SET leida_at=LOCALTIMESTAMP - INTERVAL '6 minutes' WHERE actualizacion_id=?",id);
  assertThat(servicio.listar(null,500)).noneMatch(f->id.equals(f.get("id")));
  assertThat(servicio.historial(null,null,"Archivo regresion",0)).hasSize(1);
  assertThat(servicio.historial(null,null,"Texto inexistente",0)).isEmpty();
  mvc.perform(get("/notificaciones/historial").param("q","Archivo regresion")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Mensaje verificable")));
 }

 @Test @WithUserDetails("basculas") void cursorSoloEntregaAvisosNuevosDelArea() throws Exception {
  long cursor=((Number)servicio.avisos(null).get("cursor")).longValue();
  Long area=usuario.principal().areaIds().iterator().next();
  db.update("INSERT INTO actualizacion_area(area_id,titulo,mensaje) VALUES(?,'Aviso propio','Nuevo aviso')",area);
  db.update("INSERT INTO actualizacion_area(area_id,titulo,mensaje) SELECT id,'Ajeno','No debe sonar' FROM area WHERE id<>? LIMIT 1",area);
  long siguiente=((Number)servicio.avisos(cursor).get("cursor")).longValue();
  assertThat((java.util.List<?>)servicio.avisos(siguiente).get("eventos")).isEmpty();
  mvc.perform(get("/notificaciones/resumen").param("despues",Long.toString(cursor)))
   .andExpect(status().isOk()).andExpect(jsonPath("$.eventos.length()").value(1))
   .andExpect(jsonPath("$.eventos[0].nombre").value("Aviso propio"));
  mvc.perform(post("/programaciones/dia/notificar-todos").param("dia","2077-01-01").with(csrf())).andExpect(status().isForbidden());
 }
 @Test @WithUserDetails("talentohumano") void talentoHumanoRecibeAvisosYDisponeDeHistorial() throws Exception {
  long cursor=((Number)servicio.avisos(null).get("cursor")).longValue();
  db.update("INSERT INTO actualizacion_area(area_id,titulo,mensaje) SELECT id,'Propuesta enviada','Prueba nueva propuesta' FROM area LIMIT 1");
  mvc.perform(get("/notificaciones/resumen").param("despues",Long.toString(cursor)))
    .andExpect(status().isOk()).andExpect(jsonPath("$.eventos.length()").value(1));
  mvc.perform(get("/notificaciones/area")).andExpect(content().string(org.hamcrest.Matchers.containsString("Marcar actualizaciones como leídas")));
  mvc.perform(post("/notificaciones/leidas").with(csrf())).andExpect(status().is3xxRedirection());
  mvc.perform(get("/notificaciones/resumen")).andExpect(jsonPath("$.total").value(0));
  assertThat(db.queryForList("SELECT codigo FROM turno WHERE activo ORDER BY codigo",String.class))
    .contains("ADMIN_07_16", "ROT_A_07_19", "ROT_B_16_23", "ROT_B_19_07", "TDIA", "TNOCHE", "TNOCHE_23");
 }
}
