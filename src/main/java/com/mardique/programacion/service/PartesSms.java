package com.mardique.programacion.service;

import java.util.ArrayList;
import java.util.List;

final class PartesSms {
    private PartesSms() {}

    static List<String> dividir(String texto) {
        // Este subconjunto usa un septeto por carácter. Para el resto reservamos
        // unidades UTF-16, incluso para signos y letras acentuadas.
        boolean simple = texto.matches("[A-Za-z0-9 .,;:()/!?+%&=\\-\\r\\n]*");
        int limite = simple ? 160 : 70;
        if (texto.length() <= limite) return List.of(texto);
        int digitos = Integer.toString(texto.length()).length();
        int capacidad = limite - (2 * digitos + 4);
        List<String> partes = new ArrayList<>();
        for (int inicio = 0; inicio < texto.length();) {
            int fin = Math.min(inicio + capacidad, texto.length());
            if (fin < texto.length()) {
                if (Character.isHighSurrogate(texto.charAt(fin - 1))) fin--;
                int espacio = texto.lastIndexOf(' ', fin - 1);
                if (espacio > inicio) fin = espacio + 1;
            }
            partes.add(texto.substring(inicio, fin));
            inicio = fin;
        }
        for (int i = 0; i < partes.size(); i++) {
            partes.set(i, "(" + (i + 1) + "/" + partes.size() + ") " + partes.get(i));
        }
        return partes;
    }
}
