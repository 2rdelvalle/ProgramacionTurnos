package com.mardique.programacion.service;
import java.time.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import com.mardique.programacion.security.ActualUsuario;
@Service @RequiredArgsConstructor @Transactional(readOnly=true)
public class PanelEquipoService {
 private final NamedParameterJdbcTemplate db; private final ActualUsuario usuario;
 private Map<String,Object> filtro(LocalDate mes){var p=usuario.principal();return new HashMap<>(Map.of("areas",p.areaIds().isEmpty()?List.of(-1L):p.areaIds(),"universal",p.tieneAlcanceUniversal(),"desde",mes.withDayOfMonth(1),"hasta",mes.withDayOfMonth(1).plusMonths(1)));}
 public List<Map<String,Object>> equipo(LocalDate mes){return db.queryForList("""
 SELECT c.id,c.nombres || ' ' || c.apellidos AS nombre,c.documento,a.nombre AS area,c.activo,
 coalesce((SELECT sum(h.horas) FROM hora_extra_ejecutada h LEFT JOIN programacion_extendido p ON p.id=h.programacion_id WHERE h.colaborador_id=c.id AND h.fecha>=:desde AND h.fecha<:hasta AND (:universal OR coalesce(p.area_id,c.area_id) IN (:areas))),0) AS horas,
 (SELECT count(*) FROM programacion_extendido p WHERE p.colaborador_id=c.id AND p.estado='EJECUTADA' AND coalesce(p.fin_ajustado,p.fin_programado)<localtimestamp AND (:universal OR p.area_id IN (:areas))) AS por_cerrar
 FROM colaborador c JOIN area a ON a.id=c.area_id WHERE (:universal OR c.area_id IN (:areas)) ORDER BY horas,c.apellidos,c.nombres
 """,filtro(mes));}
 public List<Map<String,Object>> historial(Long colaborador,LocalDate mes){var f=filtro(mes);f.put("persona",colaborador);return db.queryForList("""
 SELECT p.id,p.estado,(coalesce(p.inicio_ajustado,p.inicio_programado) AT TIME ZONE 'UTC' AT TIME ZONE 'America/Bogota') AS inicio,(coalesce(p.fin_ajustado,p.fin_programado) AT TIME ZONE 'UTC' AT TIME ZONE 'America/Bogota') AS fin,
 (SELECT sum(h.horas) FROM hora_extra_ejecutada h WHERE h.programacion_id=p.id) AS horas,
 (SELECT string_agg(l.tipo || ' · ' || l.estado_entrega,', ') FROM lista_alimentacion_persona lp JOIN lista_alimentacion l ON l.id=lp.lista_id WHERE lp.programacion_id=p.id) AS comida,
 (SELECT string_agg(vh.placa || ' · ' || v.estado_ruta,', ') FROM viaje_pasajero vp JOIN viaje_transporte v ON v.id=vp.viaje_id JOIN vehiculo vh ON vh.id=v.vehiculo_id WHERE vp.programacion_id=p.id AND v.estado<>'CANCELADO') AS transporte
 FROM programacion_extendido p JOIN colaborador c ON c.id=p.colaborador_id WHERE c.id=:persona AND p.estado<>'BORRADOR' AND (:universal OR (p.area_id IN (:areas) AND c.area_id IN (:areas))) AND (coalesce(p.inicio_ajustado,p.inicio_programado) AT TIME ZONE 'UTC' AT TIME ZONE 'America/Bogota')>=:desde AND (coalesce(p.inicio_ajustado,p.inicio_programado) AT TIME ZONE 'UTC' AT TIME ZONE 'America/Bogota')<:hasta ORDER BY inicio DESC LIMIT 100
 """,f);}

 public Map<String,Object> persona(Long id){var f=filtro(LocalDate.now());f.put("id",id);return db.queryForList("SELECT c.id,c.nombres || ' ' || c.apellidos AS nombre,a.nombre AS area,c.documento FROM colaborador c JOIN area a ON a.id=c.area_id WHERE c.id=:id AND (:universal OR c.area_id IN (:areas))",f).stream().findFirst().orElseThrow(()->new org.springframework.security.access.AccessDeniedException("Colaborador fuera de su alcance."));}
 public List<Map<String,Object>> meses(Long id){persona(id);var f=filtro(LocalDate.now());f.put("id",id);return db.queryForList("SELECT m.mes::date AS mes, coalesce(sum(h.horas),0) AS horas FROM generate_series(date_trunc('month',current_date)-interval '5 months',date_trunc('month',current_date),interval '1 month') m(mes) LEFT JOIN hora_extra_ejecutada h ON h.colaborador_id=:id AND h.fecha>=m.mes AND h.fecha<m.mes+interval '1 month' LEFT JOIN programacion_extendido p ON p.id=h.programacion_id WHERE h.id IS NULL OR :universal OR p.area_id IN (:areas) GROUP BY m.mes ORDER BY m.mes",f);}
 public Map<String,Object> indicadores(Long id,LocalDate mes){persona(id);var f=filtro(mes);f.put("id",id);return db.queryForMap("SELECT count(*) AS turnos,count(*) FILTER(WHERE p.estado='CERRADA') AS cerrados,count(*) FILTER(WHERE p.estado='EJECUTADA') AS ejecutados,coalesce(sum((SELECT sum(h.horas) FROM hora_extra_ejecutada h WHERE h.programacion_id=p.id)),0) AS horas FROM programacion_extendido p WHERE p.colaborador_id=:id AND p.estado<>'BORRADOR' AND (:universal OR p.area_id IN (:areas)) AND (coalesce(p.inicio_ajustado,p.inicio_programado) AT TIME ZONE 'UTC' AT TIME ZONE 'America/Bogota')>=:desde AND (coalesce(p.inicio_ajustado,p.inicio_programado) AT TIME ZONE 'UTC' AT TIME ZONE 'America/Bogota')<:hasta",f);}
}
