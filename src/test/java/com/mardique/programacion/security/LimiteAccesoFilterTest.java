package com.mardique.programacion.security;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;
class LimiteAccesoFilterTest {
    @Test void limitaPorDireccionYSeRecuperaSinBloquearOtras() {
        var filtro=new LimiteAccesoFilter();
        for(int i=0;i<20;i++)assertThat(filtro.admitir("a",1000+i)).isTrue();
        assertThat(filtro.admitir("a",2000)).isFalse();
        assertThat(filtro.admitir("b",2000)).isTrue();
        assertThat(filtro.admitir("a",61000)).isTrue();
    }
}
