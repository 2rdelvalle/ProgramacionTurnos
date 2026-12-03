package com.mardique.programacion.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.mardique.programacion.domain.Cargo;

public interface CargoRepository extends JpaRepository<Cargo, Long> {

	Optional<Cargo> findByNombreIgnoreCase(String nombre);

	Optional<Cargo> findByNombre(String nombre);

	@Override
	@org.springframework.data.jpa.repository.EntityGraph(attributePaths = "areasPermitidas")
	List<Cargo> findAll();

	@org.springframework.data.jpa.repository.EntityGraph(attributePaths = "areasPermitidas")
	List<Cargo> findByActivoTrueOrderByNombreAsc();
}
