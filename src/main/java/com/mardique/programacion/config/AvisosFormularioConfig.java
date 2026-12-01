package com.mardique.programacion.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.*;
import org.springframework.web.servlet.*;
import org.springframework.web.servlet.support.RequestContextUtils;
import jakarta.servlet.http.*;

/** Confirma únicamente POST completados que redirigen sin un error de negocio. */
@Configuration
public class AvisosFormularioConfig implements WebMvcConfigurer {
    @Override public void addInterceptors(InterceptorRegistry registro) {
        registro.addInterceptor(new HandlerInterceptor() {
            @Override public void postHandle(HttpServletRequest req,HttpServletResponse res,Object handler,ModelAndView vista) {
                if(!"POST".equals(req.getMethod()) || vista==null || vista.getViewName()==null
                    || !vista.getViewName().startsWith("redirect:") || vista.getViewName().contains("/login")
                    || res.getStatus()>=400)return;
                var flash=RequestContextUtils.getOutputFlashMap(req);
                if(!flash.containsKey("error") && !flash.containsKey("mensaje") && !vista.getModel().containsKey("error"))
                    flash.put("mensaje","Operación completada correctamente.");
            }
        });
    }
}
