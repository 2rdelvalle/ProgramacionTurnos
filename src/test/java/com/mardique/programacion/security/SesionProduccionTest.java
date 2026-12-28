package com.mardique.programacion.security;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties={"app.datosDemostracion=false","app.inicializador.habilitado=false"})
@AutoConfigureMockMvc @Transactional
class SesionProduccionTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    private String token(MvcResult r) throws Exception {
        var m=Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(r.getResponse().getContentAsString());
        assertThat(m.find()).isTrue();return m.group(1);
    }
    private MockHttpSession entrar() throws Exception { return entrar("talentohumano"); }
    private MockHttpSession entrar(String usuario) throws Exception {
        var acceso=mvc.perform(get("/login")).andExpect(status().isOk()).andReturn();
        var sesion=(MockHttpSession)acceso.getRequest().getSession(false);
        var login=mvc.perform(post("/login").session(sesion).param("username",usuario).param("password","basico").param("_csrf",token(acceso)))
            .andExpect(authenticated().withUsername(usuario)).andExpect(status().is3xxRedirection()).andReturn();
        return (MockHttpSession)login.getRequest().getSession(false);
    }
    @Test void entrarSalirYVolverAEntrarConTokensDelHtml() throws Exception {
        for(int i=0;i<3;i++) {
            var sesion=entrar();
            var pantalla=mvc.perform(get("/colaboradores").session(sesion)).andExpect(status().isOk()).andReturn();
            mvc.perform(post("/logout").session(sesion).param("_csrf",token(pantalla)))
                .andExpect(redirectedUrl("/login?salir")).andExpect(unauthenticated());
            assertThat(sesion.isInvalid()).isTrue();
            mvc.perform(get("/login?salir")).andExpect(status().isOk());
        }
    }
    @Test void tokenDeOtraSesionNoPermiteIngresar() throws Exception {
        var viejo=mvc.perform(get("/login")).andReturn();
        var nuevo=mvc.perform(get("/login")).andReturn();
        mvc.perform(post("/login").session((MockHttpSession)nuevo.getRequest().getSession(false))
            .param("username","talentohumano").param("password","basico").param("_csrf",token(viejo)))
            .andExpect(redirectedUrl("/login?expirado")).andExpect(unauthenticated());
    }
    @Test void formularioViejoNoModificaDatosYExplicaSesion() throws Exception {
        var sesion=entrar();
        mvc.perform(post("/catalogos/cargo/baja").session(sesion).param("id","1").param("motivo","No debe ejecutarse")
            .param("_csrf","token-anterior"))
            .andExpect(status().isForbidden()).andExpect(forwardedUrl("/403"));
    }
    @Test void cuentaInactivaRevocaSesionAbierta() throws Exception {
        var sesion=entrar();
        db.update("UPDATE usuario SET activo=false WHERE username='talentohumano'");
        mvc.perform(get("/colaboradores").session(sesion)).andExpect(redirectedUrl("/login?expirado"));
        assertThat(sesion.isInvalid()).isTrue();
    }
    @Test void cambiarClaveCierraTambienOtraSesion() throws Exception {
        var primera=entrar("sistemas");var segunda=entrar("sistemas");
        mvc.perform(post("/cuenta/clave").session(primera).with(csrf()).param("claveActual","basico")
            .param("claveNueva","Frase de prueba segura 2026!").param("confirmacion","Frase de prueba segura 2026!"))
            .andExpect(redirectedUrl("/login?clave"));
        assertThat(primera.isInvalid()).isTrue();
        mvc.perform(get("/").session(segunda)).andExpect(redirectedUrl("/login?expirado"));
        assertThat(segunda.isInvalid()).isTrue();
    }
    @Test @WithUserDetails("sistemas") void claveIncorrectaNoCambiaHash() throws Exception {
        String antes=db.queryForObject("SELECT password_hash FROM usuario WHERE username='sistemas'",String.class);
        mvc.perform(post("/cuenta/clave").with(csrf()).param("claveActual","incorrecta")
            .param("claveNueva","Otra frase segura de prueba").param("confirmacion","Otra frase segura de prueba"))
            .andExpect(flash().attributeExists("error"));
        assertThat(db.queryForObject("SELECT password_hash FROM usuario WHERE username='sistemas'",String.class)).isEqualTo(antes);
    }
    @Test @WithUserDetails("basculas") void diagnosticoRestringidoYHeaders() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isForbidden());
        mvc.perform(get("/login")).andExpect(header().exists("Content-Security-Policy"))
            .andExpect(header().string("X-Content-Type-Options","nosniff"));
    }
    @Test void bloqueoSobreviveAOtroNavegadorYTerminaAlMinuto() throws Exception {
        String usuario="talentohumano";
        for(int restantes=2;restantes>=0;restantes--) {
            mvc.perform(post("/login").with(csrf()).param("username",usuario).param("password","incorrecta"))
                .andExpect(unauthenticated()).andExpect(request().sessionAttribute("loginRestantes",restantes));
        }
        mvc.perform(post("/login").with(csrf()).param("username",usuario).param("password","basico"))
            .andExpect(unauthenticated()).andExpect(request().sessionAttribute("loginRestantes",0));
        assertThat(db.queryForObject("select count(*) from seguridad_acceso where cuenta=? and resultado='BLOQUEO_VIGENTE'",Integer.class,usuario)).isPositive();
        db.update("update seguridad_intento set bloqueo_hasta=clock_timestamp()-interval '1 second' where cuenta=?",usuario);
        entrar(usuario);
        assertThat(db.queryForObject("select fallos from seguridad_intento where cuenta=?",Integer.class,usuario)).isZero();
    }
    @Test void pulsoConCsrfIncorrectoConservaLaSesionActiva() throws Exception {
        var sesion=entrar();
        mvc.perform(post("/sesion/actividad").session(sesion).with(csrf().useInvalidToken()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/sesion/actividad").session(sesion).with(csrf())).andExpect(status().isOk());
    }

    @Test void unaCuentaInexistenteDejaTrazaSinCrearSuPropioContador() throws Exception {
        mvc.perform(post("/login").with(csrf()).param("username","qa-desconocida").param("password","incorrecta"))
                .andExpect(unauthenticated());
        assertThat(db.queryForObject("select count(*) from seguridad_intento where cuenta='qa-desconocida'",Integer.class)).isZero();
        assertThat(db.queryForObject("select count(*) from seguridad_acceso where cuenta='qa-desconocida'",Integer.class)).isPositive();
    }

    @Test void depuraContadoresDesconocidosVencidosYConservaLaTrazaReciente() {
        db.update("insert into seguridad_intento(cuenta, ultima_actividad) values ('qa-ausente',now()-interval '2 days'),('qa-reciente',now())");
        db.update("insert into seguridad_acceso(cuenta,resultado,fecha) values ('qa-ausente','CLAVE_RECHAZADA',now()),('qa-ausente','CLAVE_RECHAZADA',now()-interval '91 days')");
        new DepuracionAcceso(db,90).depurar();
        assertThat(db.queryForList("select cuenta from seguridad_intento where cuenta in ('qa-ausente','qa-reciente')",String.class)).containsExactly("qa-reciente");
        assertThat(db.queryForObject("select count(*) from seguridad_acceso where cuenta='qa-ausente'",Integer.class)).isOne();
    }

    @Test void consultaNoRenuevaYPulsoNoReviveUnaSesionVencida() throws Exception {
        var sesion=entrar();
        long previo=System.currentTimeMillis()+20_000;
        sesion.setAttribute("actividadHasta",previo);
        mvc.perform(get("/colaboradores").session(sesion)).andExpect(status().isOk());
        assertThat(sesion.getAttribute("actividadHasta")).isEqualTo(previo);
        mvc.perform(post("/sesion/actividad").session(sesion).with(csrf())).andExpect(status().isOk());
        assertThat((Long)sesion.getAttribute("actividadHasta")).isGreaterThan(previo);
        mvc.perform(post("/sesion/actividad").session(sesion).with(csrf()).param("editando","true"))
            .andExpect(status().isOk());
        long aviso = (Long)sesion.getAttribute("actividadAviso");
        assertThat((Long)sesion.getAttribute("actividadHasta") - aviso).isEqualTo(360_000L);
        sesion.setAttribute("actividadHasta",System.currentTimeMillis()-1);
        mvc.perform(post("/sesion/actividad").session(sesion).with(csrf())).andExpect(status().isUnauthorized());
        assertThat(sesion.isInvalid()).isTrue();
    }
}
