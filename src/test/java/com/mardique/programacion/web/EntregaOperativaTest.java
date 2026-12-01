package com.mardique.programacion.web;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import com.mardique.programacion.service.SeguimientoOperativoService;

@SpringBootTest(properties={"app.datosDemostracion=false","app.inicializador.habilitado=false"})
@AutoConfigureMockMvc
@Transactional
class EntregaOperativaTest {
    @Test @WithUserDetails("talentohumano")
    void perfilConDosVigenciasSalarialesHistoricas() throws Exception {
        Long id = db.queryForObject("select min(id) from colaborador", Long.class);
        db.update("insert into colaborador_salario(colaborador_id,salario_base,vigencia_desde) values (?,100,'1997-03-01'),(?,200,'1997-04-01')", id, id);
        mvc.perform(get("/colaboradores/" + id + "/editar")).andExpect(status().isOk());
    }

    @Test @WithUserDetails("talentohumano")
    void administracionRestringidaASistemas() throws Exception {
        for(String ruta : new String[]{"/incidencias","/catalogos/organizacion","/cuenta/clave"})
            mvc.perform(get(ruta)).andExpect(status().isForbidden());
        mvc.perform(post("/cuenta/clave").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/catalogos/cargo/baja").with(csrf()).param("id","1").param("motivo","Prueba de permisos"))
            .andExpect(status().isForbidden());
    }
    @Test @WithUserDetails("sistemas")
    void sistemasVeAdministracion() throws Exception {
        for(String ruta : new String[]{"/incidencias","/catalogos/organizacion","/cuenta/clave"})
            mvc.perform(get(ruta)).andExpect(status().isOk());
    }
    @Test @WithUserDetails("talentohumano")
    void campanaConsultaSoloPropuestasPendientes() throws Exception {
        mvc.perform(get("/notificaciones/resumen")).andExpect(status().isOk())
            .andExpect(jsonPath("$.total").isNumber()).andExpect(jsonPath("$.recientes").isArray());
    }
    @Test @WithUserDetails("talentohumano")
    void campanaNoCuentaBorradoresNiIngresosYDescuentaAprobados() {
        Long id=db.queryForObject("SELECT id FROM programacion_extendido ORDER BY id LIMIT 1",Long.class);
        db.update("UPDATE programacion_extendido SET tipo='EXTENDIDO',estado='BORRADOR' WHERE id=?",id);
        long antes=servicio.totalPendientesRevision();
        db.update("UPDATE programacion_extendido SET estado='ENVIADA' WHERE id=?",id);
        assertThat(servicio.totalPendientesRevision()).isEqualTo(antes+1);
        assertThat(servicio.pendientesRevision(500)).anyMatch(f -> id.equals(((Number)f.get("id")).longValue()));
        db.update("UPDATE programacion_extendido SET tipo='INGRESO' WHERE id=?",id);
        assertThat(servicio.totalPendientesRevision()).isEqualTo(antes);
        db.update("UPDATE programacion_extendido SET tipo='EXTENDIDO',estado='APROBADA' WHERE id=?",id);
        assertThat(servicio.totalPendientesRevision()).isEqualTo(antes);
    }
    @Test @WithUserDetails("talentohumano")
    void pantallaCargaCampanaYNotificadaEsGris() throws Exception {
        var fila=db.queryForMap("SELECT id,coalesce(inicio_ajustado,inicio_programado)::date AS dia FROM programacion_extendido ORDER BY id LIMIT 1");
        db.update("UPDATE programacion_extendido SET estado='NOTIFICADA' WHERE id=?",fila.get("id"));
        String html=mvc.perform(get("/programaciones/dia").param("dia",fila.get("dia").toString()))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString().replaceAll("(?s)<!--.*?-->","");
        assertThat(html).contains("/js/seguimiento.js?", "/js/avisos-procesos.js?v=20261123e", "gestion-registros");
        assertThat(html).containsPattern("class=\"etiqueta etiqueta--gris\"[^>]*>NOTIFICADA");
        assertThat(html).doesNotContain("Mi contraseña", "href=\"/incidencias\"", "href=\"/catalogos/organizacion\"");
        mvc.perform(get("/programaciones/revision").param("dia",fila.get("dia").toString()))
            .andExpect(status().isOk()).andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content().string(org.hamcrest.Matchers.containsString("/js/avisos-procesos.js?v=20261123e")));
    }
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired SeguimientoOperativoService servicio;

