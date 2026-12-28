package com.mardique.programacion.security;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.filter.OncePerRequestFilter;

final class InactividadFilter extends OncePerRequestFilter {
    private final long limite;
    private static final long GRACIA_EDICION = Duration.ofMinutes(6).toMillis();
    InactividadFilter(Duration limite) {
        this.limite = limite.toMillis();
        if (this.limite < 60000) throw new IllegalArgumentException("Inactividad mínima de un minuto");
    }
    void iniciar(HttpSession sesion) {
        sesion.setMaxInactiveInterval(Math.toIntExact((limite+999)/1000));
        sesion.setAttribute("actividadHasta", System.currentTimeMillis()+limite);
        sesion.setAttribute("actividadGrupo", UUID.randomUUID().toString());
    }
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain cadena)
            throws ServletException, IOException {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        var sesion = req.getSession(false);
        if (sesion != null && auth != null && auth.getPrincipal() instanceof UsuarioPrincipal) {
            boolean pulso = req.getMethod().equals("POST") && req.getRequestURI().equals(req.getContextPath()+"/sesion/actividad");
            synchronized (org.springframework.web.util.WebUtils.getSessionMutex(sesion)) {
                Long hasta = (Long)sesion.getAttribute("actividadHasta");
                long ahora = System.currentTimeMillis();
                req.setAttribute("actividadAhora", ahora);
                if (hasta == null) {
                    hasta = sesion.getCreationTime()+limite;
                    sesion.setAttribute("actividadHasta", hasta);
                    sesion.setAttribute("actividadGrupo", UUID.randomUUID().toString());
                }
                if (ahora >= hasta) {
                    new SecurityContextLogoutHandler().logout(req,res,auth);
                    if (pulso) res.setStatus(401);
                    else res.sendRedirect(req.getContextPath()+"/login?expirado");
                    return;
                }
                if (pulso || "navigate".equals(req.getHeader("Sec-Fetch-Mode")) && "?1".equals(req.getHeader("Sec-Fetch-User"))) {
                    boolean editando = pulso && "true".equals(req.getParameter("editando"));
                    long plazo = limite + (editando ? GRACIA_EDICION : 0);
                    long aviso = ahora + (editando ? limite : limite - 30000);
                    sesion.setMaxInactiveInterval(Math.toIntExact((plazo+999)/1000));
                    sesion.setAttribute("actividadHasta", ahora+plazo);
                    sesion.setAttribute("actividadAviso", aviso);
                    res.setHeader("X-Aviso-Inactividad", Long.toString(aviso));
                }
            }
        }
        cadena.doFilter(req,res);
    }
}
