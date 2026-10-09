package com.mardique.programacion.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.mardique.programacion.domain.Area;
import com.mardique.programacion.domain.Cargo;
import com.mardique.programacion.domain.Colaborador;
import com.mardique.programacion.domain.ParametroLaboral;
import com.mardique.programacion.repository.AreaRepository;
import com.mardique.programacion.repository.ColaboradorRepository;
import com.mardique.programacion.repository.HoraExtraEjecutadaRepository;
import com.mardique.programacion.repository.ParametroLaboralRepository;

class AcumuladoHorasServiceTest {

	@Test
	void marcaYDejaAlFinalAQuienSuperaElUmbralDelGrupo() {
		Area area = new Area();
		area.setId(1L);
		Cargo cargo = new Cargo();
		cargo.setId(7L);
		Colaborador alto = colaborador(1L, "Ana", area, cargo);
		Colaborador bajo = colaborador(2L, "Beto", area, cargo);

		AreaRepository areas = mock(AreaRepository.class);
		ColaboradorRepository colaboradores = mock(ColaboradorRepository.class);
		HoraExtraEjecutadaRepository horas = mock(HoraExtraEjecutadaRepository.class);
		ParametroLaboralRepository parametros = mock(ParametroLaboralRepository.class);
		AlcanceAreaService alcance = mock(AlcanceAreaService.class);
		SalarioService salarios = mock(SalarioService.class);
		ParametroLaboral umbral = new ParametroLaboral();
		umbral.setValor(new BigDecimal("0.20"));

		when(areas.findByActivaTrueOrderByNombreAsc()).thenReturn(List.of(area));
		when(alcance.areasVisibles(any())).thenReturn(Set.of(1L));
		when(alcance.puedeVer(1L)).thenReturn(true);
		when(salarios.usuarioActualPuedeVerSalario()).thenReturn(false);
		when(colaboradores.findByAreaIdInAndActivoTrueOrderByNombresAsc(any())).thenReturn(List.of(alto, bajo));
		when(horas.sumarHorasPorColaborador(any(), any())).thenReturn(List.of(
				new Object[] { 1L, new BigDecimal("10.00") },
				new Object[] { 2L, new BigDecimal("2.00") }));
		when(parametros.findVigentePorClave("UMBRAL_NIVELACION", LocalDate.of(2026, 9, 30)))
				.thenReturn(java.util.Optional.of(umbral));

		AcumuladoHorasService servicio = new AcumuladoHorasService(colaboradores, areas, horas, parametros, alcance,
				salarios, mock(ValorHorasService.class));
		var resultado = servicio.listar(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30), null);

		assertThat(resultado).extracting(dto -> dto.nombreCompleto()).containsExactly("Beto Prueba", "Ana Prueba");
		assertThat(resultado.get(1).requiereNivelacion()).isTrue();
		assertThat(resultado.get(0).requiereNivelacion()).isFalse();
		assertThat(resultado.get(1).promedioGrupo()).isEqualByComparingTo("6.00");
	}

	@Test
	void pintaElValorQueDevuelveElServicioCuandoElRolPuedeVerDinero() {
		ValorHorasService valores = mock(ValorHorasService.class);
		when(valores.valorDe(any(), any(), any()))
				.thenAnswer(invocacion -> java.util.Optional.of(invocacion.getArgument(1, BigDecimal.class)));

		var resultado = servicioConDinero(valores).listar(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30), null);

		assertThat(resultado).extracting(dto -> dto.valorEstimado())
				.as("cada fila sale valorada con su propio salario base")
				.containsExactlyInAnyOrder(new BigDecimal("2400000"), new BigDecimal("1200000"));
	}

	@Test
	void siElServicioNoValoraNoSeInventaUnaCifra() {
		ValorHorasService valores = mock(ValorHorasService.class);
		when(valores.valorDe(any(), any(), any())).thenReturn(java.util.Optional.empty());

		var resultado = servicioConDinero(valores).listar(LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30), null);

		assertThat(resultado).extracting(dto -> dto.valorEstimado()).containsOnlyNulls();
	}

	/** Un listado con dinero visible y los dos colaboradores de prueba. */
	private AcumuladoHorasService servicioConDinero(ValorHorasService valores) {
		Area area = new Area();
		area.setId(1L);
		Cargo cargo = new Cargo();
		cargo.setId(7L);
		Colaborador alto = colaborador(1L, "Ana", area, cargo);
		Colaborador bajo = colaborador(2L, "Beto", area, cargo);

		AreaRepository areas = mock(AreaRepository.class);
		ColaboradorRepository colaboradores = mock(ColaboradorRepository.class);
		HoraExtraEjecutadaRepository horas = mock(HoraExtraEjecutadaRepository.class);
		ParametroLaboralRepository parametros = mock(ParametroLaboralRepository.class);
		AlcanceAreaService alcance = mock(AlcanceAreaService.class);
		SalarioService salarios = mock(SalarioService.class);
		ParametroLaboral umbral = new ParametroLaboral();
		umbral.setValor(new BigDecimal("0.20"));

		when(areas.findByActivaTrueOrderByNombreAsc()).thenReturn(List.of(area));
		when(alcance.areasVisibles(any())).thenReturn(Set.of(1L));
		when(alcance.puedeVer(1L)).thenReturn(true);
		when(salarios.usuarioActualPuedeVerSalario()).thenReturn(true);
		when(salarios.vigentesDe(any(), any())).thenReturn(java.util.Map.of(1L, new BigDecimal("2400000"),
				2L, new BigDecimal("1200000")));
		when(colaboradores.findByAreaIdInAndActivoTrueOrderByNombresAsc(any())).thenReturn(List.of(alto, bajo));
		when(parametros.findVigentePorClave("UMBRAL_NIVELACION", LocalDate.of(2026, 9, 30)))
				.thenReturn(java.util.Optional.of(umbral));

		return new AcumuladoHorasService(colaboradores, areas, horas, parametros, alcance, salarios, valores);
	}

	private Colaborador colaborador(Long id, String nombre, Area area, Cargo cargo) {
		Colaborador colaborador = new Colaborador();
		colaborador.setId(id);
		colaborador.setNombres(nombre);
		colaborador.setApellidos("Prueba");
		colaborador.setArea(area);
		colaborador.setCargo(cargo);
		return colaborador;
	}
}
