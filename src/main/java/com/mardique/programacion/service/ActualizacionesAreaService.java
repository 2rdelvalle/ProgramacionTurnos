package com.mardique.programacion.service;
import java.time.LocalDate;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import com.mardique.programacion.security.ActualUsuario;
import com.mardique.programacion.domain.TipoUsuarioRol;
@Service @RequiredArgsConstructor @Transactional
public class ActualizacionesAreaService {
 private final NamedParameterJdbcTemplate db;
 private final ActualUsuario actual;
 public boolean coordinador(){var p=actual.principal();return !p.tieneRol(TipoUsuarioRol.TALENTO_HUMANO) && !p.tieneRol(TipoUsuarioRol.ADMIN) && (p.tieneRol(TipoUsuarioRol.COORD_AREA)||p.tieneRol(TipoUsuarioRol.COORD_OPERACIONES));}
 private Map<String,Object> parametros(){var p=actual.principal();return new HashMap<>(Map.of("usuario",p.usuarioId(),"areas",p.areaIds().isEmpty()?List.of(-1L):p.areaIds(),"universal",p.tieneAlcanceUniversal(),"coordinador",coordinador(),"esTh",p.tieneRol(TipoUsuarioRol.TALENTO_HUMANO)));}
 private static final String ALCANCE=" ( :universal OR a.area_id IN (:areas)) AND (a.emisor_id IS NULL OR a.emisor_id<>:usuario) AND (:coordinador OR a.titulo<>'Enviar extendidos') AND (a.titulo<>'Turno actualizado por coordinación' OR :esTh) AND (NOT :esTh OR a.titulo IN ('Propuesta enviada','Turno actualizado por coordinación')) ";
 @Transactional(readOnly=true) public long pendientes(){return db.queryForObject("SELECT count(*) FROM actualizacion_area a WHERE "+ALCANCE+" AND NOT EXISTS(SELECT 1 FROM actualizacion_leida l WHERE l.actualizacion_id=a.id AND l.usuario_id=:usuario)",parametros(),Long.class);}
 @Transactional(readOnly=true) public List<Map<String,Object>> listar(LocalDate dia,int limite){
  var p=parametros();p.put("limite",Math.min(500,Math.max(1,limite)));p.put("dia",dia);
  return db.queryForList("SELECT a.id,a.titulo AS nombre,a.mensaje,a.dia::timestamp AS fecha,a.fecha AS enviado,r.nombre AS area, (SELECT greatest(0,extract(epoch from (l.leida_at + INTERVAL '5 minutes' - LOCALTIMESTAMP))) FROM actualizacion_leida l WHERE l.actualizacion_id=a.id AND l.usuario_id=:usuario) AS segundos_restantes, EXISTS(SELECT 1 FROM actualizacion_leida l WHERE l.actualizacion_id=a.id AND l.usuario_id=:usuario) AS leida FROM actualizacion_area a JOIN area r ON r.id=a.area_id WHERE "+ALCANCE+(dia==null?"":" AND a.fecha::date=:dia")+" AND NOT EXISTS(SELECT 1 FROM actualizacion_leida l WHERE l.actualizacion_id=a.id AND l.usuario_id=:usuario AND l.leida_at <= LOCALTIMESTAMP - INTERVAL '5 minutes') ORDER BY a.id DESC LIMIT :limite",p);
 }
 @Transactional(readOnly=true) public List<Map<String,Object>> historial(LocalDate desde,LocalDate hasta,String texto,int pagina){
   var p=parametros();p.put("desde",desde);p.put("hasta",hasta);p.put("texto","%"+(texto==null?"":texto.trim())+"%");p.put("offset",Math.max(0,Math.min(10000,pagina))*25);
  return db.queryForList("SELECT a.id,a.titulo AS nombre,a.mensaje,a.dia::timestamp AS fecha,a.fecha AS enviado,r.nombre AS area,true AS leida FROM actualizacion_area a JOIN area r ON r.id=a.area_id JOIN actualizacion_leida l ON l.actualizacion_id=a.id AND l.usuario_id=:usuario WHERE "+ALCANCE+" AND l.leida_at <= LOCALTIMESTAMP - INTERVAL '5 minutes'"+(desde==null?"":" AND a.fecha::date>=:desde")+(hasta==null?"":" AND a.fecha::date<=:hasta")+" AND (a.titulo ILIKE :texto OR a.mensaje ILIKE :texto OR r.nombre ILIKE :texto) ORDER BY a.id DESC LIMIT 26 OFFSET :offset",p);
 }
 public void marcarLeidas(){db.update("INSERT INTO actualizacion_leida(usuario_id,actualizacion_id) SELECT :usuario,a.id FROM actualizacion_area a WHERE "+ALCANCE+" ON CONFLICT DO NOTHING",parametros());}

 @Transactional(readOnly=true) public Map<String,Object> avisos(Long despues){
  var p=parametros();
  long ultimo=db.queryForObject("SELECT coalesce(max(a.id),0) FROM actualizacion_area a WHERE "+ALCANCE,p,Long.class);
  p.put("despues",despues==null?ultimo:Math.max(0,despues));
  var nuevos=db.queryForList("SELECT a.id,a.titulo AS nombre,a.mensaje,a.dia::timestamp AS fecha FROM actualizacion_area a WHERE "+ALCANCE+" AND a.id>:despues ORDER BY a.id LIMIT 100",p);
  long cursor=nuevos.isEmpty()?ultimo:((Number)nuevos.getLast().get("id")).longValue();
  return Map.of("usuario",actual.principal().usuarioId(),"cursor",cursor,"eventos",nuevos);
 }
 @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
 public int recordar() {
  return db.update("""
      INSERT INTO actualizacion_area(area_id, titulo, mensaje, emisor_id)
      SELECT a.id, 'Enviar extendidos',
             'Recuerde enviar las propuestas de extendidos de su área para revisión de Talento Humano.', :usuario
      FROM area a
      WHERE a.activa AND (:universal OR a.id IN (:areas))
        AND EXISTS (
          SELECT 1 FROM usuario_area ua
          JOIN usuario u ON u.id = ua.usuario_id
          JOIN usuario_rol ur ON ur.usuario_id = u.id
          WHERE ua.area_id = a.id AND u.activo AND ur.rol IN ('COORD_AREA','COORD_OPERACIONES')
            AND NOT EXISTS (
              SELECT 1 FROM usuario_rol superior
              WHERE superior.usuario_id = u.id AND superior.rol IN ('TALENTO_HUMANO','ADMIN')
            )
        )
      """, parametros());
 }
}
