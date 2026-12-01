package com.mardique.programacion.security;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.web.filter.OncePerRequestFilter;

/** Límite local por dirección de conexión. No confía en X-Forwarded-For del cliente. */
public class LimiteAccesoFilter extends OncePerRequestFilter {
    private record Ventana(long inicio, int intentos) {}
    private final Map<String,Ventana> ventanas=new HashMap<>();
    private final int maximo;
    public LimiteAccesoFilter() {this(20);}
    public LimiteAccesoFilter(int maximo) {this.maximo=Math.max(1,maximo);}
    synchronized boolean admitir(String direccion,long ahora) {
        ventanas.entrySet().removeIf(e -> ahora-e.getValue().inicio() >= 60_000);
        Ventana anterior=ventanas.get(direccion);
        if (anterior==null) {
            if(ventanas.size()>=10_000) return false;
            ventanas.put(direccion,new Ventana(ahora,1));return true;
        }
        if(anterior.intentos()>=maximo) return false;
        ventanas.put(direccion,new Ventana(anterior.inicio(),anterior.intentos()+1));return true;
    }
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
            throws ServletException,IOException {
        if(req.getMethod().equals("POST") && req.getRequestURI().equals(req.getContextPath()+"/login") && !admitir(req.getRemoteAddr(),System.currentTimeMillis())) {
            res.setStatus(429);res.setHeader("Retry-After","60");res.setContentType("text/html;charset=UTF-8");
            res.getWriter().write("<!doctype html><html lang='es'><meta name='viewport' content='width=device-width,initial-scale=1'><title>Espere un momento</title><h1>Demasiados intentos de acceso</h1><p>Espere un minuto antes de volver a ingresar.</p><a href='login'>Volver al acceso</a></html>");return;
        }
        if(req.getMethod().equals("POST") && req.getRequestURI().equals(req.getContextPath()+"/login")) {
            String usuario=req.getParameter("username"),clave=req.getParameter("password");
            if(usuario==null || usuario.length()>60 || clave==null || clave.length()>128) {
                res.setStatus(303);res.setHeader("Location",req.getContextPath()+"/login?error");return;
            }
        }
        chain.doFilter(req,res);
    }
}
