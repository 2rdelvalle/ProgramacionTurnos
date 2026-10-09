package com.mardique.programacion.service.dto;

import java.math.BigDecimal;

public record AcumuladoHorasDto(Long colaboradorId, String nombreCompleto, Long areaId, Long cargoId,
		BigDecimal salarioBase, BigDecimal horasEjecutadas, BigDecimal promedioGrupo,
		BigDecimal desviacionSobrePromedio, boolean requiereNivelacion, BigDecimal valorEstimado) {
}
