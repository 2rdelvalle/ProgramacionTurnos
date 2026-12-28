package com.mardique.programacion.web;

import java.time.LocalDate;
import java.time.LocalTime;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.mardique.programacion.service.HorariosAlimentacionService;

@Controller
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class HorariosAlimentacionController {
    private final HorariosAlimentacionService servicio;

    @GetMapping("/sistemas/alimentacion")
    public String pantalla(@RequestParam(required = false) LocalDate dia, Model modelo) {
        modelo.addAttribute("dia", dia);
        modelo.addAttribute("horario", servicio.consultar());
        return "horarios-alimentacion";
    }

    @PostMapping("/sistemas/alimentacion")
    public String guardar(@RequestParam LocalTime merienda, @RequestParam LocalTime cena,
            @RequestParam(required = false) LocalTime cenaSecundaria,
            @RequestParam String motivo, @RequestParam(required = false) LocalDate dia, RedirectAttributes redireccion) {
        if (dia != null) redireccion.addAttribute("dia", dia);
        try {
            servicio.guardar(merienda, cena, cenaSecundaria, motivo);
            redireccion.addFlashAttribute("mensaje", "Horarios de alimentación actualizados. Las listas ya guardadas se conservan.");
        } catch (IllegalArgumentException e) {
            redireccion.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/sistemas/alimentacion";
    }
}
