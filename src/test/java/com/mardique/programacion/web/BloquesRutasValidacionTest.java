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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;
import com.mardique.programacion.service.*;

@SpringBootTest(properties={"app.datosDemostracion=false","app.inicializador.habilitado=false"})
@AutoConfigureMockMvc @Transactional @WithUserDetails("talentohumano")
class BloquesRutasValidacionTest {
    @Test void seActualizaElEstadoDelAvisoSinRecargarLaPagina() throws Exception {
        var fila = db.queryForMap("""
            select n.id, n.programacion_id from notificacion_sms n
            join programacion_extendido p on p.id=n.programacion_id
            where p.estado not in ('CANCELADA','RECHAZADA') order by n.id desc limit 1
            """);
        String id = fila.get("programacion_id").toString();
        for (String estado : List.of("PENDIENTE", "ENVIADO")) {
            db.update("update notificacion_sms set estado=? where id=?", estado, fila.get("id"));
            mvc.perform(get("/programaciones/estado-avisos").param("ids", id))
                .andExpect(status().isOk()).andExpect(jsonPath("$['" + id + "']").value(estado));
        }
    }
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired ProgramacionService servicio;
    @Autowired ConsultaService consulta;
    @Autowired TransporteService transporte;
    @Autowired jakarta.persistence.EntityManager em;

