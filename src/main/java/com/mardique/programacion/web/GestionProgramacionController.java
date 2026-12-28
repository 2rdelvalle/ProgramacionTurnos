package com.mardique.programacion.web;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.ui.Model;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.time.LocalDateTime;
import com.mardique.programacion.service.*;
@Controller @RequiredArgsConstructor @PreAuthorize("hasAnyRole('COORD_OPERACIONES','COORD_AREA','TALENTO_HUMANO','ADMIN')")
public class GestionProgramacionController {
 private final GestionProgramacionService servicio;
 @GetMapping("/programaciones/{id}/gestionar")
 public String pantalla(@PathVariable Long id, Model modelo, jakarta.servlet.http.HttpServletRequest solicitud) {
  modelo.addAttribute("p", servicio.obtener(id));
  if (solicitud.isUserInRole("TALENTO_HUMANO") || solicitud.isUserInRole("ADMIN"))
   modelo.addAttribute("candidatos", servicio.candidatos(id));
  return "programacion-gestion";
 }
 @PostMapping("/programaciones/configurar-bloque")
 public String configurar(@RequestParam(required=false) java.util.List<String> seleccion, @RequestParam String accion,
     @RequestParam(required=false, defaultValue="completo") String campo, @RequestParam(required=false) Integer minutos, @RequestParam String motivo, @RequestParam String origen,
     @RequestParam(required=false) java.time.LocalDate dia, RedirectAttributes r) {
  try {
   int cantidad = servicio.cambiarBloque(seleccion, accion, campo, minutos, motivo);
   r.addFlashAttribute("mensaje", "Turnos actualizados: "+cantidad+". Revise las asignaciones de comida y transporte.");
  } catch (IllegalArgumentException | IllegalStateException | PropuestaIncompletaException | java.time.DateTimeException e) {
   r.addFlashAttribute("error", e.getMessage());
  }
  if (dia != null) r.addAttribute("dia",dia);
  return "dia".equals(origen) ? "redirect:/programaciones/dia" : "redirect:/programaciones";
 }
 @PostMapping("/programaciones/{id}/gestionar") public String guardar(@PathVariable Long id,@RequestParam String accion,@RequestParam(required=false) LocalDateTime inicio,@RequestParam(required=false) LocalDateTime fin,@RequestParam String motivo,RedirectAttributes r){
  try{servicio.cambiar(id,accion,inicio,fin,motivo);r.addFlashAttribute("mensaje",accion.equals("retirar")?"Persona retirada del bloque y de las asignaciones de comida y transporte.":"Horario actualizado. Revise y vuelva a asignar comida y transporte; el aviso al colaborador se gestiona automáticamente.");return "redirect:/programaciones";}
  catch(IllegalArgumentException|IllegalStateException|PropuestaIncompletaException e){r.addFlashAttribute("error",e.getMessage());return "redirect:/programaciones/"+id+"/gestionar";}
 }
 @PreAuthorize("hasAnyRole('COORD_OPERACIONES','COORD_AREA') and !hasAnyRole('TALENTO_HUMANO','ADMIN')")
 @PostMapping("/programaciones/{id}/avisar-th")
 public String avisarTh(@PathVariable Long id,@RequestParam(required=false) java.time.LocalDate dia,RedirectAttributes r) {
  try { servicio.notificarCambioATh(id); r.addFlashAttribute("mensaje","Aviso en cola para Talento Humano. Se enviará por WhatsApp en unos segundos."); }
  catch(IllegalArgumentException|IllegalStateException e) { r.addFlashAttribute("error",e.getMessage()); }
  return "redirect:/programaciones/dia"+(dia==null?"":"?dia="+dia);
 }
 @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
 @PostMapping("/programaciones/{id}/agregar") public String agregar(@PathVariable Long id,@RequestParam Long colaborador,@RequestParam String motivo,@RequestParam(required=false) String excepcion,RedirectAttributes r){
  try{servicio.agregar(id,colaborador,motivo,excepcion);r.addFlashAttribute("mensaje","Persona añadida al bloque. Asigne sus servicios y notifíquela.");}
  catch(IllegalArgumentException|IllegalStateException|PropuestaIncompletaException e){r.addFlashAttribute("error",e.getMessage());}
  return "redirect:/programaciones/"+id+"/gestionar";
 }
 @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
 @PostMapping("/programaciones/{id}/avisar") public String avisar(@PathVariable Long id,RedirectAttributes r){try{servicio.notificar(id);r.addFlashAttribute("mensaje","Notificación en cola de envío.");}catch(IllegalArgumentException|IllegalStateException e){r.addFlashAttribute("error",e.getMessage());}return "redirect:/programaciones/dia";}
}