    @Test @WithUserDetails("talentohumano")
    void nuevasPantallasSeRenderizan() throws Exception {
        for(String ruta : new String[]{"/programaciones/dia","/notificaciones/area","/entregas","/programaciones/revision","/operaciones"})
            mvc.perform(get(ruta)).andExpect(status().isOk());
        mvc.perform(get("/colaboradores/gestion")).andExpect(redirectedUrl("/colaboradores"));
    }
    @Test @WithUserDetails("sistemas")
    void sistemasEditaParametrosConVigencia() throws Exception {
        String clave=db.queryForObject("SELECT clave FROM parametro_laboral ORDER BY id LIMIT 1",String.class);
        servicio.parametro(clave,new BigDecimal("12.5"),LocalDate.now().plusDays(4),"Actualización autorizada para prueba de vigencia");
        assertThat(db.queryForObject("SELECT count(*) FROM parametro_laboral WHERE clave=? AND vigencia_desde=? AND valor=12.5",Integer.class,clave,LocalDate.now().plusDays(4))).isEqualTo(1);
        mvc.perform(get("/sistemas/parametros")).andExpect(status().isOk());
    }
    @Test @WithUserDetails("basculas")
    void coordinadorVeSeguimientoPeroNoAdministracion() throws Exception {
        mvc.perform(get("/notificaciones/area")).andExpect(status().isOk());
        mvc.perform(get("/programaciones/dia")).andExpect(status().isOk());
        mvc.perform(get("/sistemas/parametros")).andExpect(status().isForbidden());
        mvc.perform(get("/colaboradores/gestion")).andExpect(status().isForbidden());
    }
    @Test @WithUserDetails("talentohumano")
    void inactivarExigeMotivoYPermiteRenovar() {
        Long id=db.queryForObject("SELECT id FROM colaborador ORDER BY id LIMIT 1",Long.class);
        assertThatThrownBy(()->servicio.estadoColaborador(id,false,null," ")).isInstanceOf(IllegalArgumentException.class);
        servicio.estadoColaborador(id,false,null,"Terminación del contrato registrada");
        assertThat(db.queryForObject("SELECT activo FROM colaborador WHERE id=?",Boolean.class,id)).isFalse();
        servicio.estadoColaborador(id,true,LocalDate.now().plusMonths(1),"Renovación autorizada por un mes");
        assertThat(db.queryForObject("SELECT activo FROM colaborador WHERE id=?",Boolean.class,id)).isTrue();
        assertThat(db.queryForObject("SELECT count(*) FROM incidencia_operativa WHERE entidad='colaborador' AND entidad_id=?",Integer.class,id)).isGreaterThanOrEqualTo(2);
    }
    @Test @WithUserDetails("talentohumano")
    void duplicadoConservaFormularioYMuestraMensaje() throws Exception {
        Map<String,Object> c=db.queryForMap("SELECT documento,area_id,cargo_id FROM colaborador ORDER BY id LIMIT 1");
        mvc.perform(post("/colaboradores").with(csrf()).param("documento",c.get("documento").toString())
            .param("nombres","Persona").param("apellidos","Prueba").param("areaId",c.get("area_id").toString())
            .param("cargoId",c.get("cargo_id").toString()).param("activo","true"))
            .andExpect(status().isOk()).andExpect(view().name("colaborador-nuevo"))
            .andExpect(model().attributeHasErrors("formulario"));
    }
    @Test @WithUserDetails("talentohumano")
    void nombresLargosTienenErrorVisible() throws Exception {
        mvc.perform(post("/colaboradores").with(csrf()).param("documento","999999991")
            .param("nombres","A".repeat(121)).param("apellidos","Prueba").param("areaId","1").param("cargoId","1"))
            .andExpect(status().isBadRequest());
    }
    @Test
    void recepcionDirectaNoPermiteConfirmarDosVeces() {
        SeguimientoOperativoService.exigirPaso("PREPARADA","RECIBIDA",true);
        SeguimientoOperativoService.exigirPaso("PROGRAMADO","CON_NOVEDAD",false);
        assertThatThrownBy(()->SeguimientoOperativoService.exigirPaso("RECIBIDA","CON_NOVEDAD",true)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->SeguimientoOperativoService.exigirPaso("CON_NOVEDAD","RECIBIDA",true)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->SeguimientoOperativoService.exigirPaso("ENTREGADO","SALIDA",false)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test @WithUserDetails("talentohumano")
    void recepcionPersisteResponsableMotivoYEstado() throws Exception {
        var p=db.queryForMap("SELECT id,colaborador_id,area_id FROM programacion_extendido WHERE estado IN ('APROBADA','AJUSTADA','NOTIFICADA','EJECUTADA') ORDER BY id LIMIT 1");
        Long actor=db.queryForObject("SELECT id FROM usuario WHERE username='talentohumano'",Long.class);
        Long id=db.queryForObject("INSERT INTO lista_alimentacion(fecha,tipo,creado_por) VALUES('2078-11-01','MERIENDA',?) RETURNING id",Long.class,actor);
        db.update("INSERT INTO lista_alimentacion_persona(lista_id,colaborador_id,area_id,programacion_id) VALUES(?,?,?,?)",id,p.get("colaborador_id"),p.get("area_id"),p.get("id"));
        Long responsable=((Number)p.get("colaborador_id")).longValue();
        servicio.entregaAlimentacion(id,responsable,"RECIBIDA","Proveedor entregó la unidad faltante y quedó completo");
        assertThat(db.queryForObject("SELECT estado_entrega FROM lista_alimentacion WHERE id=?",String.class,id)).isEqualTo("RECIBIDA");
        assertThat(db.queryForObject("SELECT count(*) FROM incidencia_operativa WHERE entidad='lista_alimentacion' AND entidad_id=?",Integer.class,id)).isEqualTo(1);
        mvc.perform(get("/entregas").param("dia","2078-11-01").param("lista",id.toString())).andExpect(status().isOk())
            .andExpect(model().attributeExists("listaSeleccionada"));
    }

    @Test @WithUserDetails("talentohumano")
    void selectorCargaSoloResponsablesDeLaListaElegida() throws Exception {
        var p=db.queryForMap("SELECT id,colaborador_id,area_id FROM programacion_extendido WHERE estado IN ('APROBADA','AJUSTADA','NOTIFICADA','EJECUTADA','CERRADA') LIMIT 1");
        Long actor=db.queryForObject("SELECT id FROM usuario WHERE username='talentohumano'",Long.class);
        Long id=db.queryForObject("INSERT INTO lista_alimentacion(fecha,tipo,creado_por) VALUES('2078-11-01','MERIENDA',?) RETURNING id",Long.class,actor);
        db.update("INSERT INTO lista_alimentacion_persona(lista_id,colaborador_id,area_id,programacion_id) VALUES(?,?,?,?)",id,p.get("colaborador_id"),p.get("area_id"),p.get("id"));
        mvc.perform(get("/entregas").param("dia","2078-11-01").param("lista",id.toString())).andExpect(status().isOk())
            .andExpect(model().attribute("responsables",org.hamcrest.Matchers.hasSize(1)))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("/entregas/alimentacion/"+id)));
    }

