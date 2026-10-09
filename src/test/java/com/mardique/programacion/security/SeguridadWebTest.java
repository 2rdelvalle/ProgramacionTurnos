package com.mardique.programacion.security;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
// Spring Boot 4 movió las anotaciones de prueba de Web MVC a este paquete.
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Comprueba la cadena de filtros real: qué es público y qué exige sesión.
 *
 * <p>No prueba reglas de negocio, que están en los servicios, sino que el
 * formulario de acceso está disponible y que ninguna ruta se abre por olvido.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SeguridadWebTest {

	@Autowired
	private MockMvc mvc;

	@Test
	@DisplayName("El formulario de acceso es público y trae los campos de usuario y contraseña")
	void loginEsPublico() throws Exception {
		mvc.perform(get("/login")).andExpect(status().isOk())
				.andExpect(content().string(containsString("name=\"username\"")))
				.andExpect(content().string(containsString("name=\"password\"")));
	}

	@Test
	@DisplayName("La pantalla de inicio exige sesión y manda al acceso")
	void inicioExigeSesion() throws Exception {
		mvc.perform(get("/")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/login"));
	}

	@Test
	@DisplayName("Los estilos son públicos: si no, el login se vería sin CSS")
	void estilosSonPublicos() throws Exception {
		mvc.perform(get("/css/app.css")).andExpect(status().isOk());
	}

	@Test
	@DisplayName("Una pantalla de negocio inventada tampoco se abre sin sesión")
	void rutasDeNegocioExigenSesion() throws Exception {
		mvc.perform(get("/colaboradores")).andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/login"));
	}
}
