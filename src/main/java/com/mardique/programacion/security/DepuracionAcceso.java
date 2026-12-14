package com.mardique.programacion.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;

@Component
class DepuracionAcceso {
    private final JdbcTemplate db;
    private final int diasAuditoria;

    DepuracionAcceso(JdbcTemplate db, @Value("${app.seguridad.retencion-accesos-dias:90}") int diasAuditoria) {
        if (diasAuditoria < 1) throw new IllegalArgumentException("La retención debe ser al menos un día.");
        this.db = db;
        this.diasAuditoria = diasAuditoria;
    }

    @Scheduled(fixedDelayString = "PT1H")
    void depurar() {
        db.update("""
                delete from seguridad_intento i where ultima_actividad < now() - interval '1 day'
                and (bloqueo_hasta is null or bloqueo_hasta < now())
                and not exists (select 1 from usuario u where lower(u.username)=i.cuenta)
                """);
        db.update("delete from seguridad_acceso where fecha < now() - make_interval(days => ?)", diasAuditoria);
    }
}
