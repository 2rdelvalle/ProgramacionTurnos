package com.mardique.programacion.web;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.ui.Model;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.time.LocalDateTime;
import com.mardique.programacion.service.*;
@Controller @RequiredArgsConstructor @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
public class GestionProgramacionController {
 private final GestionProgramacionService servicio;
 @GetMapping("/programaciones/{id}/gestionar") public String pantalla(@PathVariable Long id,Model m){m.addAttribute("p",servicio.obtener(id));m.addAttribute("candidatos",servicio.candidatos(id));return "programacion-gestion";}
 @PostMapping("/programaciones/{id}/gestionar") public String guardar(@PathVariable Long id,@RequestParam String accion,@RequestParam(required=false) LocalDateTime inicio,@RequestParam(required=false) LocalDateTime fin,@RequestParam String motivo,RedirectAttributes r){
  try{servicio.cambiar(id,accion,inicio,fin,motivo);r.addFlashAttribute("mensaje",accion.equals("retirar")?"Persona retirada del bloque y de las asignaciones de comida y transporte.":"Horario actualizado. Revise y vuelva a asignar comida y transporte; después notifique el cambio.");return "redirect:/programaciones";}
  catch(IllegalArgumentException|IllegalStateException|PropuestaIncompletaException e){r.addFlashAttribute("error",e.getMessage());return "redirect:/programaciones/"+id+"/gestionar";}
 }
 @PostMapping("/programaciones/{id}/agregar") public String agregar(@PathVariable Long id,@RequestParam Long colaborador,@RequestParam String motivo,@RequestParam(required=false) String excepcion,RedirectAttributes r){
  try{servicio.agregar(id,colaborador,motivo,excepcion);r.addFlashAttribute("mensaje","Persona añadida al bloque. Asigne sus servicios y notifíquela.");}
  catch(IllegalArgumentException|IllegalStateException|PropuestaIncompletaException e){r.addFlashAttribute("error",e.getMessage());}
  return "redirect:/programaciones/"+id+"/gestionar";
 }
 @PostMapping("/programaciones/{id}/avisar") public String avisar(@PathVariable Long id,RedirectAttributes r){try{servicio.notificar(id);r.addFlashAttribute("mensaje","Notificación en cola de envío.");}catch(IllegalArgumentException|IllegalStateException e){r.addFlashAttribute("error",e.getMessage());}return "redirect:/programaciones/dia";}
}
