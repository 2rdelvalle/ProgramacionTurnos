package com.mardique.programacion.config;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import lombok.RequiredArgsConstructor;

/** Impide publicar con las claves compartidas de demostración. */
@Component @Profile("prod") @RequiredArgsConstructor
public class ComprobacionProduccion implements ApplicationRunner {
    private final JdbcTemplate db;
    private final PasswordEncoder encoder;
    @Override public void run(ApplicationArguments args) {
        for(String hash:db.queryForList("SELECT password_hash FROM usuario WHERE activo=true",String.class)) {
            if(!hash.matches("^\\$2[aby]\\$\\d{2}\\$.{53}$") || java.util.List.of("basico","admin","admin123","123456","password").stream().anyMatch(p -> encoder.matches(p,hash)))
                throw new IllegalStateException("Producción bloqueada: hay cuentas activas con claves de demostración o hashes no válidos. Cambie sus contraseñas antes de activar el perfil prod.");
        }
    }
}
