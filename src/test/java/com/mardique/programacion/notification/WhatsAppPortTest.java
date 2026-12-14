package com.mardique.programacion.notification;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WhatsAppPortTest {
    @Test
    void exigeConexionYAcuseDelMismoMensaje() throws Exception {
        var respuesta = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", e -> {
            byte[] json = respuesta.get().getBytes(StandardCharsets.UTF_8);
            e.getResponseHeaders().set("Content-Type","application/json");
            e.sendResponseHeaders(200,json.length);
            try(var out=e.getResponseBody()){out.write(json);}
        });
        server.start();
        try {
            var client = new WhatsAppPort("http://127.0.0.1:"+server.getAddress().getPort(),"local","mardique");
            respuesta.set("{\"instance\":{\"state\":\"close\"}}");
            assertThrows(NotificacionSmsPort.SinConexion.class,client::verificarConexion);
            respuesta.set("{\"instance\":{\"state\":\"open\"}}");
            client.verificarConexion();
            respuesta.set("[{\"keyId\":\"otro\",\"status\":\"READ\"},{\"keyId\":\"uno\",\"status\":\"PENDING\"}]");
            assertFalse(client.envioConfirmado("uno"));
            respuesta.set("[{\"keyId\":\"uno\",\"status\":\"SERVER_ACK\"}]");
            assertTrue(client.envioConfirmado("uno"));
        } finally {server.stop(0);}
    }

    @Test
    void enviaElAvisoCompletoAlNumeroDeLaFicha() throws Exception {
        var request = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/message/sendText/mardique", exchange -> {
            request.set(exchange.getRequestHeaders().getFirst("apikey") + " " +
                    new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] json = "{\"key\":{\"id\":\"prueba\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type","application/json");
            exchange.sendResponseHeaders(201,json.length);
            try(var out=exchange.getResponseBody()){out.write(json);}
        });
        server.start();
        try {
            var client = new WhatsAppPort("http://127.0.0.1:"+server.getAddress().getPort(),"local","mardique");
            String cabecera = "*SOCIEDAD PORTUARIA MARDIQUE*";
            String motivo = cabecera + "\nTalento Humano | _Turno confirmado_\n" + "Mantenimiento ".repeat(40);
            assertEquals("prueba", client.enviar("3000000001",motivo));
            assertEquals(request.get().indexOf(cabecera), request.get().lastIndexOf(cabecera));
            assertTrue(request.get().contains(cabecera));
            assertFalse(request.get().contains("*Sociedad Portuaria Mardique*"));
            assertTrue(request.get().startsWith("local "));
            assertTrue(request.get().contains("573000000001"));
            assertTrue(request.get().contains("Mantenimiento ".repeat(40)));
        } finally {server.stop(0);}
    }
}
