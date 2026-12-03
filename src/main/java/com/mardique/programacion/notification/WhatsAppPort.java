package com.mardique.programacion.notification;

import java.time.Duration;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
@Profile("whatsapp")
public class WhatsAppPort implements NotificacionSmsPort {
    private final RestClient client;
    private final String instancia;

    public WhatsAppPort(@Value("${EVOLUTION_URL:http://127.0.0.1:8085}") String url,
            @Value("${EVOLUTION_KEY}") String clave, @Value("${EVOLUTION_INSTANCE:mardique}") String instancia) {
        if (clave.isBlank() || !instancia.matches("[A-Za-z0-9_-]+"))
            throw new IllegalArgumentException("Revise la clave y la instancia de Evolution.");
        this.instancia = instancia;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(15));
        client = RestClient.builder().baseUrl(url).requestFactory(factory).defaultHeader("apikey", clave).build();
    }

    @Override
    public boolean usaWhatsApp() { return true; }

    record Mensaje(String id) {}
    record Respuesta(Mensaje key) {}

    @Override
    public String enviar(String celular, String mensaje) {
        if (celular == null || !celular.matches("3[0-9]{9}")) throw new IllegalArgumentException("Celular inválido.");
        String texto = mensaje.startsWith("*SOCIEDAD PORTUARIA MARDIQUE*") ? mensaje
                : "*Sociedad Portuaria Mardique*\nTalento Humano\n\n" + mensaje;
        var respuesta = client.post().uri("/message/sendText/{instance}", instancia)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("number", "57" + celular, "text", texto))
                .retrieve().body(Respuesta.class);
        if (respuesta == null || respuesta.key() == null || respuesta.key().id() == null || respuesta.key().id().isBlank())
            throw new IllegalStateException("Evolution no confirmó la aceptación del aviso.");
        return respuesta.key().id();
    }
}
