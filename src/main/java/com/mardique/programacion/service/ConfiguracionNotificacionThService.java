package com.mardique.programacion.service;

import java.util.Objects;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mardique.programacion.security.ActualUsuario;

import lombok.RequiredArgsConstructor;

/** Número único de Talento Humano para recibir novedades de turnos por WhatsApp. */
@Service
@RequiredArgsConstructor
public class ConfiguracionNotificacionThService {

	private final JdbcTemplate db;
	private final ActualUsuario usuario;

	@Transactional(readOnly = true)
	@PreAuthorize("hasAnyRole('ADMIN','TALENTO_HUMANO','COORD_OPERACIONES','COORD_AREA')")
	public String telefono() {
		return db.queryForObject("SELECT celular FROM configuracion_notificacion_th WHERE id=1", String.class);
	}

	@Transactional
	@PreAuthorize("hasRole('ADMIN')")
	public void guardar(String celular, String motivo) {
		String digitos = celular == null ? "" : celular.replaceAll("\\D", "");
		if (digitos.startsWith("57") && digitos.length() == 12) digitos = digitos.substring(2);
		if (!digitos.matches("3[0-9]{9}")) {
			throw new IllegalArgumentException("Ingrese un celular colombiano de 10 dígitos que empiece por 3.");
		}
		String comentario = TextoSeguro.motivo(motivo);
		String actor = Objects.requireNonNull(usuario.principal().getUsername());
		db.update("""
				UPDATE configuracion_notificacion_th
				   SET celular=?, actualizado_por=?, motivo=?, actualizado_en=localtimestamp
				 WHERE id=1
				""", digitos, actor, comentario);
		db.update("""
				INSERT INTO incidencia_operativa(entidad,entidad_id,evento,motivo,actor)
				VALUES('configuracion_notificacion_th',1,'CAMBIO DESTINATARIO WHATSAPP',?,?)
				""", comentario, actor);
	}
}
