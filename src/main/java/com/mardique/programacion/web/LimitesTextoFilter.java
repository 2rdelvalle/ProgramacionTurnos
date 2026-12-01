package com.mardique.programacion.web;

import java.io.IOException;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Límites del lado del servidor, también para peticiones que omiten el HTML. */
@Component
public class LimitesTextoFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request,HttpServletResponse response,FilterChain chain)
            throws ServletException,IOException {
        for(var entrada:request.getParameterMap().entrySet()) {
            String nombre=entrada.getKey();
            if(nombre.equals("_csrf")) continue;
            int max=limite(nombre);
            for(String valor:entrada.getValue()) {
                if(valor==null) continue;
                if(valor.length()>max || !caracteresPermitidos(nombre,valor)) {
                    response.setStatus(400);response.setContentType("text/html;charset=UTF-8");
                    response.getWriter().write("<!doctype html><html lang='es'><meta name='viewport' content='width=device-width,initial-scale=1'><title>Revise el formulario</title><main><h1>Revise el texto ingresado</h1><p>Uno de los campos supera su longitud máxima o contiene etiquetas o caracteres no permitidos. Vuelva al formulario y corrija el texto.</p><a href='javascript:history.back()'>Volver al formulario</a></main></html>");
                    return;
                }
            }
        }
        chain.doFilter(request,response);
    }
    public static boolean caracteresPermitidos(String nombre, String valor) {
        String campo=nombre.substring(nombre.lastIndexOf('.')+1).toLowerCase(java.util.Locale.ROOT);
        if(java.util.Set.of("password","clave","claveactual","clavenueva","confirmacion").contains(campo)) return true;
        if(campo.equals("email") || campo.equals("correo")) return valor.matches("[a-zA-Z0-9@._+\\-]*");
        if(campo.equals("nombres") || campo.equals("apellidos")) return valor.matches("[\\p{L}\\p{M} ]*");
        if(campo.equals("documento")) return valor.matches("[a-zA-Z0-9]*");
        return valor.matches("[\\p{L}\\p{M}\\p{N} \\t\\r\\n.,:()/+_\\-]*");
    }
    public static int limite(String nombre) {
        String campo=nombre.substring(nombre.lastIndexOf('.')+1).toLowerCase(java.util.Locale.ROOT);
        // Los formularios de colaborador tienen validación detallada y repintan los datos.
        return switch(campo) {
            case "nombres","apellidos" -> 120;
            case "documento" -> 30;
            case "nombre" -> 80;
            case "codigo" -> 30;
            case "celular","telefono","telefonoconductor" -> 20;
            case "placa" -> 10;
            case "conductor","proveedor","zona" -> 120;
            case "descripcion" -> 255;
            case "observacion" -> 255;
            case "identificador" -> 40;
            case "lugarresidencia" -> 160;
            case "ubicacionresidencia" -> 255;
            case "direccion","referencia" -> 200;
            case "referenciaevento" -> 100;
            case "username","usuario" -> 60;
            case "password","clave","claveactual","clavenueva","confirmacion" -> 128;
            case "q" -> 100;
            case "nombrecompleto" -> 120;
            case "email","correo" -> 254;
            default -> 500;
        };
    }
}
