package com.mardique.programacion.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mardique.programacion.domain.Area;
import com.mardique.programacion.domain.Colaborador;
import com.mardique.programacion.repository.AreaRepository;
import com.mardique.programacion.repository.ColaboradorRepository;
import com.mardique.programacion.repository.HoraExtraEjecutadaRepository;
import com.mardique.programacion.repository.ParametroLaboralRepository;
import com.mardique.programacion.service.dto.AcumuladoHorasDto;
import com.mardique.programacion.domain.TipoHoraExtra;
import com.mardique.programacion.service.SalarioService;

@Service
public class AcumuladoHorasService {

	private static final String UMBRAL_NIVELACION = "UMBRAL_NIVELACION";

	private final ColaboradorRepository colaboradores;

	private final AreaRepository areas;

	private final HoraExtraEjecutadaRepository horas;

	private final ParametroLaboralRepository parametros;

	private final AlcanceAreaService alcance;

	private final SalarioService salarios;

	private final ValorHorasService valores;

	public AcumuladoHorasService(ColaboradorRepository colaboradores, AreaRepository areas,
			HoraExtraEjecutadaRepository horas, ParametroLaboralRepository parametros, AlcanceAreaService alcance,
			SalarioService salarios, ValorHorasService valores) {
		this.colaboradores = colaboradores;
		this.areas = areas;
		this.horas = horas;
		this.parametros = parametros;
		this.alcance = alcance;
		this.salarios = salarios;
		this.valores = valores;
	}

	/**
	 * Consolida horas reales y compara cada persona contra su grupo visible de
	 * area y cargo. La respuesta no contiene salario ni datos personales sensibles.
	 */
	@Transactional(readOnly = true)
	public List<AcumuladoHorasDto> listar(LocalDate desde, LocalDate hasta, Long areaId) {
		if (desde == null || hasta == null || hasta.isBefore(desde)) {
			throw new IllegalArgumentException("El periodo de horas no es valido.");
		}

		List<Long> areaIds = areas.findByActivaTrueOrderByNombreAsc().stream().map(Area::getId).toList();
		if (areaId != null) {
			if (!areaIds.contains(areaId) || !alcance.puedeVer(areaId)) {
				return List.of();
			}
			areaIds = List.of(areaId);
		}
		var visibles = alcance.areasVisibles(areaIds);
		if (visibles.isEmpty()) {
			return List.of();
		}

		List<Colaborador> personal = colaboradores.findByAreaIdInAndActivoTrueOrderByNombresAsc(visibles);
		Map<Long, BigDecimal> porPersona = new HashMap<>();
		for (Object[] fila : horas.sumarHorasPorColaborador(desde, hasta)) {
			porPersona.put((Long) fila[0], ((BigDecimal) fila[1]).setScale(2, RoundingMode.HALF_UP));
		}
		Map<Long, Map<TipoHoraExtra, BigDecimal>> porTipo = new HashMap<>();
		for (Object[] fila : horas.sumarHorasPorColaboradorYTipo(desde, hasta)) {
			porTipo.computeIfAbsent((Long) fila[0], ignorado -> new java.util.EnumMap<>(TipoHoraExtra.class))
					.put((TipoHoraExtra) fila[1], (BigDecimal) fila[2]);
		}
		boolean puedeVerDinero = salarios.usuarioActualPuedeVerSalario();
		Map<Long, BigDecimal> salariosVigentes = puedeVerDinero
				? salarios.vigentesDe(personal.stream().map(Colaborador::getId).toList(), hasta) : Map.of();

		Map<String, List<Colaborador>> grupos = personal.stream()
				.collect(java.util.stream.Collectors.groupingBy(c -> claveGrupo(c), java.util.LinkedHashMap::new,
					java.util.stream.Collectors.toList()));
		BigDecimal umbral = parametros.findVigentePorClave(UMBRAL_NIVELACION, hasta)
				.map(p -> p.getValor()).orElseThrow(() -> new IllegalStateException(
						"No existe el parametro laboral " + UMBRAL_NIVELACION + " para el periodo."));

		Map<String, BigDecimal> promedios = new HashMap<>();
		for (var grupo : grupos.entrySet()) {
			BigDecimal total = grupo.getValue().stream()
					.map(c -> porPersona.getOrDefault(c.getId(), BigDecimal.ZERO))
					.reduce(BigDecimal.ZERO, BigDecimal::add);
			promedios.put(grupo.getKey(), total.divide(BigDecimal.valueOf(grupo.getValue().size()), 2,
					RoundingMode.HALF_UP));
		}

		return personal.stream().map(c -> {
			BigDecimal acumulado = porPersona.getOrDefault(c.getId(), BigDecimal.ZERO);
			BigDecimal promedio = promedios.get(claveGrupo(c));
			BigDecimal desviacion = promedio.signum() == 0 ? BigDecimal.ZERO
					: acumulado.subtract(promedio).divide(promedio, 4, RoundingMode.HALF_UP);
			boolean requiere = promedio.signum() > 0
					&& acumulado.compareTo(promedio.multiply(BigDecimal.ONE.add(umbral))) > 0;
			BigDecimal valor = puedeVerDinero
					? valores.valorDe(porTipo.getOrDefault(c.getId(), Map.of()), salariosVigentes.get(c.getId()), hasta)
							.orElse(null)
					: null;
			return new AcumuladoHorasDto(c.getId(), c.getNombreCompleto(), c.getArea().getId(), c.getCargo().getId(),
					puedeVerDinero ? salariosVigentes.getOrDefault(c.getId(), null) : null,
					acumulado, promedio, desviacion, requiere, valor);
		}).sorted(Comparator.comparing(AcumuladoHorasDto::requiereNivelacion)
				.thenComparing(AcumuladoHorasDto::horasEjecutadas)
				.thenComparing(AcumuladoHorasDto::nombreCompleto)).toList();
	}

	private String claveGrupo(Colaborador colaborador) {
		return colaborador.getArea().getId() + ":" + colaborador.getCargo().getId();
	}
}
