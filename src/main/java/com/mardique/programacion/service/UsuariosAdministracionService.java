package com.mardique.programacion.service;

import java.util.*;
import com.mardique.programacion.domain.TipoUsuarioRol;
import com.mardique.programacion.security.ActualUsuario;
import com.mardique.programacion.audit.*;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service @RequiredArgsConstructor @PreAuthorize("hasRole('ADMIN')") @Transactional
public class UsuariosAdministracionService {
    private final JdbcTemplate db;
    private final PasswordEncoder encoder;
    private final ActualUsuario actual;
    private final AuditoriaService auditoria;
    @Transactional(readOnly=true)
    public List<Map<String,Object>> usuarios() {
        return db.queryForList("SELECT id,username,nombre_completo,activo FROM usuario WHERE eliminado=false ORDER BY username");
    }
    @Transactional(readOnly=true)
    public Map<String,Object> detalle(Long id) {
        var filas=db.queryForList("SELECT id,username,nombre_completo,activo FROM usuario WHERE id=? AND eliminado=false",id);
        if(filas.isEmpty())throw new NoSuchElementException("El usuario no existe.");
        var fila=filas.getFirst();
        fila.put("roles",db.queryForList("SELECT rol FROM usuario_rol WHERE usuario_id=?",String.class,id));
        fila.put("areas",db.queryForList("SELECT area_id FROM usuario_area WHERE usuario_id=?",Long.class,id));
        return fila;
    }
    @Transactional(readOnly=true)
    public List<Map<String,Object>> areas() {return db.queryForList("SELECT id,nombre,activa FROM area ORDER BY nombre");}

