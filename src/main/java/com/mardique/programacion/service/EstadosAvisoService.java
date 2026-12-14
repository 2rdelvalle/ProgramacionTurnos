package com.mardique.programacion.service;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class EstadosAvisoService {
    private final NamedParameterJdbcTemplate db;
    private final AlcanceAreaService alcance;

    public Map<String,String> consultar(Collection<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        Map<String,String> estados = new HashMap<>();
        db.query("""
            SELECT p.id, p.area_id, aviso.estado FROM programacion_extendido p
            JOIN LATERAL (SELECT s.estado FROM notificacion_sms s
                WHERE s.envio_whatsapp AND s.programacion_id=p.id ORDER BY s.id DESC LIMIT 1) aviso ON true
            WHERE p.id IN (:ids) AND p.estado NOT IN ('CANCELADA','RECHAZADA')
            """, Map.of("ids",ids), rs -> {
                if (alcance.puedeVer(rs.getLong("area_id"))) {
                    estados.put(Long.toString(rs.getLong("id")),rs.getString("estado"));
                }
            });
        return estados;
    }
}
