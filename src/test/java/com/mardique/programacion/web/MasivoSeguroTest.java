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
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import com.mardique.programacion.service.*;

@SpringBootTest(properties={"app.datosDemostracion=false","app.inicializador.habilitado=false"})
@AutoConfigureMockMvc @Transactional @WithUserDetails("talentohumano")
class MasivoSeguroTest {
    @Autowired MockMvc mvc; @Autowired JdbcTemplate db;
    @Autowired ProgramacionService programacion; @Autowired ColaboradorGestionService colaboradores;
    @Test void prepararCienPersonasPorPostConservaIndices() throws Exception {
        db.update("INSERT INTO colaborador(documento,nombres,apellidos,area_id,cargo_id,activo) SELECT 'PREPSEG' || g,'Persona','Masiva',area_id,cargo_id,true FROM generate_series(1,100) g CROSS JOIN (SELECT area_id,cargo_id FROM colaborador LIMIT 1) base");
        var ids=db.queryForList("SELECT id FROM colaborador WHERE documento LIKE 'PREPSEG%' ORDER BY id",Long.class);
        var req=post("/programaciones/preparar").with(csrf()).param("masivo","true").param("fecha",LocalDate.now().plusYears(2).toString())
            .param("horaInicio","07:00").param("horaFin","19:00").param("motivo","Preparación masiva autorizada");
        ids.forEach(id -> req.param("ids",id.toString()));
        mvc.perform(req).andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("extendidos[99].colaboradorId")));
    }
    @Test void rechazaRangoExcesivoSinTruncar() {
        Long id=db.queryForObject("SELECT id FROM colaborador WHERE activo=true LIMIT 1",Long.class);
        assertThatThrownBy(()->programacion.fichasSeleccionadas(List.of(id),LocalDate.now(),LocalDate.now().plusDays(100),LocalTime.of(7,0),LocalTime.of(19,0),"Prueba de rango"))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("100 fichas");
    }
    @Test void noPreparaUnaOperacionInactiva() throws Exception {
        Long operacion=db.queryForObject("SELECT id FROM tipo_operacion WHERE activo=true LIMIT 1",Long.class);
        db.update("UPDATE tipo_operacion SET activo=false WHERE id=?",operacion);
        mvc.perform(post("/programaciones/preparar").with(csrf()).param("tipoOperacionId",operacion.toString()))
            .andExpect(redirectedUrl("/programaciones/nueva")).andExpect(flash().attributeExists("error"));
    }
    @Test void noPreparaFechasFueraDeVigencia() {
        Long id=db.queryForObject("SELECT id FROM colaborador WHERE activo=true LIMIT 1",Long.class);
        db.update("UPDATE colaborador SET vigente_hasta=current_date WHERE id=?",id);
        assertThatThrownBy(()->programacion.fichasSeleccionadas(List.of(id),LocalDate.now().plusDays(1),LocalTime.of(7,0),LocalTime.of(19,0),"Prueba de vigencia"))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("vigencia");
    }
    @Test void aptitudMasivaRepetidaNoDuplicaNiProlongaVigencia() {
        Long id=db.queryForObject("SELECT id FROM colaborador WHERE activo=true LIMIT 1",Long.class);
        Long aptitud=db.queryForObject("SELECT id FROM habilitacion WHERE activa=true LIMIT 1",Long.class);
        db.update("UPDATE colaborador SET vigente_hasta=null WHERE id=?",id);
        var fecha=LocalDate.now().plusYears(2);
        db.update("DELETE FROM colaborador_habilitacion WHERE colaborador_id=? AND habilitacion_id=?",id,aptitud);
        assertThat(colaboradores.guardarAptitudMasiva(List.of(id,id),aptitud,fecha)).isEqualTo(1);
        assertThat(colaboradores.guardarAptitudMasiva(List.of(id),aptitud,fecha)).isZero();
        assertThat(db.queryForObject("SELECT count(*) FROM colaborador_habilitacion WHERE colaborador_id=? AND habilitacion_id=?",Integer.class,id,aptitud)).isEqualTo(1);
    }
}
