package com.mardique.programacion.service;

public final class TextoSeguro {
    private TextoSeguro() {}
    public static String motivo(String texto) {
        if (texto == null || texto.trim().length() < 5 || texto.trim().length() > 500
                || texto.matches("(?s).*[<>].*")
                || texto.codePoints().anyMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\r' && c != '\t')) {
            throw new IllegalArgumentException("Escriba un motivo de 5 a 500 caracteres, sin etiquetas ni caracteres de control.");
        }
        return texto.trim();
    }
}
