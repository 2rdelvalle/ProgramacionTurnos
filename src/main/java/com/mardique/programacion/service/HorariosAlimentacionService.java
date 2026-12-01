package com.mardique.programacion.service;
import java.time.*;import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;import org.springframework.security.access.prepost.PreAuthorize;import org.springframework.jdbc.core.JdbcTemplate;
import com.mardique.programacion.security.ActualUsuario;
@Service @RequiredArgsConstructor
public class HorariosAlimentacionService {
 private final JdbcTemplate db;private final ActualUsuario usuario;
 @Transactional(readOnly=true) public Map<String,Object> consultar(){return db.queryForMap("SELECT merienda,cena FROM configuracion_alimentacion WHERE id=1");}
 public LocalTime hora(String clave){return ((java.sql.Time)consultar().get(clave)).toLocalTime();}
 @Transactional @PreAuthorize("hasRole('ADMIN')") public void guardar(LocalTime merienda,LocalTime cena,String motivo){motivo=TextoSeguro.motivo(motivo);if(merienda==null||cena==null)throw new IllegalArgumentException("Indique ambos horarios.");var anterior=consultar();db.update("UPDATE configuracion_alimentacion SET merienda=?,cena=?,motivo=?,actualizado_por=?,actualizado_en=localtimestamp WHERE id=1",java.sql.Time.valueOf(merienda),java.sql.Time.valueOf(cena),motivo,usuario.principal().getUsername());db.update("INSERT INTO incidencia_operativa(entidad,entidad_id,evento,motivo,actor) VALUES('configuracion_alimentacion',1,'HORARIOS_ALIMENTACION',?,?)","Merienda: "+anterior.get("merienda")+" → "+merienda+"; cena: "+anterior.get("cena")+" → "+cena+". "+motivo.substring(0,Math.min(350,motivo.length())),usuario.principal().getUsername());}
}
