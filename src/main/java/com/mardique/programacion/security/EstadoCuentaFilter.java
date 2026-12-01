package com.mardique.programacion.security;

import java.io.IOException;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

/** Revoca sesiones de cuentas inactivadas o cuya contraseña haya cambiado. */
public class EstadoCuentaFilter extends OncePerRequestFilter {
    private final JdbcTemplate db;
    public EstadoCuentaFilter(JdbcTemplate db) {this.db=db;}
    @Override protected boolean shouldNotFilter(HttpServletRequest r) {
        return r.getServletPath().matches("/(css|js|vendor|images)/.*");
    }
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
            throws IOException,ServletException {
        var auth=SecurityContextHolder.getContext().getAuthentication();
        if(auth!=null && auth.getPrincipal() instanceof UsuarioPrincipal principal) {
            var cuenta=db.queryForList("SELECT activo,password_hash,version_sesion FROM usuario WHERE id=?",principal.usuarioId());
            if(cuenta.isEmpty() || !Boolean.TRUE.equals(cuenta.get(0).get("activo")) || !java.util.Objects.equals(principal.getPassword(),cuenta.get(0).get("password_hash"))
                    || principal.versionSesion()!=((Number)cuenta.get(0).get("version_sesion")).longValue()) {
                new SecurityContextLogoutHandler().logout(req,res,auth);
                res.setStatus(303);res.setHeader("Location",req.getContextPath()+"/login?expirado");return;
            }
        }
        chain.doFilter(req,res);
    }
}
