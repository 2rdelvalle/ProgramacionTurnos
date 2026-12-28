package com.mardique.programacion.web;

import java.util.*;
import com.mardique.programacion.domain.TipoUsuarioRol;
import com.mardique.programacion.service.UsuariosAdministracionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller @RequiredArgsConstructor @PreAuthorize("hasRole('ADMIN')")
public class UsuariosAdministracionController {
    private final UsuariosAdministracionService servicio;
    private final com.mardique.programacion.service.ConfiguracionNotificacionThService notificacionesTh;
    @GetMapping("/sistemas")
    public String administracion() {
        return "sistemas";
    }

    @GetMapping("/sistemas/usuarios")
    public String pantalla(@RequestParam(required=false) Long id,@RequestParam(required=false) String errorFoto,Model m) {
        if("tamano".equals(errorFoto))m.addAttribute("error","La foto supera el tamaño permitido. Seleccione una imagen PNG o JPG de máximo 10 MB.");
        m.addAttribute("usuarios",servicio.usuarios());m.addAttribute("areas",servicio.areas());
        m.addAttribute("rolesDisponibles",java.util.Arrays.stream(TipoUsuarioRol.values()).filter(r->r!=TipoUsuarioRol.AUDITOR && r!=TipoUsuarioRol.NOMINA).toList());
        m.addAttribute("seleccion",id==null?Map.of("username","","nombre_completo","","activo",true,"roles",List.of(),"areas",List.of()):servicio.detalle(id));
        m.addAttribute("idSeleccionado",id);
        m.addAttribute("telefonoTalentoHumano",notificacionesTh.telefono());
        return "sistemas-usuarios";
    }

    @PostMapping("/sistemas/notificaciones/telefono-th")
    public String guardarTelefonoTh(@RequestParam String celular,@RequestParam String motivo,RedirectAttributes r) {
        try {
            notificacionesTh.guardar(celular,motivo);
            r.addFlashAttribute("mensaje","Teléfono de Talento Humano guardado para las alertas de novedades.");
        } catch (IllegalArgumentException | IllegalStateException e) {
            r.addFlashAttribute("error",e.getMessage());
        }
        return "redirect:/sistemas/usuarios";
    }
    @PostMapping("/sistemas/usuarios")
    public String guardar(@RequestParam(required=false) Long id,@RequestParam String username,@RequestParam String nombreCompleto,
            @RequestParam(defaultValue="false") boolean activo,@RequestParam(required=false) List<TipoUsuarioRol> roles,
            @RequestParam(required=false) List<Long> areas,@RequestParam(required=false) String claveNueva,
            @RequestParam(required=false) String confirmacion,@RequestParam String motivo,RedirectAttributes r) {
        try {
            id=servicio.guardar(id,username,nombreCompleto,activo,roles,areas,claveNueva,confirmacion,motivo);
            r.addFlashAttribute("mensaje","Usuario actualizado. Los cambios quedaron auditados y sus sesiones anteriores deberán ingresar nuevamente.");
        } catch(IllegalArgumentException | IllegalStateException e) {r.addFlashAttribute("error",e.getMessage());}
        return "redirect:/sistemas/usuarios"+(id==null?"":"?id="+id);
    }

    @PostMapping("/sistemas/usuarios/{id}/clave")
    public String clave(@PathVariable Long id,@RequestParam String claveNueva,@RequestParam String confirmacion,@RequestParam String motivo,RedirectAttributes r) {
        try {servicio.clave(id,claveNueva,confirmacion,motivo);r.addFlashAttribute("mensaje","Contraseña actualizada. Las sesiones anteriores se cerrarán.");}
        catch(IllegalArgumentException|IllegalStateException e){r.addFlashAttribute("error",e.getMessage());}
        return "redirect:/sistemas/usuarios?id="+id;
    }
    @PostMapping("/sistemas/usuarios/{id}/retirar")
    public String retirar(@PathVariable Long id,@RequestParam(defaultValue="false") boolean eliminar,@RequestParam String motivo,RedirectAttributes r) {
        try {servicio.retirar(id,eliminar,motivo);r.addFlashAttribute("mensaje",eliminar?"Usuario eliminado del listado. Su historial se conserva.":"Usuario deshabilitado.");}
        catch(IllegalArgumentException|IllegalStateException e){r.addFlashAttribute("error",e.getMessage());return "redirect:/sistemas/usuarios?id="+id;}
        return "redirect:/sistemas/usuarios";
    }
}
