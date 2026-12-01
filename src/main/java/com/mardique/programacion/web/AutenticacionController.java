package com.mardique.programacion.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

/**
 * Acceso y cierre de sesión.
 *
 * <p>El resto de las pantallas está en {@link ConsultaController}. Esta clase
 * queda solo con el formulario de acceso porque su ruta la invoca Spring
 * Security directamente y no pasa por un controlador propio.
 */
@Controller
public class AutenticacionController {
	@GetMapping("/favicon.ico")
	public String favicon() { return "redirect:/images/Icon180.png?v=20261123d"; }

	@RequestMapping(value = "/403", method = {RequestMethod.GET, RequestMethod.POST})
	@org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.FORBIDDEN)
	public String accesoDenegado(jakarta.servlet.http.HttpServletRequest request, org.springframework.ui.Model modelo) {
		modelo.addAttribute("csrfVencido", Boolean.TRUE.equals(request.getAttribute("csrfVencido")));
		return "403";
	}

	@GetMapping("/login")
	public String login() {
		return "login";
	}
}

