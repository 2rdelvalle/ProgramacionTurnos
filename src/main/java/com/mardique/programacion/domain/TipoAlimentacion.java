package com.mardique.programacion.domain;

/**
 * Tipo de alimento que recibe una persona extendida.
 *
 * <p>La clasificación no la elige el usuario: sale de las horas del programa.
 * La merienda es para quien termina a las 19:00 en punto. La cena corresponde
 * a quienes entran a una de las horas de cena configuradas por Sistemas.
 */
public enum TipoAlimentacion {

	MERIENDA,

	CENA
}
