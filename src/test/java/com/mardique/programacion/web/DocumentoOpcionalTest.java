package com.mardique.programacion.web;

import static org.assertj.core.api.Assertions.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.transaction.annotation.Transactional;
import com.mardique.programacion.service.ColaboradorGestionService;

@SpringBootTest
@Transactional
@WithUserDetails("talentohumano")
class DocumentoOpcionalTest {
 @Autowired ColaboradorGestionService servicio;
 @Autowired JdbcTemplate db;
 private FormularioColaborador formulario(String documento) {
  var par=db.queryForMap("SELECT area_id,cargo_id FROM cargo_area LIMIT 1");
  var f=new FormularioColaborador();
  f.setDocumento(documento); f.setNombres("Prueba"); f.setApellidos("Documento pendiente");
  f.setAreaId(((Number)par.get("area_id")).longValue());
  f.setCargoId(((Number)par.get("cargo_id")).longValue());
  return f;
 }
 @Test void dosDocumentosVaciosNoSeDuplicanYSePuedenCompletar() {
  long a=servicio.crearColaborador(formulario(null));
  long b=servicio.crearColaborador(formulario(""));
  assertThat(a).isNotEqualTo(b);
  assertThat(db.queryForObject("SELECT count(*) FROM colaborador WHERE id IN (?,?) AND documento IS NULL",Integer.class,a,b)).isEqualTo(2);
  servicio.actualizar(a,formulario("DOCQA20261214"));
  servicio.actualizar(b,formulario(""));
  assertThat(db.queryForObject("SELECT documento FROM colaborador WHERE id=?",String.class,a)).isEqualTo("DOCQA20261214");
 }
 @Test void unDocumentoInformadoSigueSiendoUnico() {
  servicio.crearColaborador(formulario("DOCUNICO20261214"));
  assertThatThrownBy(()->servicio.crearColaborador(formulario("DOCUNICO20261214")))
    .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("registrado");
 }
}
