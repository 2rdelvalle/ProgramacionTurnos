package com.mardique.programacion.web;

import java.io.IOException;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Intercepta límites multipart incluso cuando CSRF dispara el parseo antes de MVC. */
@Component @Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class LimiteFotoFilter extends OncePerRequestFilter {
    @Override protected boolean shouldNotFilter(HttpServletRequest r) {
        return !"POST".equals(r.getMethod()) || !"/sistemas/areas/foto".equals(r.getServletPath());
    }
    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
            throws IOException,ServletException {
        if(req.getContentLengthLong()>11L*1024*1024){rechazar(req,res);return;}
        try {chain.doFilter(req,res);}
        catch(ServletException|RuntimeException e) {
            boolean limite=false;
            for(Throwable causa=e;causa!=null;causa=causa.getCause()) {
                String nombre=causa.getClass().getSimpleName();
                if(nombre.equals("FileSizeLimitExceededException") || nombre.equals("SizeLimitExceededException")
                        || nombre.equals("MaxUploadSizeExceededException")){limite=true;break;}
            }
            if(!limite || res.isCommitted())throw e;
            rechazar(req,res);
        }
    }
    private void rechazar(HttpServletRequest req,HttpServletResponse res) {
        res.resetBuffer();res.setStatus(303);
        res.setHeader("Location",req.getContextPath()+"/sistemas/usuarios?errorFoto=tamano");
    }
}