    @Test @WithUserDetails("talentohumano")
    void estadoSeEditaEnPerfilYElInactivoSigueAccesible() throws Exception {
        var persona=db.queryForMap("SELECT id,documento FROM colaborador ORDER BY id LIMIT 1");
        String id=persona.get("id").toString();
        mvc.perform(post("/colaboradores/"+id+"/estado").with(csrf()).param("activo","false")
            .param("motivo","Terminación temporal registrada desde su perfil"))
            .andExpect(redirectedUrl("/colaboradores/"+id+"/editar")).andExpect(flash().attributeExists("mensaje"));
        mvc.perform(get("/colaboradores/"+id+"/editar")).andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Acción y vigencia del colaborador")))
            .andExpect(model().attributeExists("estadoPersonal"));
        mvc.perform(get("/colaboradores").param("q",persona.get("documento").toString())).andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("/colaboradores/"+id+"/editar")))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("<strong class=\"estado-laboral__titulo\">INACTIVO</strong>")));
    }

    @Test @WithUserDetails("talentohumano")
    void aptitudRepetidaMuestraAdvertenciaSinExito() throws Exception {
        var relacion=db.queryForMap("SELECT tipo_operacion_id,habilitacion_id FROM tipo_operacion_habilitacion LIMIT 1");
        mvc.perform(post("/operaciones/requisitos").with(csrf())
            .param("operacionId",relacion.get("tipo_operacion_id").toString())
            .param("habilitacionId",relacion.get("habilitacion_id").toString()))
            .andExpect(redirectedUrl("/operaciones"))
            .andExpect(flash().attribute("error","Esta aptitud ya está asignada a la operación."))
            .andExpect(flash().attributeCount(1));
    }

    @Test @WithUserDetails("sistemas")
    void porcentajeVisibleSeConvierteSinAlterarSuEscala() throws Exception {
        String clave="RECARGO_EXTRA_DIURNA";
        mvc.perform(post("/sistemas/parametros").with(csrf()).param("clave",clave)
            .param("valorVisible","25").param("desde",LocalDate.now().toString())
            .param("motivo","Recargo autorizado del veinticinco por ciento"))
            .andExpect(redirectedUrl("/sistemas/parametros?clave="+clave)).andExpect(flash().attributeExists("mensaje"));
        assertThat(db.queryForObject("SELECT valor FROM parametro_laboral WHERE clave=? AND vigencia_desde=?",BigDecimal.class,clave,LocalDate.now()))
            .isEqualByComparingTo("0.25");
        mvc.perform(get("/sistemas/parametros").param("clave",clave)).andExpect(status().isOk())
            .andExpect(model().attribute("valorActual","25"));
    }

    @Test @WithUserDetails("sistemas")
    void bajaDesdeSelectorExigeMotivoYGuardaIncidencia() throws Exception {
        Long cargo=db.queryForObject("SELECT id FROM cargo WHERE activo=true LIMIT 1",Long.class);
        mvc.perform(post("/catalogos/cargo/baja").with(csrf()).param("id",cargo.toString()).param("motivo",""))
            .andExpect(flash().attributeExists("error"));
        assertThat(db.queryForObject("SELECT activo FROM cargo WHERE id=?",Boolean.class,cargo)).isTrue();
        mvc.perform(post("/catalogos/cargo/baja").with(csrf()).param("id",cargo.toString()).param("motivo","Cargo retirado de la estructura operativa"))
            .andExpect(redirectedUrl("/catalogos/organizacion")).andExpect(flash().attributeExists("mensaje"));
        assertThat(db.queryForObject("SELECT activo FROM cargo WHERE id=?",Boolean.class,cargo)).isFalse();
    }

    @Test @WithUserDetails("basculas")
    void consultaDelDiaNoExponeOtrasAreas() {
        var areas=com.mardique.programacion.security.UsuarioPrincipal.class.cast(
            org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication().getPrincipal()).areaIds();
        for(var fila:servicio.dia(LocalDate.now())) {
            Long area=db.queryForObject("SELECT area_id FROM programacion_extendido WHERE id=?",Long.class,fila.get("id"));
            assertThat(areas).contains(area);
        }
    }

    @Test @WithUserDetails("sistemas")
    void bajaLogicaConservaReferencias() {
        Long cargo=db.queryForObject("SELECT cargo_id FROM colaborador ORDER BY id LIMIT 1",Long.class);
        Integer antes=db.queryForObject("SELECT count(*) FROM colaborador WHERE cargo_id=?",Integer.class,cargo);
        servicio.bajaCatalogo("cargo",cargo,"Cargo retirado por cambio de estructura organizativa");
        assertThat(db.queryForObject("SELECT activo FROM cargo WHERE id=?",Boolean.class,cargo)).isFalse();
        assertThat(db.queryForObject("SELECT count(*) FROM colaborador WHERE cargo_id=?",Integer.class,cargo)).isEqualTo(antes);
    }

    @Test @WithUserDetails("talentohumano")
    void loteDeCienDomingosSeGuardaCompleto() throws Exception {
        // Datos de la prueba dentro de la transacción: se revierten al terminar.
        db.update("""
            INSERT INTO colaborador(documento,nombres,apellidos,area_id,cargo_id,activo)
            SELECT 'REGLOTE' || g, 'Persona', 'Regresion', base.area_id,base.cargo_id,true
            FROM generate_series(1,100) g CROSS JOIN (SELECT area_id,cargo_id FROM colaborador ORDER BY id LIMIT 1) base
            """);
        var personas=db.queryForList("SELECT id,area_id FROM colaborador WHERE documento LIKE 'REGLOTE%' ORDER BY id LIMIT 100");
        assertThat(personas).hasSize(100);
        var peticion=post("/programaciones/lote").with(csrf()).param("enviar","false");
        var dia=LocalDate.now().plusYears(3).with(java.time.temporal.TemporalAdjusters.next(java.time.DayOfWeek.SUNDAY));
        for(int i=0;i<personas.size();i++) {
            var p=personas.get(i);String prefijo="extendidos["+i+"].";
            peticion.param(prefijo+"areaId",p.get("area_id").toString()).param(prefijo+"colaboradorId",p.get("id").toString())
                .param(prefijo+"tipo","DOMINGO").param(prefijo+"fecha",dia.toString()).param(prefijo+"horaInicio","07:00")
                .param(prefijo+"horaFin","19:00").param(prefijo+"motivo","Prueba de regresión de lote completo")
                .param(prefijo+"motivoExcepcionCandidato","Asignación autorizada para comprobar nivelación");
        }
        int antes=db.queryForObject("SELECT count(*) FROM programacion_extendido WHERE inicio_programado::date=?",Integer.class,dia);
        mvc.perform(peticion).andExpect(status().is3xxRedirection());
        assertThat(db.queryForObject("SELECT count(*) FROM programacion_extendido WHERE inicio_programado::date=?",Integer.class,dia)).isEqualTo(antes+100);
        assertThat(db.queryForObject("SELECT count(*) FROM programacion_extendido WHERE inicio_programado::date=? AND estado='BORRADOR'",Integer.class,dia)).isZero();
    }

    @Test @WithUserDetails("talentohumano")
    void transporteTrazaSalidaCaminoYEntrega() throws Exception {
        var base=db.queryForMap("SELECT vehiculo_id,destino_id,creado_por FROM viaje_transporte ORDER BY id LIMIT 1");
        Long id=db.queryForObject("INSERT INTO viaje_transporte(salida,vehiculo_id,destino_id,creado_por,estado,tipo) VALUES('2049-01-03 19:00',?,?,?,'PROGRAMADO','SALIDA') RETURNING id",Long.class,base.get("vehiculo_id"),base.get("destino_id"),base.get("creado_por"));
        
        
        db.update("INSERT INTO viaje_pasajero(viaje_id,colaborador_id,programacion_id) SELECT ?,colaborador_id,id FROM programacion_extendido LIMIT 1",id);
        servicio.entregaTransporte(id,((Number)servicio.responsablesViaje(id).getFirst().get("id")).longValue(),"ENTREGADO","Personal entregado en el destino sin novedades");
        assertThat(db.queryForObject("SELECT estado_ruta FROM viaje_transporte WHERE id=?",String.class,id)).isEqualTo("ENTREGADO");
        assertThat(db.queryForObject("SELECT estado FROM viaje_transporte WHERE id=?",String.class,id)).isEqualTo("REALIZADO");
        mvc.perform(get("/entregas").param("dia","2049-01-03").param("viaje",id.toString()))
            .andExpect(status().isOk()).andExpect(model().attributeDoesNotExist("viajeSeleccionado"));
    }

    @Test @WithUserDetails("talentohumano")
    void altaTemporalConservaFechaYComentario() throws Exception {
        var base=db.queryForMap("SELECT area_id,cargo_id FROM colaborador ORDER BY id LIMIT 1");
        LocalDate fin=LocalDate.now().plusMonths(1);
        mvc.perform(post("/colaboradores").with(csrf()).param("documento","REGTEMP001")
            .param("nombres","Persona").param("apellidos","Temporal").param("activo","true")
            .param("areaId",base.get("area_id").toString()).param("cargoId",base.get("cargo_id").toString())
            .param("vigenteHasta",fin.toString()).param("comentario","Contrato de apoyo temporal por un mes"))
            .andExpect(status().is3xxRedirection());
        var fila=db.queryForMap("SELECT vigente_hasta,comentario FROM colaborador WHERE documento='REGTEMP001'");
        assertThat(fila.get("vigente_hasta").toString()).isEqualTo(fin.toString());
        assertThat(fila.get("comentario")).isEqualTo("Contrato de apoyo temporal por un mes");
    }
}
