package com.mardique.programacion.web;
import java.time.LocalTime;import lombok.RequiredArgsConstructor;import org.springframework.stereotype.Controller;import org.springframework.security.access.prepost.PreAuthorize;import org.springframework.web.bind.annotation.*;import org.springframework.ui.Model;import org.springframework.web.servlet.mvc.support.RedirectAttributes;import com.mardique.programacion.service.HorariosAlimentacionService;
@Controller @RequiredArgsConstructor @PreAuthorize("hasRole('ADMIN')")
public class HorariosAlimentacionController {
 private final HorariosAlimentacionService servicio;
 @GetMapping("/sistemas/alimentacion") public String pantalla(Model m){m.addAttribute("horario",servicio.consultar());return "horarios-alimentacion";}
 @PostMapping("/sistemas/alimentacion") public String guardar(@RequestParam LocalTime merienda,@RequestParam LocalTime cena,@RequestParam String motivo,RedirectAttributes r){try{servicio.guardar(merienda,cena,motivo);r.addFlashAttribute("mensaje","Horarios de alimentación actualizados. Las listas ya guardadas se conservan.");}catch(IllegalArgumentException e){r.addFlashAttribute("error",e.getMessage());}return "redirect:/sistemas/alimentacion";}
}
