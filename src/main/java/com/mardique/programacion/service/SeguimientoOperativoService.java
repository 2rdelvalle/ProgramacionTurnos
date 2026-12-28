package com.mardique.programacion.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.mardique.programacion.security.ActualUsuario;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional
public class SeguimientoOperativoService {
    private final NamedParameterJdbcTemplate db;
    private final ActualUsuario usuario;
    private final AlcanceAreaService alcance;
    private final AlimentacionService alimentacion;
    private final TransporteService transporte;
    private final com.mardique.programacion.audit.AuditoriaService auditoria;

    private Map<String,Object> filtro(LocalDate dia) {
        var p = usuario.principal();
        Map<String,Object> f = new HashMap<>();
        f.put("dia", dia); f.put("hasta", dia.plusDays(1));
        f.put("universal", p.tieneAlcanceUniversal());
        f.put("areas", p.areaIds().isEmpty() ? List.of(-1L) : p.areaIds());
        return f;
    }

    public void evento(Long area, String entidad, Long id, String evento, String motivo) {
        Map<String,Object> p = new HashMap<>();
        p.put("area", area); p.put("entidad", entidad); p.put("id", id);
        p.put("evento", evento); p.put("motivo", TextoSeguro.motivo(motivo));
        p.put("actor", usuario.principal().getUsername());
        db.update("INSERT INTO incidencia_operativa(area_id,entidad,entidad_id,evento,motivo,actor) VALUES(:area,:entidad,:id,:evento,:motivo,:actor)", p);
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> dia(LocalDate dia) {
        var filas = db.queryForList("""
            SELECT p.id, c.nombres || ' ' || c.apellidos AS nombre, a.nombre AS area, p.estado,
              (coalesce(p.inicio_ajustado,p.inicio_programado) AT TIME ZONE 'UTC' AT TIME ZONE 'America/Bogota') AS entrada,
              (coalesce(p.fin_ajustado,p.fin_programado) AT TIME ZONE 'UTC' AT TIME ZONE 'America/Bogota') AS salida,
              (SELECT string_agg(vh.placa || ' · ' || v.estado_ruta, ', ')
               FROM viaje_pasajero vp JOIN viaje_transporte v ON v.id=vp.viaje_id
               JOIN vehiculo vh ON vh.id=v.vehiculo_id WHERE vp.programacion_id=p.id AND v.estado <> 'CANCELADO') AS transporte,
              (SELECT string_agg(CASE WHEN l.tipo='MERIENDA' THEN 'Merienda' ELSE 'Cena' END || ' · ' || CASE l.estado_entrega WHEN 'RECIBIDA' THEN 'Recibida' WHEN 'CON_NOVEDAD' THEN 'Con novedad' ELSE 'Sin novedad' END, ', ')
               FROM lista_alimentacion_persona lp JOIN lista_alimentacion l ON l.id=lp.lista_id
               WHERE lp.programacion_id=p.id) AS alimentacion,
              (SELECT s.estado FROM notificacion_sms s WHERE s.envio_whatsapp AND s.programacion_id=p.id
                AND s.tipo <> 'AVISO_TALENTO_HUMANO' AND s.estado <> 'CANCELADO'
                AND NOT (s.estado='FALLIDO' AND s.tipo IN ('ACTUALIZACION','CANCELACION')
                  AND NOT EXISTS (SELECT 1 FROM notificacion_sms previa WHERE previa.programacion_id=p.id
                    AND previa.envio_whatsapp AND previa.estado='ENVIADO'
                    AND previa.tipo IN ('CONFIRMACION','ASIGNACION','ACTUALIZACION')))
                ORDER BY s.id DESC LIMIT 1) AS notificacion
            FROM programacion_extendido p JOIN colaborador c ON c.id=p.colaborador_id JOIN area a ON a.id=p.area_id
            WHERE (coalesce(p.inicio_ajustado,p.inicio_programado) AT TIME ZONE 'UTC' AT TIME ZONE 'America/Bogota') < :hasta
              AND (coalesce(p.fin_ajustado,p.fin_programado) AT TIME ZONE 'UTC' AT TIME ZONE 'America/Bogota') > :dia
              AND p.estado NOT IN ('RECHAZADA','BORRADOR')
              AND (:universal OR p.area_id IN (:areas))
            ORDER BY entrada,c.apellidos,c.nombres
            """, filtro(dia));
        filas.forEach(f -> { for (String campo : List.of("entrada","salida")) { if(f.get(campo) instanceof java.sql.Timestamp valor) f.put(campo,valor.toLocalDateTime()); } });
        return filas;
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> notificaciones(LocalDate dia) {
        return db.queryForList("""
            SELECT s.id, coalesce(c.nombres || ' ' || c.apellidos, 'Talento Humano') AS nombre, a.nombre AS area,
                   s.estado,s.mensaje,s.created_at AS fecha,s.enviado_at
            FROM notificacion_sms s LEFT JOIN colaborador c ON c.id=s.colaborador_id
            LEFT JOIN programacion_extendido p ON p.id=s.programacion_id
            JOIN area a ON a.id=coalesce(p.area_id,c.area_id)
            WHERE s.envio_whatsapp AND s.created_at >= :dia AND s.created_at < :hasta
              AND (:universal OR a.id IN (:areas)) ORDER BY s.id DESC LIMIT 500
            """, filtro(dia));
    }

    private boolean revisaExtendidos() {
        var p=usuario.principal();
        return p.tieneRol(com.mardique.programacion.domain.TipoUsuarioRol.TALENTO_HUMANO)
            || p.tieneRol(com.mardique.programacion.domain.TipoUsuarioRol.ADMIN);
    }
    @Transactional(readOnly=true)
    public long totalPendientesRevision() {
        if(!revisaExtendidos())return 0;
        return db.queryForObject("SELECT count(DISTINCT p.bloque_id) FROM programacion_extendido p WHERE p.estado IN ('ENVIADA','EN_REVISION_TH') AND p.tipo<>'INGRESO' AND (:universal OR p.area_id IN (:areas))",filtro(LocalDate.now()),Long.class);
    }
    @Transactional(readOnly=true)
    public List<Map<String,Object>> pendientesRevision(int limite) {
        if(!revisaExtendidos())return List.of();
        var f=filtro(LocalDate.now());f.put("limite",Math.max(1,Math.min(limite,500)));
        return db.queryForList("""
            SELECT min(p.id) AS id, count(*) || ' colaboradores' AS nombre,a.nombre AS area,min(p.estado) AS estado,
              min(p.inicio_programado) AS fecha,max(p.created_at) AS enviado
            FROM programacion_extendido p JOIN area a ON a.id=p.area_id
            WHERE p.estado IN ('ENVIADA','EN_REVISION_TH') AND p.tipo<>'INGRESO'
              AND (:universal OR p.area_id IN (:areas))
            GROUP BY p.bloque_id,a.nombre ORDER BY enviado DESC,id DESC LIMIT :limite
            """,f);
    }

    @Transactional(readOnly=true)
    @PreAuthorize("hasRole('ADMIN')")
    public List<Map<String,Object>> incidencias(LocalDate dia) {
        return db.queryForList("""
            SELECT fecha,actor,evento,motivo,entidad,entidad_id FROM (
              SELECT i.fecha,i.actor,i.evento,i.motivo,i.entidad,i.entidad_id,i.area_id FROM incidencia_operativa i
              UNION ALL
              SELECT au.fecha,au.actor_username,au.accion,au.motivo,au.entidad,au.entidad_id,
                CASE WHEN au.entidad='colaborador' THEN c.area_id
                     WHEN au.entidad='programacion_extendido' THEN p.area_id
                     WHEN au.entidad='colaborador_no_disponible' THEN cn.area_id END
              FROM auditoria au
              LEFT JOIN colaborador c ON au.entidad='colaborador' AND c.id=au.entidad_id
              LEFT JOIN programacion_extendido p ON au.entidad='programacion_extendido' AND p.id=au.entidad_id
              LEFT JOIN colaborador_no_disponible n ON au.entidad='colaborador_no_disponible' AND n.id=au.entidad_id
              LEFT JOIN colaborador cn ON cn.id=n.colaborador_id
              WHERE au.accion NOT IN ('CONSULTAR_DATO_SENSIBLE','ACCESO_FUERA_DE_ALCANCE')
                AND NOT (au.entidad='programacion_extendido' AND coalesce(au.valor_nuevo->>'estado','')='BORRADOR')
            ) eventos WHERE fecha >= :dia AND fecha < :hasta AND (:universal OR area_id IN (:areas))
            ORDER BY fecha DESC LIMIT 500
            """, filtro(dia));
    }

    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    public void estadoColaborador(Long id, boolean activo, LocalDate hasta, String motivo) {
        motivo = TextoSeguro.motivo(motivo);
        if (activo && hasta != null && hasta.isBefore(LocalDate.now()))
            throw new IllegalArgumentException("La renovación no puede terminar en una fecha pasada.");
        var c = db.queryForMap("SELECT area_id,fecha_retiro,fecha_ingreso FROM colaborador WHERE id=:id FOR UPDATE", Map.of("id",id));
        Long area = ((Number)c.get("area_id")).longValue(); alcance.verificar(area);
        if(c.get("fecha_retiro")!=null) throw new IllegalArgumentException("El colaborador está retirado. Su historial se conserva; no se puede renovar como una vigencia temporal.");
        Map<String,Object> f = new HashMap<>(); f.put("id",id); f.put("activo",activo);
        f.put("hasta",activo ? hasta : null); f.put("motivo",motivo);
        db.update("UPDATE colaborador SET activo=:activo,vigente_hasta=:hasta,comentario=:motivo WHERE id=:id",f);
        evento(area,"colaborador",id,activo ? "ACTIVACIÓN / RENOVACIÓN" : "INACTIVACIÓN",motivo);
    }

    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    @Transactional(readOnly=true)
    public Map<String,Object> estadoPersonal(Long id) {
        var persona = db.queryForMap("SELECT area_id,activo,vigente_hasta,comentario,fecha_retiro,motivo_retiro FROM colaborador WHERE id=:id",Map.of("id",id));
        alcance.verificar(((Number)persona.get("area_id")).longValue());
        return persona;
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly=true)
    public List<Map<String,Object>> catalogo(String tipo) {
        String tabla = tablaCatalogo(tipo);
        return db.queryForList("SELECT id,nombre,"+(tabla.equals("area") ? "activa" : "activo")+" AS activo FROM "+tabla+" ORDER BY nombre",Map.of());
    }
    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    public void retirarColaborador(Long id,LocalDate fecha,String motivo) {
        motivo=TextoSeguro.motivo(motivo);
        var hoy=LocalDate.now(java.time.ZoneId.of("America/Bogota"));
        if(fecha==null || fecha.isAfter(hoy))throw new IllegalArgumentException("Indique la fecha efectiva de retiro, no posterior a hoy.");
        var c=db.queryForMap("SELECT area_id,fecha_ingreso,fecha_retiro FROM colaborador WHERE id=:id FOR UPDATE",Map.of("id",id));
        Long area=((Number)c.get("area_id")).longValue();alcance.verificar(area);
        if(c.get("fecha_retiro")!=null)throw new IllegalArgumentException("El retiro ya fue registrado.");
        if(c.get("fecha_ingreso")!=null && fecha.isBefore(((java.sql.Date)c.get("fecha_ingreso")).toLocalDate()))throw new IllegalArgumentException("El retiro no puede ser anterior al ingreso.");
        db.update("UPDATE colaborador SET activo=false,vigente_hasta=NULL,fecha_retiro=:fecha,motivo_retiro=:motivo,comentario=:motivo WHERE id=:id",Map.of("id",id,"fecha",fecha,"motivo",motivo));
        evento(area,"colaborador",id,"RETIRO · "+fecha,motivo);
    }
    @PreAuthorize("hasRole('ADMIN')")
    public void editarCargo(Long id,String nombre,String motivo) {
        motivo=TextoSeguro.motivo(motivo);nombre=nombre==null?"":nombre.trim().replaceAll(" +"," ");
        if(nombre.isBlank() || nombre.length()>80 || !nombre.matches("[\\p{L}0-9 ()/.-]+"))throw new IllegalArgumentException("El nombre admite entre 1 y 80 caracteres: letras, números, espacios y ()/.-.");
        db.getJdbcTemplate().execute("LOCK TABLE cargo IN SHARE ROW EXCLUSIVE MODE");
        String anterior=db.queryForObject("SELECT nombre FROM cargo WHERE id=:id FOR UPDATE",Map.of("id",id),String.class);
        if(db.queryForObject("SELECT count(*) FROM cargo WHERE lower(trim(nombre))=lower(:nombre) AND id<>:id",Map.of("nombre",nombre,"id",id),Integer.class)>0)throw new IllegalArgumentException("Ya existe un cargo con ese nombre.");
        db.update("UPDATE cargo SET nombre=:nombre WHERE id=:id",Map.of("nombre",nombre,"id",id));
        evento(null,"cargo",id,"EDITAR CARGO",motivo);
        auditoria.registrarEnTransaccionActual(com.mardique.programacion.audit.RegistroAuditoria.de(com.mardique.programacion.audit.AccionAuditada.EDITAR,com.mardique.programacion.audit.EntidadAuditada.CARGO).entidadId(id).anterior(Map.of("nombre",anterior)).nuevo(Map.of("nombre",nombre)).motivo(motivo));
    }
    private String tablaCatalogo(String tipo) {
        if (!Set.of("area","cargo").contains(tipo)) throw new IllegalArgumentException("Catálogo no válido.");
        return tipo;
    }
    @PreAuthorize("hasRole('ADMIN')")
    public void bajaCatalogo(String tipo, Long id, String motivo) {
        motivo = TextoSeguro.motivo(motivo); String tabla=tablaCatalogo(tipo);
        if (tipo.equals("area")) alcance.verificar(id);
        var f=Map.of("id",id);
        db.queryForObject("SELECT nombre FROM "+tabla+" WHERE id=:id FOR UPDATE",f,String.class);
        db.update("UPDATE "+tabla+" SET "+(tipo.equals("area") ? "activa" : "activo")+"=false WHERE id=:id",f);
        evento(tipo.equals("area") ? id : null,tabla,id,"BAJA DE CATÁLOGO",TextoSeguro.motivo(motivo));
    }

    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    @Transactional(readOnly=true)
    public List<Map<String,Object>> listas(LocalDate dia) {
        return db.queryForList("""
            SELECT l.id,l.tipo,l.estado_entrega,l.responsable_id,l.observacion_recepcion,
              c.nombres || ' ' || c.apellidos AS responsable
            FROM lista_alimentacion l LEFT JOIN colaborador c ON c.id=l.responsable_id
            WHERE l.fecha=:dia ORDER BY l.id
            """,Map.of("dia",dia));
    }
    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    @Transactional(readOnly=true)
    public List<Map<String,Object>> responsables(Long listaId) {
        return db.queryForList("""
            SELECT c.id,c.nombres || ' ' || c.apellidos AS nombre FROM lista_alimentacion_persona lp
            JOIN colaborador c ON c.id=lp.colaborador_id JOIN programacion_extendido p ON p.id=lp.programacion_id
            WHERE lp.lista_id=:id AND p.estado NOT IN ('CANCELADA','RECHAZADA','BORRADOR') ORDER BY c.apellidos
            """,Map.of("id",listaId));
    }
    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    public void entregaAlimentacion(Long id, Long responsable, String estado, String motivo) {
        motivo=TextoSeguro.motivo(motivo);
        var l=db.queryForMap("SELECT estado_entrega,responsable_id FROM lista_alimentacion WHERE id=:id FOR UPDATE",Map.of("id",id));
        exigirPaso((String)l.get("estado_entrega"),estado,true);
        if (responsable == null || responsables(id).stream().noneMatch(c -> ((Number)c.get("id")).longValue()==responsable))
            throw new IllegalArgumentException("Elija un responsable incluido y programado en esta lista.");
        db.update("""
            UPDATE lista_alimentacion SET responsable_id=:responsable,estado_entrega=:estado,
              observacion_recepcion=:motivo,recibido_en=CASE WHEN :estado IN ('RECIBIDA','CON_NOVEDAD') THEN localtimestamp ELSE recibido_en END WHERE id=:id
            """,Map.of("id",id,"responsable",responsable,"estado",estado,"motivo",motivo));
        eventosLista(id,"ALIMENTACIÓN: "+estado,motivo);
        var datos=db.queryForMap("SELECT fecha,tipo FROM lista_alimentacion WHERE id=:id",Map.of("id",id));
        guardarResumen(datos.get("fecha").toString(),"ALIMENTACION",id,datos.get("tipo").toString(),responsable,estado,motivo);
    }
    private void eventosLista(Long id,String estado,String motivo) {
        var areas=db.queryForList("SELECT DISTINCT area_id FROM lista_alimentacion_persona WHERE lista_id=:id",Map.of("id",id),Long.class);
        for(Long area:areas) evento(area,"lista_alimentacion",id,estado,motivo);
    }
    public static void exigirPaso(String actual,String nuevo,boolean comida) {
        String finalizado=comida ? "RECIBIDA" : "ENTREGADO";
        if(Set.of("RECIBIDA","ENTREGADO","CON_NOVEDAD").contains(actual) || !Set.of(finalizado,"CON_NOVEDAD").contains(nuevo))
            throw new IllegalArgumentException("La recepción ya fue registrada o el resultado no es válido.");

    }

    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    @Transactional(readOnly=true)
    public List<Map<String,Object>> viajes(LocalDate dia) {
        return db.queryForList("""
            SELECT v.id,v.salida,v.estado_ruta,v.observacion_entrega,v.responsable_recepcion_id,vh.placa,coalesce(d.nombre,'Residencia') AS destino
            FROM viaje_transporte v JOIN vehiculo vh ON vh.id=v.vehiculo_id LEFT JOIN destino d ON d.id=v.destino_id
            WHERE v.salida >= :dia AND v.salida < :hasta AND v.estado <> 'CANCELADO' ORDER BY v.salida
            """,filtro(dia));
    }
    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    public void entregaTransporte(Long id,Long responsable,String estado,String motivo) {
        motivo=TextoSeguro.motivo(motivo);
        String actual=db.queryForObject("SELECT estado_ruta FROM viaje_transporte WHERE id=:id AND estado<>'CANCELADO' FOR UPDATE",Map.of("id",id),String.class);
        exigirPaso(actual,estado,false);
        if(responsable==null || responsablesViaje(id).stream().noneMatch(c->((Number)c.get("id")).longValue()==responsable))throw new IllegalArgumentException("Seleccione un responsable de este viaje.");
        db.update("""
            UPDATE viaje_transporte SET estado_ruta=:estado,observacion_entrega=:motivo,responsable_recepcion_id=:responsable,
              entregado_en=CASE WHEN :estado IN ('ENTREGADO','CON_NOVEDAD') THEN localtimestamp ELSE entregado_en END,
              estado=CASE WHEN :estado='ENTREGADO' THEN 'REALIZADO' ELSE estado END WHERE id=:id
            """,Map.of("id",id,"estado",estado,"motivo",motivo,"responsable",responsable));
        eventosViaje(id,"TRANSPORTE: "+estado,motivo);
        var datos=db.queryForMap("SELECT v.salida::date AS dia,vh.placa FROM viaje_transporte v JOIN vehiculo vh ON vh.id=v.vehiculo_id WHERE v.id=:id",Map.of("id",id));
        guardarResumen(datos.get("dia").toString(),"TRANSPORTE",id,datos.get("placa").toString(),responsable,estado,motivo);
    }

    public List<Map<String,Object>> responsablesViaje(Long id){return db.queryForList("SELECT DISTINCT c.id,c.nombres || ' ' || c.apellidos AS nombre FROM viaje_pasajero vp JOIN colaborador c ON c.id=vp.colaborador_id WHERE vp.viaje_id=:id ORDER BY nombre",Map.of("id",id));}
    private void guardarResumen(String dia,String tipo,Long id,String descripcion,Long responsable,String estado,String motivo){
        String nombre=db.queryForObject("SELECT nombres || ' ' || apellidos FROM colaborador WHERE id=:id",Map.of("id",responsable),String.class);
        db.update("INSERT INTO resumen_recepcion(dia,tipo,referencia_id,descripcion,responsable,resultado,motivo,registrado_por) VALUES(:dia::date,:tipo,:id,:descripcion,:responsable,:estado,:motivo,:actor)",Map.of("dia",dia,"tipo",tipo,"id",id,"descripcion",descripcion,"responsable",nombre,"estado",estado,"motivo",motivo,"actor",usuario.principal().getUsername()));
    }
    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    public List<Map<String,Object>> resumenAlimentos(LocalDate dia) {
        return db.queryForList("SELECT * FROM resumen_recepcion WHERE dia=:dia AND tipo='ALIMENTACION' ORDER BY recibido_en",Map.of("dia",dia));
    }
    @Transactional(readOnly=true)
    public List<Map<String,Object>> resumenRecepcion(LocalDate dia){return db.queryForList("SELECT * FROM resumen_recepcion WHERE dia=:dia ORDER BY recibido_en",Map.of("dia",dia));}
    @PreAuthorize("hasRole('ADMIN')")
    public void editarArea(Long id,String nombre,String motivo){
        motivo=TextoSeguro.motivo(motivo);nombre=nombre==null?"":nombre.trim();
        if(nombre.isBlank() || nombre.length()>80 || !nombre.matches("[\\p{L}0-9 ()/.-]+"))throw new IllegalArgumentException("Indique un nombre válido de hasta 80 caracteres.");
        db.getJdbcTemplate().execute("LOCK TABLE area IN SHARE ROW EXCLUSIVE MODE");
        if(db.queryForObject("SELECT count(*) FROM area WHERE lower(trim(nombre))=lower(:nombre) AND id<>:id",Map.of("nombre",nombre,"id",id),Integer.class)>0)throw new IllegalArgumentException("Ya existe un área con ese nombre.");
        if(db.update("UPDATE area SET nombre=:nombre WHERE id=:id",Map.of("nombre",nombre,"id",id))!=1)throw new IllegalArgumentException("El área no existe.");
        evento(id,"area",id,"EDITAR ÁREA",motivo);
    }
    private void eventosViaje(Long id,String evento,String motivo) {
        var areas=db.queryForList("SELECT DISTINCT c.area_id FROM viaje_pasajero vp JOIN colaborador c ON c.id=vp.colaborador_id WHERE vp.viaje_id=:id",Map.of("id",id),Long.class);
        if(areas.isEmpty()) evento(null,"viaje_transporte",id,evento,motivo);
        for(Long area:areas) evento(area,"viaje_transporte",id,evento,motivo);
    }
    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    public void eliminarLista(Long id,String motivo) {
        motivo=TextoSeguro.motivo(motivo); eventosLista(id,"LISTA ELIMINADA",motivo); alimentacion.eliminarLista(id);
    }
    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    public void eliminarViaje(Long id,String motivo) {
        motivo=TextoSeguro.motivo(motivo); eventosViaje(id,"VIAJE ELIMINADO",motivo); transporte.eliminarViaje(id);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly=true)
    public List<Map<String,Object>> parametros() {
        return db.queryForList("SELECT * FROM parametro_laboral ORDER BY clave,vigencia_desde DESC",Map.of());
    }
    @PreAuthorize("hasRole('ADMIN')")
    public void parametro(String clave,BigDecimal valor,LocalDate desde,String motivo) {
        motivo=TextoSeguro.motivo(motivo);
        if(desde==null || desde.isBefore(LocalDate.now()) || valor==null || valor.signum()<0 || valor.scale()>4
            || valor.compareTo(new BigDecimal("9999999999"))>0)
            throw new IllegalArgumentException("Indique una vigencia desde hoy y un valor no negativo con hasta cuatro decimales.");
        if(!clave.matches("[A-Z0-9_]{1,80}")) throw new IllegalArgumentException("Parámetro no válido.");
        var filas=db.queryForList("SELECT * FROM parametro_laboral WHERE clave=:clave ORDER BY vigencia_desde FOR UPDATE",Map.of("clave",clave));
        if(filas.isEmpty()) throw new IllegalArgumentException("El parámetro no existe.");
        if((clave.contains("HORAS") || clave.contains("TOPE")) && valor.signum()==0)
            throw new IllegalArgumentException("Las horas y topes deben ser mayores que cero.");
        var f=new HashMap<String,Object>();f.put("clave",clave);f.put("valor",valor);f.put("desde",desde);f.put("actor",usuario.principal().getUsername());
        var mismo=filas.stream().filter(r -> r.get("vigencia_desde").toString().equals(desde.toString())).findFirst();
        if(mismo.isPresent()) {
            db.update("UPDATE parametro_laboral SET valor=:valor,aprobado_por=:actor WHERE clave=:clave AND vigencia_desde=:desde",f);
        } else {
            LocalDate hasta=null;
            for(var r:filas) {
                LocalDate inicio=LocalDate.parse(r.get("vigencia_desde").toString());
                LocalDate fin=r.get("vigencia_hasta")==null ? null : LocalDate.parse(r.get("vigencia_hasta").toString());
                if(inicio.isAfter(desde)) { if(hasta==null || inicio.minusDays(1).isBefore(hasta)) hasta=inicio.minusDays(1); }
                else if(fin==null || !fin.isBefore(desde)) {
                    hasta=fin;
                    db.update("UPDATE parametro_laboral SET vigencia_hasta=:hasta WHERE id=:id",Map.of("hasta",desde.minusDays(1),"id",r.get("id")));
                }
            }
            f.put("hasta",hasta);f.put("descripcion",filas.get(0).get("descripcion"));
            db.update("INSERT INTO parametro_laboral(clave,valor,descripcion,vigencia_desde,vigencia_hasta,aprobado_por) VALUES(:clave,:valor,:descripcion,:desde,:hasta,:actor)",f);
        }
        evento(null,"parametro_laboral",null,"PARÁMETRO: "+clave,motivo);
        auditoria.registrar(com.mardique.programacion.audit.RegistroAuditoria.de(
            com.mardique.programacion.audit.AccionAuditada.EDITAR,
            com.mardique.programacion.audit.EntidadAuditada.PARAMETRO_LABORAL)
            .anterior(Map.of("clave",clave,"vigencias",filas.stream().map(r -> Map.of(
                "desde",r.get("vigencia_desde").toString(),"valor",r.get("valor"))).toList()))
            .nuevo(Map.of("clave",clave,"valor",valor,"desde",desde.toString())).motivo(motivo));
    }
}
