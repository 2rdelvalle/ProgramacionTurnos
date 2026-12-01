package com.mardique.programacion.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.mardique.programacion.audit.AuditoriaService;
import com.mardique.programacion.domain.Area;
import com.mardique.programacion.domain.Colaborador;
import com.mardique.programacion.domain.ColaboradorSalario;
import com.mardique.programacion.repository.ColaboradorRepository;
import com.mardique.programacion.repository.ColaboradorSalarioRepository;
import com.mardique.programacion.security.ActualUsuario;

class SalarioVigenciasTest {

	private final ColaboradorSalarioRepository salarios = mock(ColaboradorSalarioRepository.class);
	private final ColaboradorRepository colaboradores = mock(ColaboradorRepository.class);
	private final SalarioService servicio = new SalarioService(salarios, colaboradores,
			mock(AlcanceAreaService.class), mock(AuditoriaService.class), mock(ActualUsuario.class));
	private final LocalDate fecha = LocalDate.of(2026, 6, 1);

	@BeforeEach
	void preparar() {
		Area area = new Area();
		area.setId(1L);
		Colaborador colaborador = new Colaborador();
		colaborador.setArea(area);
		when(colaboradores.bloquearPorId(1L)).thenReturn(Optional.of(colaborador));
	}

	@Test
	void insertarAntesDelPrimerSalarioTerminaAntesDeSuVigencia() {
		ColaboradorSalario siguiente = tramo(fecha.plusMonths(1), null);
		when(salarios.findFirstByColaboradorIdAndVigenciaDesdeGreaterThanOrderByVigenciaDesdeAsc(1L, fecha))
				.thenReturn(Optional.of(siguiente));

		servicio.guardar(1L, BigDecimal.TEN, fecha);

		ArgumentCaptor<ColaboradorSalario> guardado = ArgumentCaptor.forClass(ColaboradorSalario.class);
		verify(salarios).save(guardado.capture());
		assertThat(guardado.getValue().getVigenciaHasta()).isEqualTo(fecha.plusMonths(1).minusDays(1));
	}

	@Test
	void dividirUnPeriodoHistoricoConservaSuFechaFinal() {
		LocalDate fin = fecha.plusDays(15);
		ColaboradorSalario anterior = tramo(fecha.minusMonths(1), fin);
		when(salarios.findVigente(1L, fecha)).thenReturn(Optional.of(anterior));
		when(salarios.save(any())).thenAnswer(invocacion -> {
			ColaboradorSalario salario = invocacion.getArgument(0);
			if (salario != anterior) assertThat(salario.getVigenciaHasta()).isEqualTo(fin);
			return salario;
		});

		servicio.guardar(1L, BigDecimal.TEN, fecha);

		assertThat(anterior.getVigenciaHasta()).isEqualTo(fecha.minusDays(1));
	}

	@Test
	void actualizarLaMismaVigenciaNoCambiaSuFechaFinal() {
		ColaboradorSalario vigente = tramo(fecha, fecha.plusDays(20));
		when(salarios.findVigente(1L, fecha)).thenReturn(Optional.of(vigente));

		servicio.guardar(1L, BigDecimal.TEN, fecha);

		verify(salarios).save(vigente);
		assertThat(vigente.getSalarioBase()).isEqualByComparingTo(BigDecimal.TEN);
		assertThat(vigente.getVigenciaHasta()).isEqualTo(fecha.plusDays(20));
	}

	@Test
	void ultimoSalarioQuedaAbierto() {
		servicio.guardar(1L, BigDecimal.TEN, fecha);
		ArgumentCaptor<ColaboradorSalario> guardado = ArgumentCaptor.forClass(ColaboradorSalario.class);
		verify(salarios).save(guardado.capture());
		assertThat(guardado.getValue().getVigenciaHasta()).isNull();
	}

	private ColaboradorSalario tramo(LocalDate desde, LocalDate hasta) {
		ColaboradorSalario salario = new ColaboradorSalario();
		salario.setVigenciaDesde(desde);
		salario.setVigenciaHasta(hasta);
		return salario;
	}
}
