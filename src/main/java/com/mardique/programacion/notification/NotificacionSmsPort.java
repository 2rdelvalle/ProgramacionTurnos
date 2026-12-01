package com.mardique.programacion.notification;

public interface NotificacionSmsPort {

	default boolean usaWhatsApp() { return false; }

    String enviar(String celular, String mensaje);
}
