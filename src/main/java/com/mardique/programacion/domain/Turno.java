package com.mardique.programacion.domain;

import java.time.LocalTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Turno regular de trabajo. Se guarda como hora inicio / hora fin sin fecha, y
 * {@code horaFin} puede ser menor que {@code horaInicio} cuando el turno cruza
 * la medianoche. Para las programaciones, en cambio, siempre se usa fecha y
 * hora completas de inicio y fin.
 */
@Entity
@Table(name = "turno")
@Getter
@Setter
@NoArgsConstructor
public class Turno {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "codigo", nullable = false, length = 30, unique = true)
	private String codigo;

	@Column(name = "nombre", nullable = false, length = 80)
	private String nombre;

	@Column(name = "hora_inicio", nullable = false)
	private LocalTime horaInicio;

	@Column(name = "hora_fin", nullable = false)
	private LocalTime horaFin;

	/**
	 * Admite propuestas de hasta 12 horas en vez de las 8 habituales.
	 *
	 * <p>La duración máxima de una propuesta sale del turno de la persona: 8
	 * horas por defecto, y 12 para los turnos de jornada larga (el de noche de
	 * 19:00 a 07:00 o la mañana que se extiende hasta las 7 pm). Ponerlo en la
	 * persona obligaría a autorizar caso por caso lo que en realidad decide la
	 * jornada.
	 */
	@Column(name = "permite_doce_horas", nullable = false)
	private boolean permiteDoceHoras = false;

	@Column(name = "activo", nullable = false)
	private boolean activo = true;
}
