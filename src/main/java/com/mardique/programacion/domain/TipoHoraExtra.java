package com.mardique.programacion.domain;

/**
 * Tipos de hora extra. El <strong>recargo porcentual de cada tipo NO vive
 * aquí</strong>: se lee de la tabla {@code parametro_laboral} usando
 * {@link #claveParametro()}, de modo que los valores legales los define y
 * valida Talento Humano / Jurídica.
 *
 * <p>Si en el futuro TH necesita agregar un tipo nuevo sin tocar el código,
 * la alternativa es convertir esto en una tabla catálogo (migración
 * {@code V2}) y dejar el enum solo como respaldo.
 */
public enum TipoHoraExtra {

	EXTRA_DIURNA("RECARGO_EXTRA_DIURNA"),
	EXTRA_NOCTURNA("RECARGO_EXTRA_NOCTURNA"),
	EXTRA_DOMINICAL_DIURNA("RECARGO_EXTRA_DOMINICAL_DIURNA"),
	EXTRA_DOMINICAL_NOCTURNA("RECARGO_EXTRA_DOMINICAL_NOCTURNA");

	private final String claveParametro;

	TipoHoraExtra(String claveParametro) {
		this.claveParametro = claveParametro;
	}

	/**
	 * @return clave de {@code parametro_laboral} que contiene el recargo vigente
	 *         de este tipo de hora.
	 */
	public String claveParametro() {
		return claveParametro;
	}
}
