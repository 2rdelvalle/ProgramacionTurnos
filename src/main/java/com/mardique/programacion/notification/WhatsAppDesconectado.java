package com.mardique.programacion.notification;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!whatsapp")
public class WhatsAppDesconectado implements NotificacionSmsPort {
    public void verificarConexion() { throw new SinConexion(); }
    public String enviar(String celular, String mensaje) { throw new SinConexion(); }
    public boolean envioConfirmado(String id) { throw new SinConexion(); }
}
