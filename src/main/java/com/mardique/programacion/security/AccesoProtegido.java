package com.mardique.programacion.security;

import java.time.Instant;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.security.authentication.*;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;

/** Serializa las comprobaciones de una cuenta incluso desde distintas instancias. */
final class AccesoProtegido implements AuthenticationManager {
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final DaoAuthenticationProvider proveedor;

    AccesoProtegido(JdbcTemplate db, DaoAuthenticationProvider proveedor, PlatformTransactionManager transacciones) {
        this.db = db;
        this.proveedor = proveedor;
        tx = new TransactionTemplate(transacciones);
    }

    static final class Rechazo extends BadCredentialsException {
        final int restantes;
        final long hasta;
        Rechazo(int restantes, long hasta) {
            super("Acceso rechazado");
            this.restantes = restantes;
            this.hasta = hasta;
        }
    }

    @Override public Authentication authenticate(Authentication solicitud) {
        String cuenta = solicitud.getName().trim().toLowerCase(Locale.ROOT);
        if (cuenta.length() > 60) throw new BadCredentialsException("Usuario inválido");
        // La fila bloqueada y la auditoría se confirman antes de responder al navegador.
        record Resultado(Authentication acceso, Rechazo rechazo) {}
        var resultado = tx.execute(status -> {
            boolean existe = Boolean.TRUE.equals(db.queryForObject(
                    "select exists(select 1 from usuario where lower(username)=?)", Boolean.class, cuenta));
            // El prefijo contiene un carácter no admitido en los nombres de usuario.
            // Así las cuentas reales nunca comparten el bloqueo de un intento desconocido.
            String contador = existe ? cuenta : "!ausente-" + Math.floorMod(cuenta.hashCode(), 4096);
            db.update("insert into seguridad_intento(cuenta) values (?) on conflict do nothing", contador);
            var fila = db.queryForMap("select fallos,bloqueo_hasta from seguridad_intento where cuenta=? for update", contador);
            var fecha = (java.sql.Timestamp) fila.get("bloqueo_hasta");
            Instant ahora = db.queryForObject("select clock_timestamp()", java.sql.Timestamp.class).toInstant();
            if (fecha != null && fecha.toInstant().isAfter(ahora)) {
                registrar(cuenta, "BLOQUEO_VIGENTE");
                return new Resultado(null, new Rechazo(0, fecha.getTime()));
            }
            try {
                var acceso = proveedor.authenticate(solicitud);
                if (acceso instanceof org.springframework.security.core.CredentialsContainer sensible) sensible.eraseCredentials();
                db.update("update seguridad_intento set ultima_actividad=clock_timestamp(), fallos=0, bloqueo_hasta=null where cuenta=?", contador);
                registrar(cuenta, "INGRESO");
                return new Resultado(acceso, null);
            } catch (BadCredentialsException | AccountStatusException e) {
                int fallos = fecha == null ? ((Number) fila.get("fallos")).intValue() + 1 : 1;
                var hasta = fallos >= 3 ? db.queryForObject("select clock_timestamp() + interval '1 minute'", java.sql.Timestamp.class) : null;
                db.update("update seguridad_intento set ultima_actividad=clock_timestamp(), fallos=?, bloqueo_hasta=? where cuenta=?", fallos, hasta, contador);
                registrar(cuenta, hasta == null ? "CLAVE_RECHAZADA" : "BLOQUEO_INICIADO");
                return new Resultado(null, new Rechazo(3-fallos, hasta == null ? 0 : hasta.getTime()));
            }
        });
        if (resultado.rechazo() != null) throw resultado.rechazo();
        return resultado.acceso();
    }

    private void registrar(String cuenta, String resultado) {
        db.update("insert into seguridad_acceso(cuenta,resultado) values (?,?)", cuenta, resultado);
    }
}