    public Long guardar(Long id,String username,String nombre,boolean activo,List<TipoUsuarioRol> roles,List<Long> areas,
            String nuevaClave,String confirmacion,String motivo) {
        motivo=TextoSeguro.motivo(motivo);
        username=username==null?"":username.trim();nombre=nombre==null?"":nombre.trim();
        if(!username.matches("[A-Za-z0-9][A-Za-z0-9._-]{2,59}"))throw new IllegalArgumentException("Usuario: de 3 a 60 caracteres; letras, números, punto, guion o guion bajo.");
        if(nombre.length()<3 || nombre.length()>160 || !nombre.matches("[\\p{L}\\p{M} .'-]+"))throw new IllegalArgumentException("Nombre: de 3 a 160 caracteres, usando letras y espacios.");
        Set<TipoUsuarioRol> seleccion=new HashSet<>(roles==null?List.of():roles);
        if(seleccion.contains(TipoUsuarioRol.NOMINA))throw new IllegalArgumentException("El rol Nómina fue retirado y no se puede asignar.");
        if(seleccion.contains(TipoUsuarioRol.AUDITOR))throw new IllegalArgumentException("El rol Auditor fue retirado.");
        Set<Long> alcance=new HashSet<>(areas==null?List.of():areas);
        if(seleccion.isEmpty() || seleccion.contains(null))throw new IllegalArgumentException("Seleccione al menos un rol.");
        if(alcance.contains(null) || alcance.size()>100)throw new IllegalArgumentException("La selección de áreas no es válida.");
        if(seleccion.contains(TipoUsuarioRol.COORD_AREA) && alcance.isEmpty() && seleccion.stream().noneMatch(TipoUsuarioRol::tieneAlcanceUniversal))
            throw new IllegalArgumentException("Asigne al menos un área al coordinador de área.");
        boolean cambiarClave=nuevaClave!=null && !nuevaClave.isEmpty();
        if(id==null && !cambiarClave)throw new IllegalArgumentException("Indique una contraseña para la nueva cuenta.");
        if(cambiarClave && (nuevaClave.codePointCount(0,nuevaClave.length())<12 || nuevaClave.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72
                || nuevaClave.isBlank() || nuevaClave.codePoints().anyMatch(Character::isISOControl)))
            throw new IllegalArgumentException("La contraseña debe tener al menos 12 caracteres y máximo 72 bytes, sin caracteres de control.");
        if(cambiarClave && !nuevaClave.equals(confirmacion))throw new IllegalArgumentException("Las contraseñas no coinciden.");
        // Serializa cambios de roles para que dos administradores no retiren al último ADMIN simultáneamente.
        db.execute("SELECT pg_advisory_xact_lock(741823)");
        Map<String,Object> anterior=id==null?Map.of():detalle(id);
        if(db.queryForObject("SELECT count(*) FROM usuario WHERE lower(username)=lower(?) AND (?::bigint IS NULL OR id<>?)",Integer.class,username,id,id)>0)
            throw new IllegalArgumentException("Ese nombre de usuario ya está registrado.");
        if(id!=null && id.equals(actual.principal().usuarioId()) && (!activo || !seleccion.contains(TipoUsuarioRol.ADMIN)))
            throw new IllegalArgumentException("No puede inactivar su propia cuenta ni retirarse el rol de Sistemas.");
        if(id!=null && (!activo || !seleccion.contains(TipoUsuarioRol.ADMIN)) && db.queryForObject("SELECT count(*) FROM usuario u JOIN usuario_rol r ON r.usuario_id=u.id WHERE u.activo=true AND r.rol='ADMIN' AND u.id<>?",Integer.class,id)==0)
            throw new IllegalArgumentException("Debe conservar al menos una cuenta activa de Sistemas.");
        for(Long area:alcance) {
            var filas=db.queryForList("SELECT activa FROM area WHERE id=?",area);
            if(filas.isEmpty() || (!Boolean.TRUE.equals(filas.getFirst().get("activa")) && !((List<?>)anterior.getOrDefault("areas",List.of())).contains(area)))
                throw new IllegalArgumentException("Seleccione áreas existentes y activas.");
        }
        if(id==null)id=db.queryForObject("INSERT INTO usuario(username,nombre_completo,password_hash,activo) VALUES(?,?,?,?) RETURNING id",Long.class,username,nombre,encoder.encode(nuevaClave),activo);
        else {
            db.update("UPDATE usuario SET username=?,nombre_completo=?,activo=?,version_sesion=version_sesion+1 WHERE id=?",username,nombre,activo,id);
            if(cambiarClave)db.update("UPDATE usuario SET password_hash=? WHERE id=?",encoder.encode(nuevaClave),id);
        }
        db.update("DELETE FROM usuario_rol WHERE usuario_id=?",id);
        db.update("DELETE FROM usuario_area WHERE usuario_id=?",id);
        for(var rol:seleccion)db.update("INSERT INTO usuario_rol(usuario_id,rol) VALUES(?,?)",id,rol.name());
        for(var area:alcance)db.update("INSERT INTO usuario_area(usuario_id,area_id) VALUES(?,?)",id,area);
        auditoria.registrarEnTransaccionActual(RegistroAuditoria.de(anterior.isEmpty()?AccionAuditada.CREAR:AccionAuditada.EDITAR,EntidadAuditada.USUARIO)
            .entidadId(id).anterior(anterior).nuevo(Map.of("username",username,"roles",seleccion,"areas",alcance,"activo",activo,"claveRestablecida",cambiarClave)).motivo(motivo));
        return id;
    }

    @SuppressWarnings("unchecked")
    public void clave(Long id,String clave,String confirmacion,String motivo) {
        var u=detalle(id);
        if(clave==null || clave.isBlank())throw new IllegalArgumentException("Indique la nueva contraseña.");
        guardar(id,(String)u.get("username"),(String)u.get("nombre_completo"),(Boolean)u.get("activo"),
          ((List<String>)u.get("roles")).stream().map(TipoUsuarioRol::valueOf).toList(),(List<Long>)u.get("areas"),clave,confirmacion,motivo);
    }
    @SuppressWarnings("unchecked")
    public void retirar(Long id,boolean eliminar,String motivo) {
        var u=detalle(id);
        guardar(id,(String)u.get("username"),(String)u.get("nombre_completo"),false,
          ((List<String>)u.get("roles")).stream().map(TipoUsuarioRol::valueOf).toList(),(List<Long>)u.get("areas"),"","",motivo);
        if(eliminar) {
          db.update("UPDATE usuario SET eliminado=true WHERE id=?",id);
          auditoria.registrarEnTransaccionActual(RegistroAuditoria.de(AccionAuditada.EDITAR,EntidadAuditada.USUARIO).entidadId(id).anterior(u).nuevo(Map.of("eliminado",true)).motivo(motivo));
        }
    }
}
