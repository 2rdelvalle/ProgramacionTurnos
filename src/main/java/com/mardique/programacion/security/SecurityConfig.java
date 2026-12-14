package com.mardique.programacion.security;

import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

	private static final Logger log = LoggerFactory.getLogger(SecurityConfig.class);

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	public SecurityFilterChain filtroDeSeguridad(HttpSecurity http, org.springframework.jdbc.core.JdbcTemplate db,
			@org.springframework.beans.factory.annotation.Value("${app.seguridad.intentos-por-minuto:20}") int intentos, org.springframework.security.core.userdetails.UserDetailsService usuarios, PasswordEncoder encoder, org.springframework.transaction.PlatformTransactionManager transacciones, @org.springframework.beans.factory.annotation.Value("${app.seguridad.inactividad:1m}") java.time.Duration plazo) throws Exception {

		// Token ligado a la sesión y enmascarado en los formularios.
		var proveedor = new org.springframework.security.authentication.dao.DaoAuthenticationProvider(usuarios);
        proveedor.setPasswordEncoder(encoder);
        var inactividad = new InactividadFilter(plazo);
        XorCsrfTokenRequestAttributeHandler csrfHandler = new XorCsrfTokenRequestAttributeHandler();

		http
				.authenticationManager(new AccesoProtegido(db, proveedor, transacciones))
                .authorizeHttpRequests(pedidos -> pedidos
						.dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR, jakarta.servlet.DispatcherType.FORWARD).permitAll()
						.requestMatchers("/actuator/**", "/cuenta/clave", "/incidencias", "/catalogos/**").hasRole("ADMIN")
						.requestMatchers("/login", "/css/**", "/js/**", "/vendor/**", "/images/**",
								"/favicon.ico", "/error", "/403")
						.permitAll()
						.anyRequest().authenticated())

			.csrf(csrf -> csrf
					.csrfTokenRepository(new HttpSessionCsrfTokenRepository())
					.csrfTokenRequestHandler(csrfHandler))

			// Crear el token y la sesión antes de escribir HTML extenso.
			.addFilterAfter(new CsrfTempranoFilter(), CsrfFilter.class)
			.addFilterBefore(new LimiteAccesoFilter(intentos), org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter.class)
			.addFilterBefore(new EstadoCuentaFilter(db), org.springframework.security.web.access.intercept.AuthorizationFilter.class)
			.addFilterBefore(inactividad, EstadoCuentaFilter.class)
            .requestCache(cache -> cache.requestCache(new org.springframework.security.web.savedrequest.NullRequestCache()))
			.headers(headers -> headers
				.contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; font-src 'self'; connect-src 'self'; object-src 'none'; base-uri 'self'; frame-ancestors 'none'; form-action 'self'"))
				.referrerPolicy(ref -> ref.policy(org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.SAME_ORIGIN))
				.permissionsPolicy(p -> p.policy("camera=(), microphone=(), geolocation=()")))

				.formLogin(acceso -> acceso
						.loginPage("/login")
						.successHandler((req,res,auth) -> {
                            var session=req.getSession();
                            session.removeAttribute("loginRestantes");
                            session.removeAttribute("loginHasta");
                            inactividad.iniciar(session);
                            res.sendRedirect(req.getContextPath()+"/");
                        })
                        .failureHandler((req,res,error) -> {
                            var session=req.getSession();
                            session.removeAttribute("loginRestantes");
                            session.removeAttribute("loginHasta");
                            if (error instanceof AccesoProtegido.Rechazo rechazo) {
                                session.setAttribute("loginRestantes", rechazo.restantes);
                                session.setAttribute("loginHasta", rechazo.hasta);
                            }
                            res.sendRedirect(req.getContextPath()+"/login?error");
                        })
						.permitAll())

				.logout(salida -> salida
						.logoutUrl("/logout")
						.logoutSuccessHandler((req, res, auth) -> {
							res.setStatus(HttpServletResponse.SC_FOUND);
							res.setHeader("Location", req.getContextPath() + "/login?salir");
						})
						.invalidateHttpSession(true)
						.clearAuthentication(true)
						.deleteCookies("JSESSIONID", "XSRF-TOKEN")
						.permitAll())

				// Mismo forward a /403 que accessDeniedPage, pero con el motivo
			// en el log: si vuelve a aparecer un 403, ahí está el método, la
			// ruta y la causa (permiso faltante o token CSRF inválido).
			.exceptionHandling(errores -> errores.accessDeniedHandler((peticion, respuesta, excepcion) -> {
				if (excepcion instanceof org.springframework.security.web.csrf.CsrfException) {
					var sesionActual=org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
					if (peticion.getRequestURI().equals(peticion.getContextPath()+"/login") || sesionActual == null
							|| !(sesionActual.getPrincipal() instanceof UsuarioPrincipal)) {
						respuesta.setStatus(303);
						respuesta.setHeader("Location",peticion.getContextPath()+"/login?expirado");
						return;
					}
					peticion.setAttribute("csrfVencido",true);
				}
				respuesta.setStatus(HttpServletResponse.SC_FORBIDDEN);
				log.warn("Acceso denegado: {} {} — {}", peticion.getMethod(), peticion.getRequestURI(),
						excepcion.getClass().getSimpleName());
				peticion.getRequestDispatcher("/403").forward(peticion, respuesta);
			}));

		return http.build();
	}
}
