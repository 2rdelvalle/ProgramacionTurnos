package com.mardique.programacion.service.dto;

import java.util.List;

import com.mardique.programacion.web.FormularioProgramacion;

/**
 * Fichas listas para repintar el formulario de propuesta, con la nota de lo
 * que se cortó.
 *
 * <p>Los atajos "día completo", "repetir día" y la selección masiva arman
 * varias fichas de una vez, y el lote está limitado a cien. Cuando el origen
 * da más, se guardan las cien primeras y la nota dice cuántas se dejaron
 * fuera: sin eso, el coordinador vería un formulario que no coincide con lo
 * que pidió y no sabría por qué.
 *
 * @param fichas fichas a precargar, nunca más de {@value #LIMITE}.
 * @param nota   aviso de truncamiento, o {@code null} cuando no se cortó nada.
 */
public record FichasPreparadas(List<FormularioProgramacion> fichas, String nota) {

	/** Tope del lote: el mismo que valida el formulario. */
	public static final int LIMITE = 100;

	/**
	 * Acorta a las {@value #LIMITE} primeras y redacta la nota si algo quedó
	 * fuera.
	 *
	 * @param total cuántas fichas habría sin el tope.
	 */
	public static FichasPreparadas conTope(List<FormularioProgramacion> fichas, int total) {
		if (total <= LIMITE) {
			return new FichasPreparadas(fichas, null);
		}
		String nota = "El lote admite máximo " + LIMITE + " fichas: se prepararon " + LIMITE + " de " + total
				+ ". Quite las que no vaya a usar y vuelva a preparar para traer las demás.";
		return new FichasPreparadas(fichas, nota);
	}
}