    @Test void listadoConFechaMuestraAprobadosSinAccionesDeNotificacion() throws Exception {
        String b=bloque();servicio.decidirBloque(b,"aprobar",null,null,null);
        String documento=db.queryForObject("SELECT c.documento FROM colaborador c JOIN programacion_extendido p ON p.colaborador_id=c.id WHERE p.bloque_id=? ORDER BY p.id LIMIT 1",String.class,b);
        mvc.perform(get("/programaciones").param("dia","2079-04-07").param("q",documento)).andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Notificar"))))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("/avisar"))))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("2079")));
    }
    @Test void horasDelPeriodoRepartenTurnosYExcluyenRechazados() {
        String b=bloque();
        var filas=em.createQuery("select p from ProgramacionExtendido p where p.bloqueId=:b",com.mardique.programacion.domain.ProgramacionExtendido.class).setParameter("b",b).getResultList();
        for(var p:filas){p.setEstado(com.mardique.programacion.domain.EstadoProgramacion.RECHAZADA);}
        var p=filas.getFirst();p.setEstado(com.mardique.programacion.domain.EstadoProgramacion.APROBADA);
        p.setInicioProgramado(LocalDateTime.of(2079,4,30,22,0));p.setFinProgramado(LocalDateTime.of(2079,5,1,4,0));em.flush();
        assertThat(consulta.horasProgramadasPeriodo(LocalDate.of(2079,4,1),LocalDate.of(2079,5,1))).isEqualByComparingTo("2");
        assertThat(consulta.horasProgramadasPeriodo(LocalDate.of(2079,5,1),LocalDate.of(2079,6,1))).isEqualByComparingTo("4");
    }
    @Test void dashboardYCatalogoMuestranLasNuevasOpciones() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk()).andExpect(model().attributeExists("horasSemana","horasMes"))
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Horas de este mes")))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("fa-shield-halved\"></i> Alcance"))));
        mvc.perform(get("/transporte/vehiculos")).andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Registrar destino"))))
            .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Destinos registrados"))));
    }

    String bloque() {
        String bloque=UUID.randomUUID().toString();
        db.update("""
            INSERT INTO programacion_extendido(colaborador_id,area_id,tipo,inicio_programado,fin_programado,
            horas_programadas,motivo,estado,solicitante_id,bloque_id)
            SELECT id,area_id,'EXTENDIDO',timestamp '2079-04-07 19:00',timestamp '2079-04-07 23:00',
            4,'Comprobacion de bloque','ENVIADA',(SELECT id FROM usuario WHERE username='talentohumano'),?
            FROM colaborador WHERE activo=true AND fecha_retiro IS NULL AND vigente_hasta IS NULL ORDER BY colaborador.id LIMIT 5
            """,bloque);
        assertThat(db.queryForObject("SELECT count(*) FROM programacion_extendido WHERE bloque_id=?",Integer.class,bloque)).isEqualTo(5);
        return bloque;
    }
    @Test void cincoPersonasSonUnBloqueYSeApruebanJuntas() throws Exception {
        long antes=consulta.programacionesPorRevisar();
        long antesDia=consulta.totalBloques(null,null,LocalDate.of(2079,4,7));
        String bloque=bloque();
        assertThat(consulta.programacionesPorRevisar()).isEqualTo(antes+1);
        assertThat(consulta.totalBloques(null,null,LocalDate.of(2079,4,7))).isEqualTo(antesDia+1);
        assertThat(consulta.totalBloques(null,"NoExisteNadieConEsteNombre",LocalDate.of(2079,4,7))).isZero();
        mvc.perform(get("/programaciones/revision")).andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("/programaciones/bloques/"+bloque+"/decision")));
        mvc.perform(post("/programaciones/bloques/{id}/decision",bloque).with(csrf()).param("accion","aprobar"))
            .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("mensaje"));
        em.flush();
        assertThat(db.queryForObject("SELECT count(*) FROM programacion_extendido WHERE bloque_id=? AND estado='APROBADA'",Integer.class,bloque)).isEqualTo(5);
        assertThat(db.queryForObject("SELECT sum(horas_programadas) FROM programacion_extendido WHERE bloque_id=?",Integer.class,bloque)).isEqualTo(20);
    }
    @Test void ajusteAfectaTodasLasPersonasConHorasIndividuales() {
        String b=bloque();servicio.decidirBloque(b,"ajustar",LocalDateTime.of(2079,4,7,18,0),LocalDateTime.of(2079,4,7,23,0),"Cambio de horario autorizado");
        assertThat(db.queryForObject("SELECT count(*) FROM programacion_extendido WHERE bloque_id=? AND estado='AJUSTADA' AND horas_ajustadas=5",Integer.class,b)).isEqualTo(5);
    }
    @Test void eliminarConservaHistorialYMotivo() {
        String b=bloque();servicio.decidirBloque(b,"eliminar",null,null,"Operacion cancelada por el encargado");
        assertThat(db.queryForObject("SELECT count(*) FROM programacion_extendido WHERE bloque_id=? AND estado='RECHAZADA' AND comentario_th=?",Integer.class,b,"Operacion cancelada por el encargado")).isEqualTo(5);
    }
    @Test void coordinadorNoPuedeDecidirBloque() throws Exception {
        String b=bloque();mvc.perform(post("/programaciones/bloques/{id}/decision",b).with(csrf())
            .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user("coord").roles("COORDINADOR"))
            .param("accion","aprobar")).andExpect(status().isForbidden());
    }
    @Test void noPermiteSimbolosNiTextoExcesivoAunqueSeOmitaJavascript() throws Exception {
        for(String valor:List.of("Texto $#!* no permitido","' OR 1=1; DROP TABLE colaborador; --","a".repeat(501)))
            mvc.perform(post("/programaciones/bloques/{id}/decision",UUID.randomUUID()).with(csrf()).param("accion","eliminar").param("motivo",valor)).andExpect(status().isBadRequest());
        assertThat(LimitesTextoFilter.caracteresPermitidos("motivo","Cambio de operación, miércoles 25. Nueva hora: 7:00 PM")).isTrue();
        assertThat(LimitesTextoFilter.caracteresPermitidos("password","Clave!#$@*")).isTrue();
    }
    @Test void reporteNoUsaDestinoComunYNuevasRutasNoLoExigen() throws Exception {
        Long vehiculo=db.queryForObject("SELECT id FROM vehiculo WHERE activo=true LIMIT 1",Long.class);
        var viaje=transporte.crear(LocalDateTime.of(2079,4,8,19,0),vehiculo,null,com.mardique.programacion.domain.TipoViaje.SALIDA);
        em.flush();assertThat(viaje.getDestino()).isNull();
        mvc.perform(get("/transporte/reporte").param("dia","2079-04-08"))
            .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Recogida - destino")));
        mvc.perform(get("/transporte").param("dia","2079-04-08")).andExpect(status().isOk())
            .andExpect(content().string(org.hamcrest.Matchers.containsString("Residencia de cada colaborador")));
    }
}
