package com.mardique.programacion.web;

import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.*;

@RestController
public class ActividadSesionController {
    @PostMapping("/sesion/actividad")
    public long actividad(HttpSession sesion) {
        return (Long) sesion.getAttribute("actividadHasta");
    }
}
