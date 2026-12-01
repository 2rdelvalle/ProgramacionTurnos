package com.mardique.programacion.web;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.test.web.servlet.MvcResult;
import com.mardique.programacion.repository.ProgramacionExtendidoRepository;

final class ProgramacionesDePrueba {
    private ProgramacionesDePrueba() {}

    static List<Long> enviadas(MvcResult envio, ProgramacionExtendidoRepository repositorio) {
        org.assertj.core.api.Assertions.assertThat(envio.getResponse().getRedirectedUrl()).isEqualTo("/programaciones");
        var parametros = envio.getRequest();
        var ids = new ArrayList<Long>();
        for (int i = 0; parametros.getParameter("extendidos[" + i + "].colaboradorId") != null; i++) {
            String campo = "extendidos[" + i + "].";
            Long persona = Long.valueOf(parametros.getParameter(campo + "colaboradorId"));
            LocalDate fecha = LocalDate.parse(parametros.getParameter(campo + "fecha"));
            String motivo = parametros.getParameter(campo + "motivo");
            var propuestas = repositorio.findByColaboradorIdOrderByInicioProgramadoDesc(persona).stream()
                    .filter(p -> fecha.equals(p.getInicioProgramado().toLocalDate()) && motivo.equals(p.getMotivo()))
                    .toList();
            org.assertj.core.api.Assertions.assertThat(propuestas).hasSize(1);
            ids.add(propuestas.getFirst().getId());
        }
        org.assertj.core.api.Assertions.assertThat(ids).isNotEmpty();
        return ids;
    }
}
