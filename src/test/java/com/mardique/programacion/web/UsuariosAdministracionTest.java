package com.mardique.programacion.web;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import com.mardique.programacion.domain.TipoUsuarioRol;
import com.mardique.programacion.service.UsuariosAdministracionService;
import com.mardique.programacion.security.UsuarioDetailsServiceImpl;

@SpringBootTest(properties={"app.datosDemostracion=false","app.inicializador.habilitado=false"})
@AutoConfigureMockMvc @Transactional
class UsuariosAdministracionTest {
    @Autowired MockMvc mvc; @Autowired JdbcTemplate db;
    @Autowired UsuariosAdministracionService servicio; @Autowired UsuarioDetailsServiceImpl detalles;
    private Long area() {return db.queryForObject("SELECT id FROM area WHERE activa=true ORDER BY id LIMIT 1",Long.class);}
    @Test @WithUserDetails("sistemas")
    void pintaFormularioYLogoSinExponerHashes() throws Exception {
        Long id=db.queryForObject("SELECT id FROM usuario WHERE username='basculas'",Long.class);
        for(String ruta:List.of("/sistemas/usuarios","/sistemas/usuarios?id="+id)) {
            String html=mvc.perform(get(ruta)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(html).contains("Usuarios y accesos","/images/Icon180.png?v=20261123e").doesNotContain("password_hash","$2a$","data:image/svg+xml,<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 32 32'");
        }
        mvc.perform(get("/favicon.ico")).andExpect(redirectedUrl("/images/Icon180.png?v=20261123d"));
    }
    @Test @WithUserDetails("talentohumano")
    void talentoHumanoNoPuedeAdministrarUsuarios() throws Exception {
        assertThatThrownBy(()->servicio.usuarios()).isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        mvc.perform(get("/sistemas/usuarios")).andExpect(status().isForbidden());
        mvc.perform(post("/sistemas/usuarios").with(csrf()).param("username","noautorizado").param("nombreCompleto","Persona Prueba").param("motivo","Intento no permitido"))
            .andExpect(status().isForbidden());
    }
    @Test @WithUserDetails("sistemas")
    void creaCuentaConRolAreaYAuditoria() throws Exception {
        mvc.perform(post("/sistemas/usuarios").with(csrf()).param("username","regseguro23").param("nombreCompleto","Persona de Prueba")
            .param("activo","true").param("roles","COORD_AREA").param("areas",area().toString())
            .param("claveNueva","Frase segura para pruebas 23!").param("confirmacion","Frase segura para pruebas 23!")
            .param("motivo","Alta autorizada para coordinación de área"))
            .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("mensaje"));
        var u=db.queryForMap("SELECT id,password_hash FROM usuario WHERE username='regseguro23'");
        assertThat(new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().matches("Frase segura para pruebas 23!",(String)u.get("password_hash"))).isTrue();
        assertThat(db.queryForObject("SELECT count(*) FROM usuario_area WHERE usuario_id=?",Integer.class,u.get("id"))).isEqualTo(1);
        assertThat(db.queryForObject("SELECT count(*) FROM auditoria WHERE entidad='usuario' AND entidad_id=?",Integer.class,u.get("id"))).isGreaterThan(0);
    }
    @Test @WithUserDetails("sistemas")
    void cambioDeRolesYAreasRevocaSesionPrevia() throws Exception {
        var usuario=detalles.loadUserByUsername("basculas");
        var sesion=new MockHttpSession();
        sesion.setAttribute("SPRING_SECURITY_CONTEXT",new org.springframework.security.core.context.SecurityContextImpl(
            org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(usuario,null,usuario.getAuthorities())));
        Long id=db.queryForObject("SELECT id FROM usuario WHERE username='basculas'",Long.class);
        servicio.guardar(id,"basculas","Coordinador de Prueba",true,List.of(TipoUsuarioRol.COORD_AREA),List.of(area()),"","","Reasignación autorizada de alcance y rol");
        mvc.perform(get("/colaboradores").session(sesion).with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication(
            org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(usuario,null,usuario.getAuthorities()))))
            .andExpect(redirectedUrl("/login?expirado"));
        assertThat(sesion.isInvalid()).isTrue();
    }
    @Test @WithUserDetails("sistemas")
    void restableceClaveYCambiaNombreSinExponerClaveEnAuditoria() {
        Long id=db.queryForObject("SELECT id FROM usuario WHERE username='basculas'",Long.class);
        servicio.guardar(id,"coordinador.renombrado","Coordinador de Prueba",true,List.of(TipoUsuarioRol.COORD_AREA),List.of(area()),
            "Nueva frase reservada 23!","Nueva frase reservada 23!","Restablecimiento solicitado por el titular");
        var u=db.queryForMap("SELECT username,password_hash FROM usuario WHERE id=?",id);
        assertThat(u.get("username")).isEqualTo("coordinador.renombrado");
        assertThat(new org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder().matches("Nueva frase reservada 23!",(String)u.get("password_hash"))).isTrue();
        assertThat(db.queryForList("SELECT valor_nuevo::text FROM auditoria WHERE entidad='usuario' AND entidad_id=?",String.class,id).toString())
            .doesNotContain("Nueva frase reservada","$2a$");
    }
    @Test @WithUserDetails("sistemas")
    void protegeAdministradorYUsuariosDuplicados() {
        Long id=db.queryForObject("SELECT id FROM usuario WHERE username='sistemas'",Long.class);
        assertThatThrownBy(()->servicio.guardar(id,"sistemas","Sistemas",false,List.of(TipoUsuarioRol.ADMIN),List.of(),"","","Inactivación de prueba no permitida"))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("propia cuenta");
    }
    @Test @WithUserDetails("sistemas")
    void rechazaUsuarioDuplicadoAntesDeEscribir() {
        assertThatThrownBy(()->servicio.guardar(null,"SISTEMAS","Duplicado",true,List.of(TipoUsuarioRol.ADMIN),List.of(),"Frase segura duplicado!","Frase segura duplicado!","Alta duplicada no permitida"))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ya está registrado");
    }
    @Test @WithUserDetails("sistemas")
    void coordinadorNecesitaArea() {
        assertThatThrownBy(()->servicio.guardar(null,"sinarea23","Coordinador",true,List.of(TipoUsuarioRol.COORD_AREA),List.of(),"Frase segura sin área!","Frase segura sin área!","Alta incompleta no permitida"))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("al menos un área");
    }
    @Test @WithUserDetails("sistemas")
    void puedeRenombrarSuCuentaSinBloquearLaAuditoria() {
        Long id=db.queryForObject("SELECT id FROM usuario WHERE username='sistemas'",Long.class);
        servicio.guardar(id,"sistemas.renombrado","Administrador de Sistemas",true,List.of(TipoUsuarioRol.ADMIN),List.of(),"","","Cambio autorizado del identificador de acceso");
        assertThat(db.queryForObject("SELECT username FROM usuario WHERE id=?",String.class,id)).isEqualTo("sistemas.renombrado");
        assertThat(db.queryForObject("SELECT version_sesion FROM usuario WHERE id=?",Long.class,id)).isGreaterThan(0L);
    }
}
