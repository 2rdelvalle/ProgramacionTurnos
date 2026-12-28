package com.mardique.programacion.service;
import java.time.*;import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;import org.springframework.security.access.prepost.PreAuthorize;import org.springframework.jdbc.core.JdbcTemplate;
import com.mardique.programacion.security.ActualUsuario;
@Service @RequiredArgsConstructor
public class HorariosAlimentacionService {
 private final JdbcTemplate db;private final ActualUsuario usuario;
 @Transactional(readOnly=true) public Map<String,Object> consultar(){return db.queryForMap("SELECT merienda,cena,cena_secundaria AS \"cenaSecundaria\" FROM configuracion_alimentacion WHERE id=1");}
 public LocalTime hora(String clave){return ((java.sql.Time)consultar().get(clave)).toLocalTime();}
 public LocalTime horaCenaSecundaria(){Object valor=consultar().get("cenaSecundaria");return valor instanceof java.sql.Time tiempo?tiempo.toLocalTime():null;}
 @Transactional @PreAuthorize("hasRole('ADMIN')") public void guardar(LocalTime merienda,LocalTime cena,String motivo){guardar(merienda,cena,null,motivo);}
 @Transactional @PreAuthorize("hasRole('ADMIN')") public void guardar(LocalTime merienda,LocalTime cena,LocalTime cenaSecundaria,String motivo){
  motivo=TextoSeguro.motivo(motivo);
  if(merienda==null||cena==null)throw new IllegalArgumentException("Indique la merienda y al menos una hora de cena.");
  if(cena.equals(cenaSecundaria))throw new IllegalArgumentException("Las dos horas de cena deben ser diferentes.");
  var anterior=consultar();
  db.update("UPDATE configuracion_alimentacion SET merienda=?,cena=?,cena_secundaria=?,motivo=?,actualizado_por=?,actualizado_en=localtimestamp WHERE id=1",java.sql.Time.valueOf(merienda),java.sql.Time.valueOf(cena),cenaSecundaria==null?null:java.sql.Time.valueOf(cenaSecundaria),motivo,usuario.principal().getUsername());
  String detalle="Merienda: "+anterior.get("merienda")+" → "+merienda+"; cena: "+anterior.get("cena")+" → "+cena+"; segunda cena: "+anterior.get("cenaSecundaria")+" → "+cenaSecundaria+". "+motivo;
  db.update("INSERT INTO incidencia_operativa(entidad,entidad_id,evento,motivo,actor) VALUES('configuracion_alimentacion',1,'HORARIOS_ALIMENTACION',?,?)",detalle.substring(0,Math.min(500,detalle.length())),usuario.principal().getUsername());
 }
}
