package com.mardique.programacion.web;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.mardique.programacion.security.Autoridades;
import com.mardique.programacion.service.NivelacionService;
import com.mardique.programacion.service.dto.NivelacionFilaDto;

/**
 * La pantalla de nivelación: el supuesto sueldo de cada colaborador con sus
 * horas extra de la quincena, y la misma tabla en Excel.
 *
 * <p>No es nómina: no paga ni cierra periodos. Es la vista con la que Talento
 * Humano mira cuánto extra se trabajó y a quién conviene nivelar. Por eso
 * comparte el filtro de roles con el dato de salario: quien no puede ver un
 * sueldo tampoco puede ver esta pantalla.
 */
@Controller
public class NivelacionController {

	private static final MediaType XLSX = MediaType
			.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

	private final NivelacionService nivelacion;

	public NivelacionController(NivelacionService nivelacion) {
		this.nivelacion = nivelacion;
	}

	/**
	 * La tabla de la quincena elegida.
	 *
	 * <p>Sin parámetros se abre en la quincena de hoy: la pantalla nunca está
	 * vacía por falta de filtro. Un mes mal escrito cae también en el de hoy:
	 * el error de una URL escrita a mano no debe romper la consulta.
	 */
	@PreAuthorize(Autoridades.EXPRESION_VER_SALARIO)
	@GetMapping("/horas-extra/nivelacion")
	public String nivelacion(@RequestParam(required = false) String mes,
			@RequestParam(required = false) Integer quincena, Model modelo) {
		YearMonth periodo = periodoDe(mes);
		int enCurso = LocalDate.now().getDayOfMonth() <= 15 ? 1 : 2;
		int elegida = quincena != null && (quincena == 1 || quincena == 2) ? quincena : enCurso;

		List<NivelacionFilaDto> filas = nivelacion.listar(periodo, elegida);
		NivelacionService.Quincena rango = nivelacion.periodoDe(periodo, elegida);

		modelo.addAttribute("periodo", periodo);
		modelo.addAttribute("quincena", elegida);
		modelo.addAttribute("etiqueta", rango.etiqueta());
		modelo.addAttribute("filas", filas);
		modelo.addAttribute("aviso", avisoDeVacio(filas, periodo, elegida, rango.etiqueta()));
		return "horas-extra-nivelacion";
	}

	/**
	 * Qué leer cuando la tabla sale vacía.
	 *
	 * <p>Son dos causas distintas y confunden igual: o las horas están en la
	 * otra quincena del mismo mes (bastaba con cambiar el filtro), o todavía no
	 * se ha confirmado ninguna hora ejecutada y hay que ir a la pantalla de
	 * ejecución.
	 */
	private String avisoDeVacio(List<NivelacionFilaDto> filas, YearMonth periodo, int elegida, String etiqueta) {
		if (!filas.isEmpty()) {
			return null;
		}
		int otra = elegida == 1 ? 2 : 1;
		if (!nivelacion.listar(periodo, otra).isEmpty()) {
			String otraEtiqueta = nivelacion.periodoDe(periodo, otra).etiqueta();
			return "No hay horas confirmadas en la " + etiqueta + ", pero sí las hay en la " + otraEtiqueta
					+ ". Cambia la quincena en el filtro de arriba para verlas.";
		}
		return "Aún no se han confirmado horas ejecutadas en la " + etiqueta
				+ ". Ve a Horas extra → Ejecución y confirma las horas de los turnos notificados; "
				+ "ahí aparecerá esta tabla.";
	}

	/**
	 * La misma tabla como libro Excel.
	 *
	 * <p>La descarga va con los filtros puestos en la pantalla: el nombre del
	 * archivo lleva el periodo para que no se pierda cuándo se sacó.
	 */
	@PreAuthorize(Autoridades.EXPRESION_VER_SALARIO)
	@GetMapping("/horas-extra/nivelacion/exportar")
	public ResponseEntity<byte[]> exportar(@RequestParam(required = false) String mes,
			@RequestParam(required = false) Integer quincena) {
		YearMonth periodo = periodoDe(mes);
		int elegida = quincena != null && quincena == 2 ? 2 : 1;
		byte[] contenido = nivelacion.exportar(periodo, elegida);
		String nombre = "nivelacion-" + periodo + "-q" + elegida + ".xlsx";
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + nombre + "\"")
				.contentType(XLSX)
				.body(contenido);
	}

	private static YearMonth periodoDe(String mes) {
		if (mes == null || mes.isBlank()) {
			return YearMonth.now();
		}
		try {
			return YearMonth.parse(mes);
		} catch (DateTimeParseException excepcion) {
			return YearMonth.now();
		}
	}
}
