package com.mardique.programacion.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import com.mardique.programacion.domain.Vehiculo;

public interface VehiculoRepository extends JpaRepository<Vehiculo, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select v from Vehiculo v where v.id = :id")
	Optional<Vehiculo> bloquearParaProgramar(@Param("id") Long id);

	Optional<Vehiculo> findByPlaca(String placa);

	List<Vehiculo> findByActivoTrueOrderByPlacaAsc();
}
