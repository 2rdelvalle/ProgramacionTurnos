package com.mardique.programacion.service;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import com.mardique.programacion.domain.TipoViaje;
@Service @RequiredArgsConstructor @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
public class RutaRapidaService {
 private final jakarta.persistence.EntityManager entityManager;
 private final NamedParameterJdbcTemplate db; private final TransporteService transporte;
 @Transactional(readOnly=true) public List<Map<String,Object>> disponibles(LocalDateTime salida){
  var ocupados=new HashSet<Long>(entityManager.createQuery("select t.vehiculo.id from ViajeTransporte t where t.salida=:salida and t.estado<>:cancelado",Long.class).setParameter("salida",salida).setParameter("cancelado",com.mardique.programacion.domain.EstadoViaje.CANCELADO).getResultList());
  ocupados.addAll(db.queryForList("SELECT vehiculo_id FROM viaje_transporte WHERE estado<>'CANCELADO' AND estado_ruta IN ('SALIDA','EN_CAMINO')",Map.of(),Long.class));
  return db.queryForList("SELECT id,placa,capacidad FROM vehiculo WHERE activo=true ORDER BY placa",Map.of()).stream().filter(v->!ocupados.contains(((Number)v.get("id")).longValue())).toList();
 }
 @Transactional public void activar(LocalDate dia,LocalTime hora,Long vehiculo,Long destino,TipoViaje tipo){
  db.queryForObject("SELECT id FROM vehiculo WHERE id=:id FOR UPDATE",Map.of("id",vehiculo),Long.class);
  if(disponibles(dia.atTime(hora)).stream().noneMatch(v->((Number)v.get("id")).longValue()==vehiculo))throw new IllegalStateException("El vehículo ya no está disponible. Elija otra placa.");
  transporte.crear(dia.atTime(hora),vehiculo,destino,tipo);
  entityManager.flush();
 }
}
