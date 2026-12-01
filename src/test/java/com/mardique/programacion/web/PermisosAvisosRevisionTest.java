package com.mardique.programacion.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import java.util.regex.Pattern;
import java.util.LinkedHashSet;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties={"app.datosDemostracion=false","app.inicializador.habilitado=false"})
@AutoConfigureMockMvc @Transactional
class PermisosAvisosRevisionTest {
 @Autowired MockMvc mvc;
 @Autowired JdbcTemplate db;

 @Test @WithUserDetails("basculas") void accesosDeCoordinadorDeArea() throws Exception { comprobarEnlaces(); }
 @Test @WithUserDetails("operaciones") void accesosDeCoordinadorDeOperaciones() throws Exception { comprobarEnlaces(); }

 @Test @WithUserDetails("sistemas") void sistemasNoCierraTurnosConUnRolSecundario() throws Exception {
  comprobarCierreRestringido();
 }

 @Test @WithUserDetails("basculas") void coordinacionNoCierraNiSuPropioTurno() throws Exception {
  comprobarCierreRestringido();
 }

 private void comprobarCierreRestringido() throws Exception {
  mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/horas-extra/cerrar-todos")
    .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
    .andExpect(status().isForbidden());
  mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/programaciones/0/cerrar")
    .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf()))
    .andExpect(status().isForbidden());
 }
 private void comprobarEnlaces() throws Exception {
  var destinos=new LinkedHashSet<String>();
  for(String pagina:new String[]{"/","/colaboradores","/programaciones","/programaciones/nueva","/programaciones/masivo","/programaciones/dia","/horas-extra/ejecucion","/notificaciones/area","/notificaciones/historial"}) {
   String html=mvc.perform(get(pagina)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
   assertThat(html).doesNotContain("href=\"/turnos\"","href=\"/catalogos/organizacion\"","href=\"/sistemas/usuarios\"","href=\"/programaciones/revision\"");
   var enlaces=Pattern.compile("<a\\b[^>]*?href=\"([^\"]+)\"",Pattern.CASE_INSENSITIVE).matcher(html);
   while(enlaces.find()) {String url=enlaces.group(1).replace("&amp;","&");if(url.startsWith("/")&&!url.startsWith("//")) destinos.add(url);}
  }
  for(String destino:destinos) {
   int codigo=mvc.perform(get(java.net.URI.create(destino))).andReturn().getResponse().getStatus();
   assertThat(codigo).as("Enlace visible al coordinador: %s",destino).isBetween(200,399);
  }
 }

 @Test void ajusteYSegundoAjusteGeneranAvisosEspecificosSinDuplicar() {
  Long id=db.queryForObject("SELECT id FROM programacion_extendido ORDER BY id LIMIT 1",Long.class);
  db.update("UPDATE programacion_extendido SET estado='ENVIADA' WHERE id=?",id);
  long cursor=db.queryForObject("SELECT coalesce(max(id),0) FROM actualizacion_area",Long.class);
  db.update("UPDATE programacion_extendido SET estado='APROBADA' WHERE id=?",id);
  db.update("UPDATE programacion_extendido SET estado='AJUSTADA',inicio_ajustado=inicio_programado,fin_ajustado=fin_programado WHERE id=?",id);
  db.update("UPDATE programacion_extendido SET fin_ajustado=fin_ajustado+interval '15 minutes' WHERE id=?",id);
  db.update("UPDATE programacion_extendido SET estado='AJUSTADA' WHERE id=?",id);
  var avisos=db.queryForList("SELECT titulo,mensaje FROM actualizacion_area WHERE id>? ORDER BY id",cursor);
  assertThat(avisos).hasSize(3);
  assertThat(avisos).extracting(a->a.get("titulo")).containsExactly("Programación aprobada","Programación corregida","Programación corregida");
  assertThat(avisos.get(1).get("mensaje").toString()).contains("Nuevo horario:").doesNotContain("Programación aprobada");
  assertThat(avisos.get(2).get("mensaje")).isNotEqualTo(avisos.get(1).get("mensaje"));
 }
}
