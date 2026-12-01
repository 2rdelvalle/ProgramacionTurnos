package com.mardique.programacion.web;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import com.mardique.programacion.security.UsuarioPrincipal;

/**
 * Datos que todas las pantallas necesitan y que no vale la pena pedir en cada
 * controlador.
 *
 * <p>El principal se expone como {@code principalActual} para que la barra
 * lateral y la barra superior no dependan de Spring Security por cada
 * plantilla.
 */
@lombok.RequiredArgsConstructor
@ControllerAdvice
public class ContextoVista {
    private final org.springframework.jdbc.core.JdbcTemplate db;
    @ModelAttribute("identidadLateral")
    java.util.Map<String,Object> identidad(@AuthenticationPrincipal UsuarioPrincipal p) {
        if(p==null)return java.util.Map.of("nombre","","foto",0L,"coordinador",false);
        boolean coord=!p.tieneRol(com.mardique.programacion.domain.TipoUsuarioRol.TALENTO_HUMANO) && !p.tieneRol(com.mardique.programacion.domain.TipoUsuarioRol.ADMIN) && (p.tieneRol(com.mardique.programacion.domain.TipoUsuarioRol.COORD_AREA)||p.tieneRol(com.mardique.programacion.domain.TipoUsuarioRol.COORD_OPERACIONES));
        var areas=p.areaIds().isEmpty()?java.util.List.<java.util.Map<String,Object>>of():db.queryForList("SELECT id,nombre,foto_png IS NOT NULL AS foto FROM area WHERE id IN ("+String.join(",",java.util.Collections.nCopies(p.areaIds().size(),"?"))+") ORDER BY nombre",p.areaIds().toArray());
        String nombre=coord?"COORD "+areas.stream().map(a->a.get("nombre").toString().toUpperCase(java.util.Locale.forLanguageTag("es"))).collect(java.util.stream.Collectors.joining(" / ")):p.nombreCompleto();
        Long foto=areas.stream().filter(a->Boolean.TRUE.equals(a.get("foto"))).map(a->((Number)a.get("id")).longValue()).findFirst().orElse(0L);
        return java.util.Map.of("nombre",nombre,"foto",foto,"coordinador",coord);
    }


	@ModelAttribute("principalActual")
	UsuarioPrincipal principalActual(@AuthenticationPrincipal UsuarioPrincipal principal) {
		return principal;
	}
}
