package com.mardique.programacion.notification;

public interface NotificacionSmsPort {

	class SinConexion extends IllegalStateException {
        public SinConexion() { super("WhatsApp no está conectado en este momento. Vuelva a intentar cuando se restablezca la conexión."); }
    }
    class EnvioRechazado extends IllegalStateException {
        public EnvioRechazado() { super("WhatsApp rechazó el mensaje. Revise el número antes de reintentar."); }
    }
    void verificarConexion();
    boolean envioConfirmado(String id);

    String enviar(String celular, String mensaje);
}
