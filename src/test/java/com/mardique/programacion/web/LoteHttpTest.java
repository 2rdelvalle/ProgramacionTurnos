package com.mardique.programacion.web;

import static org.assertj.core.api.Assertions.assertThat;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.web.bind.annotation.*;

/** Petición real al Tomcat de pruebas, sin abrir navegador ni guardar propuestas ficticias. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties={"app.datosDemostracion=false","app.inicializador.habilitado=false"})
@Import(LoteHttpTest.Eco.class)
class LoteHttpTest {
    @LocalServerPort int puerto;
    @RestController
    static class Eco {
        @PostMapping("/__prueba/lote")
        String comprobar(@ModelAttribute FormularioProgramacionLote formulario) {
            return formulario.getExtendidos().size()+":"+formulario.getExtendidos().get(99).getMotivo();
        }
    }
    @Test
    void cienFichasLleganCompletasPorHttp() throws Exception {
        var cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);
        var cliente=HttpClient.newBuilder().cookieHandler(cookies).build();
        String base="http://localhost:"+puerto;
        String html=cliente.send(HttpRequest.newBuilder(URI.create(base+"/login")).GET().build(),HttpResponse.BodyHandlers.ofString()).body();
        var matcher=Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(html);
        assertThat(matcher.find()).isTrue();
        String token=matcher.group(1);
        var login=cliente.send(HttpRequest.newBuilder(URI.create(base+"/login"))
            .header("Content-Type","application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString("username=talentohumano&password=basico&_csrf="+encode(token))).build(),HttpResponse.BodyHandlers.ofString());
        assertThat(login.statusCode()).isEqualTo(302);
        String formulario=cliente.send(HttpRequest.newBuilder(URI.create(base+"/programaciones/nueva")).GET().build(),HttpResponse.BodyHandlers.ofString()).body();
        matcher=Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(formulario);
        assertThat(matcher.find()).isTrue();
        StringBuilder cuerpo=new StringBuilder("_csrf="+encode(matcher.group(1)));
        for(int i=0;i<100;i++) {
            String prefijo="extendidos["+i+"].";
            for(String[] campo:new String[][]{{"areaId","1"},{"colaboradorId",String.valueOf(i+1)},{"tipo","DOMINGO"},
                {"fecha","2035-01-07"},{"horaInicio","07:00"},{"horaFin","19:00"},{"fechaFin","2035-01-07"},
                {"motivo","Propuesta de domingo "+i},{"motivoExcepcionCandidato","Nivelación autorizada"},
                {"esEmergencia","false"},{"horarioRotativo","false"},{"referenciaEvento",""}})
                cuerpo.append('&').append(encode(prefijo+campo[0])).append('=').append(encode(campo[1]));
        }
        var respuesta=cliente.send(HttpRequest.newBuilder(URI.create(base+"/__prueba/lote"))
            .header("Content-Type","application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(cuerpo.toString())).build(),HttpResponse.BodyHandlers.ofString());
        assertThat(respuesta.statusCode()).isEqualTo(200);
        assertThat(respuesta.body()).isEqualTo("100:Propuesta de domingo 99");
    }
    @Test
    void entrarSalirYEntrarPorHttpConCookiesYHtmlExtenso() throws Exception {
        var cliente=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
        String base="http://localhost:"+puerto;
        for(int i=0;i<3;i++) {
            var acceso=cliente.send(HttpRequest.newBuilder(URI.create(base+"/login")).GET().build(),HttpResponse.BodyHandlers.ofString());
            assertThat(acceso.statusCode()).isEqualTo(200);
            var login=cliente.send(HttpRequest.newBuilder(URI.create(base+"/login"))
                .header("Content-Type","application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("username=talentohumano&password=basico&_csrf="+encode(extraerToken(acceso.body())))).build(),HttpResponse.BodyHandlers.ofString());
            assertThat(login.statusCode()).isEqualTo(302);
            var pagina=cliente.send(HttpRequest.newBuilder(URI.create(base+"/colaboradores")).GET().build(),HttpResponse.BodyHandlers.ofString());
            assertThat(pagina.statusCode()).isEqualTo(200);
            assertThat(pagina.body().length()).isGreaterThan(8192);
            var salida=cliente.send(HttpRequest.newBuilder(URI.create(base+"/logout"))
                .header("Content-Type","application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("_csrf="+encode(extraerToken(pagina.body())))).build(),HttpResponse.BodyHandlers.ofString());
            assertThat(salida.statusCode()).isEqualTo(302);
            assertThat(salida.headers().firstValue("location")).contains("/login?salir");
        }
    }
    private static String extraerToken(String html) {
        var matcher=Pattern.compile("name=\"_csrf\"[^>]*value=\"([^\"]+)\"").matcher(html);
        assertThat(matcher.find()).isTrue();return matcher.group(1);
    }
    private static String encode(String texto) {return URLEncoder.encode(texto,StandardCharsets.UTF_8);}
}
