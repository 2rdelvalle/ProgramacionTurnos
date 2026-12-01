package com.mardique.programacion.web;

import com.mardique.programacion.service.ClaveService;
import jakarta.servlet.http.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.core.context.SecurityContextHolder;

@Controller @RequiredArgsConstructor
@org.springframework.security.access.prepost.PreAuthorize("hasRole('ADMIN')")
public class CuentaController {
    private final ClaveService claves;
    @GetMapping("/cuenta/clave") public String pantalla() {return "cuenta-clave";}
    @PostMapping("/cuenta/clave")
    public String cambiar(@RequestParam String claveActual,@RequestParam String claveNueva,@RequestParam String confirmacion,
            HttpServletRequest request,HttpServletResponse response,RedirectAttributes flash) {
        try {claves.cambiar(claveActual,claveNueva,confirmacion);}
        catch(IllegalArgumentException e) {flash.addFlashAttribute("error",e.getMessage());return "redirect:/cuenta/clave";}
        new SecurityContextLogoutHandler().logout(request,response,SecurityContextHolder.getContext().getAuthentication());
        return "redirect:/login?clave";
    }
}
