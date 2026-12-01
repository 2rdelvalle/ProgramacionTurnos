package com.mardique.programacion.security;

import java.io.IOException;
import java.util.Enumeration;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

/** Materializa el token y su sesión antes de que el HTML comprometa la respuesta. */
public class CsrfTempranoFilter extends OncePerRequestFilter {

	@Override
	protected void doFilterInternal(HttpServletRequest peticion, HttpServletResponse respuesta, FilterChain cadena)
			throws ServletException, IOException {
		Enumeration<String> nombres = peticion.getAttributeNames();
		while (nombres.hasMoreElements()) {
			Object atributo = peticion.getAttribute(nombres.nextElement());
			if (atributo instanceof CsrfToken token) {
				// getToken() materializa: genera y guarda el token de sesión si no existe.
				token.getToken();
				break;
			}
		}
		cadena.doFilter(peticion, respuesta);
	}
}
