package com.mardique.programacion.web;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.context.support.WithUserDetails;
import com.mardique.programacion.domain.TipoProgramacion;
import com.mardique.programacion.service.*;

@SpringBootTest
class BloquesConcurrentesTest {
    @Autowired JdbcTemplate db;
    @Autowired ProgramacionService servicio;
    @Autowired UserDetailsService cuentas;

    @ParameterizedTest(name = "Bloques simultáneos con solapamiento = {0}")
    @ValueSource(booleans = {true, false})
    @WithUserDetails("basculas")
    void dosSolicitudesSobreUnaPersonaRespetanLosIntervalos(boolean solapados) throws Exception {
        var personas = db.queryForList("SELECT c.id, c.area_id FROM colaborador c JOIN usuario_area ua ON ua.area_id=c.area_id JOIN usuario u ON ua.usuario_id=u.id WHERE u.username='basculas' AND c.activo AND c.fecha_retiro IS NULL AND c.vigente_hasta IS NULL ORDER BY c.id LIMIT 3");
        assertThat(personas).hasSize(3);
        var motivo = "Prueba concurrente " + UUID.randomUUID();
        var dia = LocalDate.of(2081, 6, 17);
        var salida = new CyclicBarrier(2);
        var coordinador = SecurityContextHolder.getContext().getAuthentication();
        var talentoHumano = cuentas.loadUserByUsername("talentohumano");
        var revisor = UsernamePasswordAuthenticationToken.authenticated(talentoHumano, null, talentoHumano.getAuthorities());
        long cursor=db.queryForObject("SELECT coalesce(max(id),0) FROM actualizacion_area",Long.class);
        try (var pool = Executors.newFixedThreadPool(2)) {
            List<Future<String>> resultados = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                var fichas = new ArrayList<FormularioProgramacion>();
                var auth = i == 0 ? coordinador : revisor;
                int desde = i == 0 ? 7 : (solapados ? 8 : 12);
                for (var persona : List.of(personas.get(i+1), personas.get(0))) {
                    var f = new FormularioProgramacion();
                    f.setAreaId((Long)persona.get("area_id")); f.setColaboradorId((Long)persona.get("id"));
                    f.setFecha(dia); f.setHoraInicio(LocalTime.of(desde,0)); f.setHoraFin(LocalTime.of(desde+5,0));
                    f.setTipo(TipoProgramacion.INGRESO); f.setMotivo(motivo); f.setMotivoExcepcionCandidato("Cobertura operativa programada"); fichas.add(f);
                }
                resultados.add(pool.submit(() -> {
                    SecurityContextHolder.getContext().setAuthentication(auth);
                    try { salida.await(10,TimeUnit.SECONDS); servicio.crearYEnviarLote(fichas); return "enviado"; }
                    catch (LoteIncompletoException e) { return e.resumen(); }
                    finally { SecurityContextHolder.clearContext(); }
                }));
            }
            var respuestas = List.of(resultados.get(0).get(30,TimeUnit.SECONDS),resultados.get(1).get(30,TimeUnit.SECONDS));
            int esperados = solapados ? 1 : 2;
            assertThat(respuestas.stream().filter("enviado"::equals).count()).isEqualTo(esperados);
            if (solapados) {
                assertThat(respuestas).anyMatch(r -> r.contains("No se puede programar en ese horario"));
            }
            assertThat(db.queryForObject("SELECT count(*) FROM programacion_extendido WHERE motivo=? AND estado='ENVIADA'",Long.class,motivo)).isEqualTo(2L * esperados);
            assertThat(db.queryForObject("SELECT count(distinct bloque_id) FROM programacion_extendido WHERE motivo=?",Long.class,motivo)).isEqualTo((long) esperados);
        } finally {
            db.update("DELETE FROM programacion_extendido WHERE motivo=?",motivo);
            db.update("DELETE FROM actualizacion_area WHERE id>? AND dia=? AND titulo='Propuesta enviada' AND area_id=? AND emisor_id IN (SELECT id FROM usuario WHERE username IN ('basculas','talentohumano'))",cursor,dia,personas.get(0).get("area_id"));
        }
    }
}
