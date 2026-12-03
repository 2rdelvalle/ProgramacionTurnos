package com.mardique.programacion.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class NavegacionAgrupadaTest {
    private static final String DIA = "?dia=2026-12-01";
    @Autowired MockMvc mvc;

    private String abrir(String ruta) throws Exception {
        return mvc.perform(get(ruta)).andExpect(status().isOk()).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private void verificarRecorrido(String origen, String destino) throws Exception {
        assertThat(abrir(origen)).contains("href=\"" + destino + "\"");
        assertThat(abrir(destino)).contains("href=\"" + origen + "\"");
    }

    @Test @WithUserDetails("sistemas")
    void sistemasPuedeEntrarYRegresarPorCadaAcceso() throws Exception {
        assertThat(abrir("/")).contains("href=\"/sistemas\"");
        for (String destino : List.of("/sistemas/usuarios", "/catalogos/organizacion", "/sistemas/parametros", "/incidencias")) {
            verificarRecorrido("/sistemas", destino);
        }
        verificarRecorrido("/programaciones" + DIA, "/turnos" + DIA);
        verificarRecorrido("/programaciones" + DIA, "/programaciones/dia" + DIA);
        verificarRecorrido("/alimentacion" + DIA, "/sistemas/alimentacion" + DIA);
        verificarRecorrido("/alimentacion" + DIA, "/entregas" + DIA);
        verificarRecorrido("/transporte" + DIA, "/transporte/vehiculos" + DIA);
        verificarRecorrido("/operaciones", "/operaciones/aptitudes");
    }

    @Test @WithUserDetails("talentohumano")
    void talentoHumanoUsaTurnosYRecepcion() throws Exception {
        verificarRecorrido("/programaciones" + DIA, "/turnos" + DIA);
        verificarRecorrido("/alimentacion" + DIA, "/entregas" + DIA);
        assertThat(abrir("/alimentacion" + DIA)).doesNotContain("href=\"/sistemas/alimentacion", "href=\"/sistemas\"");
        mvc.perform(get("/sistemas")).andExpect(status().isForbidden());
        mvc.perform(get("/sistemas/alimentacion")).andExpect(status().isForbidden());
    }

    @Test @WithUserDetails("operaciones")
    void coordinacionDeOperacionesPuedeConsultarLosCursos() throws Exception {
        verificarRecorrido("/operaciones", "/operaciones/aptitudes");
        assertThat(abrir("/programaciones")).doesNotContain("href=\"/turnos", "href=\"/sistemas\"");
    }

    @Test @WithUserDetails("basculas")
    void coordinacionDeAreaConservaElDiaSinMostrarConfiguracion() throws Exception {
        assertThat(abrir("/")).contains("href=\"/programaciones/dia\"", "Personal de hoy");
        verificarRecorrido("/programaciones" + DIA, "/programaciones/dia" + DIA);
        assertThat(abrir("/programaciones")).doesNotContain("href=\"/turnos", "href=\"/operaciones", "href=\"/sistemas\"");
        for (String ruta : List.of("/turnos", "/operaciones/aptitudes", "/sistemas")) {
            mvc.perform(get(ruta)).andExpect(status().isForbidden());
        }
    }
}
