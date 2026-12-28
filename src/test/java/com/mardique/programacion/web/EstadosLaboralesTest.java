package com.mardique.programacion.web;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import java.time.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;
import com.mardique.programacion.service.*;
import com.mardique.programacion.domain.*;
import com.mardique.programacion.repository.*;
import com.mardique.programacion.security.ActualUsuario;
@SpringBootTest(properties={"app.datosDemostracion=false","app.inicializador.habilitado=false"})
@AutoConfigureMockMvc @Transactional
class EstadosLaboralesTest {
 @Autowired MockMvc mvc; @Autowired JdbcTemplate db; @Autowired EntityManager em;
 @Autowired SeguimientoOperativoService seguimiento; @Autowired ConsultaService consulta;
 @Autowired CandidatoProgramacionService candidatos; @Autowired ActualUsuario usuario;
 @Autowired ColaboradorRepository personas; @Autowired ColaboradorNoDisponibleRepository ausencias;
 @Autowired NovedadRepository novedades; @Autowired ColaboradorGestionService gestion;
 @Test @WithUserDetails("talentohumano")
 void parametrizaElCargoComunEnAreasNoOperativas() throws Exception {
  Long sistemas = db.queryForObject("select id from area where codigo='SIS'", Long.class);
  Long otra = db.queryForObject("select min(id) from area where activa and codigo<>'OPE' and id<>?", Long.class, sistemas);
  gestion.crearCargo("Analista de pruebas del área", sistemas);
  Long cargo = db.queryForObject("select id from cargo where nombre=? and activo", Long.class, "ANALISTA");
  assertThat(db.queryForObject("select count(*) from cargo_area where cargo_id=? and area_id=?", Integer.class, cargo, sistemas)).isOne();
  assertThat(db.queryForObject("select count(*) from cargo_area ca join area a on a.id=ca.area_id where ca.cargo_id=? and a.codigo='OPE'", Integer.class, cargo)).isZero();
  assertThat(db.queryForObject("select count(*) from cargo_area where cargo_id=? and area_id=?", Integer.class, cargo, otra)).isOne();
  mvc.perform(get("/colaboradores/nuevo")).andExpect(status().isOk())
      .andExpect(content().string(org.hamcrest.Matchers.containsString("data-cargos-por-area")));
 }
 @Test @WithUserDetails("talentohumano") void inactivarOcultaVigenciaYBloqueaEdicionHastaReactivar() throws Exception {
  Long id=db.queryForObject("SELECT id FROM colaborador WHERE activo AND fecha_retiro IS NULL ORDER BY id LIMIT 1",Long.class);
  LocalDate futura=LocalDate.now().plusYears(1);
  seguimiento.estadoColaborador(id,false,futura,"Inactivación temporal");
  assertThat(seguimiento.estadoPersonal(id).get("vigente_hasta")).isNull();
  db.update("UPDATE colaborador SET vigente_hasta=? WHERE id=?",futura,id);
  var auth=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
  var html=mvc.perform(get("/colaboradores/{id}/editar",id)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
  org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(auth);
  assertThat(html).doesNotContain("Vigencia hasta:").contains("Inactivo");
  assertThatThrownBy(()->gestion.actualizarTurno(id,null)).isInstanceOf(IllegalArgumentException.class);
  seguimiento.estadoColaborador(id,true,futura,"Reactivación autorizada");
  assertThat(seguimiento.estadoPersonal(id).get("vigente_hasta")).isEqualTo(java.sql.Date.valueOf(futura));
 }
 @Test @WithUserDetails("basculas") void coordinadorVeNovedadConFechasSinObservacionesPrivadas()throws Exception {
  Long area=usuario.principal().areaIds().iterator().next();
  var p=personas.findByAreaIdAndActivoTrue(area).getFirst();
  LocalDate hoy=LocalDate.now(ZoneId.of("America/Bogota"));
  var n=new ColaboradorNoDisponible();n.setColaborador(p);n.setTipo(TipoNoDisponibilidad.LICENCIA);
  n.setNovedad(novedades.findByActivaTrueOrderByNombreAsc().stream().filter(x->x.getNombre().equals("LICENCIA DE MATERNIDAD")).findFirst().orElseThrow());
  n.setDesde(hoy.atStartOfDay());n.setHasta(hoy.plusDays(4).atStartOfDay());n.setObservacion("Detalle privado que no debe exponerse");ausencias.saveAndFlush(n);
  var listado=consulta.estadosLaborales(consulta.colaboradores(area,p.getDocumento()));
  assertThat(listado.get(p.getId())).extracting(ConsultaService.EstadoLaboralDto::nombre).contains("LICENCIA DE MATERNIDAD");
  assertThat(listado.get(p.getId()).getFirst().hasta()).isEqualTo(n.getHasta());
  var candidato=candidatos.candidatos(area,null,hoy,hoy.atTime(16,0),hoy.atTime(19,0),false).stream().filter(c->c.id().equals(p.getId())).findFirst().orElseThrow();
  assertThat(candidato.detalle()).contains("LICENCIA DE MATERNIDAD","hasta");assertThat(candidato.disponible()).isFalse();
  assertThat(candidatos.motivosDeBloqueo(area,p.getId(),hoy.atTime(16,0),hoy.atTime(19,0),hoy)).anyMatch(m->m.contains("LICENCIA DE MATERNIDAD"));
  mvc.perform(get("/colaboradores").param("q",p.getDocumento())).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("LICENCIA DE MATERNIDAD"))).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Detalle privado"))));
 }
 @Test @WithUserDetails("talentohumano") void retiroConservaPersonaEHistorialYNoPermiteRenovacion()throws Exception {
  var auth=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
  Long id=db.queryForObject("SELECT id FROM colaborador WHERE activo=true ORDER BY id LIMIT 1",Long.class);
  long programas=db.queryForObject("SELECT count(*) FROM programacion_extendido WHERE colaborador_id=?",Long.class,id);
  LocalDate fecha=LocalDate.now(ZoneId.of("America/Bogota"));
  seguimiento.retirarColaborador(id,fecha,"Retiro "+"x".repeat(493));em.clear();
  var p=personas.findById(id).orElseThrow();assertThat(p.isActivo()).isFalse();assertThat(p.getFechaRetiro()).isEqualTo(fecha);assertThat(p.disponibleEn(fecha)).isFalse();
  assertThat(db.queryForObject("SELECT count(*) FROM programacion_extendido WHERE colaborador_id=?",Long.class,id)).isEqualTo(programas);
  assertThatThrownBy(()->seguimiento.estadoColaborador(id,true,null,"Intento de renovar retiro")).isInstanceOf(IllegalArgumentException.class);
  assertThatThrownBy(()->gestion.actualizarTurno(id,null)).isInstanceOf(IllegalArgumentException.class);
  assertThat(consulta.colaboradores(p.getArea().getId(),p.getDocumento())).isEmpty();
  assertThat(consulta.estadosLaborales(consulta.colaboradores(p.getArea().getId(),p.getDocumento(),true)).get(id)).extracting(ConsultaService.EstadoLaboralDto::nombre).containsExactly("RETIRADO");
  mvc.perform(get("/colaboradores/{id}/editar",id)).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Retiro registrado")));
 }
 @Test @WithUserDetails("basculas") void filtroDeRetiradosRespetaBusquedaYAlcance() throws Exception {
  long area = usuario.principal().areaIds().iterator().next();
  var visible = db.queryForMap("SELECT id, documento FROM colaborador WHERE area_id=? AND fecha_retiro IS NULL ORDER BY id LIMIT 1",area);
  long ajeno = db.queryForObject("SELECT id FROM colaborador WHERE area_id<>? AND fecha_retiro IS NULL ORDER BY id LIMIT 1",Long.class,area);
  db.update("UPDATE colaborador SET activo=false, fecha_retiro=current_date WHERE id IN (?,?)",visible.get("id"),ajeno);
  String documento = visible.get("documento").toString();
  var actual = mvc.perform(get("/colaboradores").param("q",documento)).andExpect(status().isOk()).andReturn();
  assertThat((java.util.List<?>)actual.getModelAndView().getModel().get("colaboradores")).isEmpty();
  var retirados = mvc.perform(get("/colaboradores").param("retirados","true").param("area",String.valueOf(area)).param("q",documento))
      .andExpect(status().isOk()).andExpect(model().attribute("retirados",true)).andReturn();
  assertThat((java.util.List<?>)retirados.getModelAndView().getModel().get("colaboradores")).hasSize(1);
  assertThat(retirados.getResponse().getContentAsString()).contains("RETIRADO");
  var propios = mvc.perform(get("/colaboradores").param("retirados","true")).andExpect(status().isOk())
      .andReturn().getModelAndView().getModel().get("colaboradores");
  mvc.perform(get("/colaboradores").param("retirados","true").param("area",db.queryForObject("SELECT area_id FROM colaborador WHERE id=?",Long.class,ajeno).toString()))
      .andExpect(status().isOk()).andExpect(model().attribute("areaBloqueada",true))
      .andExpect(model().attribute("areaSeleccionada",area))
      .andExpect(model().attribute("colaboradores",propios));
 }
 @Test @WithUserDetails("sistemas") void retiroExigeFechaYMotivoYRechazaFuturo(){
  Long id=db.queryForObject("SELECT id FROM colaborador WHERE activo=true LIMIT 1",Long.class);
  assertThatThrownBy(()->seguimiento.retirarColaborador(id,LocalDate.now().plusDays(1),"Fecha futura inválida")).isInstanceOf(IllegalArgumentException.class);
  assertThatThrownBy(()->seguimiento.retirarColaborador(id,LocalDate.now()," ")).isInstanceOf(IllegalArgumentException.class);
 }
 @Test @WithUserDetails("sistemas") void editarCargoConservaIdYRelacionesYRechazaDuplicado()throws Exception {
  Long id=db.queryForObject("SELECT cargo_id FROM colaborador LIMIT 1",Long.class);
  long vinculados=db.queryForObject("SELECT count(*) FROM colaborador WHERE cargo_id=?",Long.class,id);
  seguimiento.editarCargo(id,"COORDINADOR DE PATIO QA","Edición "+"x".repeat(492));
  assertThat(db.queryForObject("SELECT nombre FROM cargo WHERE id=?",String.class,id)).isEqualTo("COORDINADOR DE PATIO QA");
  assertThat(db.queryForObject("SELECT count(*) FROM colaborador WHERE cargo_id=?",Long.class,id)).isEqualTo(vinculados);
  String otro=db.queryForObject("SELECT nombre FROM cargo WHERE id<>? LIMIT 1",String.class,id);
  assertThatThrownBy(()->seguimiento.editarCargo(id,otro.toLowerCase(),"Intento de duplicado de cargo")).isInstanceOf(IllegalArgumentException.class);
  mvc.perform(get("/catalogos/organizacion")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Editar nombre de un cargo")));
 }
 @Test @WithUserDetails("talentohumano") void soloSistemasEditaCargoYNoHayAsignacionMasiva()throws Exception {
  mvc.perform(post("/catalogos/cargo/editar").with(csrf()).param("id","1").param("nombre","Otro nombre").param("motivo","Sin autorización de sistemas")).andExpect(status().isForbidden());
  mvc.perform(get("/colaboradores")).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("id=\"aptitud-masiva\""))));
 }
}
