package com.mardique.programacion.config;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
class ComprobacionProduccionTest {
    private void verificar(String hash) {
        var db=mock(JdbcTemplate.class);
        when(db.queryForList("SELECT password_hash FROM usuario WHERE activo=true",String.class)).thenReturn(List.of(hash));
        new ComprobacionProduccion(db,new BCryptPasswordEncoder()).run(null);
    }
    @Test void bloqueaClaveDeDemostracion() {
        assertThatThrownBy(()->verificar(new BCryptPasswordEncoder().encode("basico"))).isInstanceOf(IllegalStateException.class).hasMessageContaining("Producción bloqueada");
    }
    @Test void bloqueaClaveSinHash() {
        assertThatThrownBy(()->verificar("texto-sin-cifrar")).isInstanceOf(IllegalStateException.class);
    }
    @Test void permiteHashValidoConClavePropia() {
        assertThatCode(()->verificar(new BCryptPasswordEncoder().encode("Frase exclusiva de verificación 2030!"))).doesNotThrowAnyException();
    }
}
