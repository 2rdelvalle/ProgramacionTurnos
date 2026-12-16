package com.mardique.programacion.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import com.mardique.programacion.service.SeguimientoOperativoService;
import lombok.RequiredArgsConstructor;

@Controller
@RequiredArgsConstructor
public class SeguimientoOperativoController {
    private final SeguimientoOperativoService seguimiento;
    private final com.mardique.programacion.service.ProgramacionService programacion;
    private final com.mardique.programacion.service.ActualizacionesAreaService actualizaciones;

    private final com.mardique.programacion.service.EstadosAvisoService estadosAvisos;

    @GetMapping("/programaciones/estado-avisos")
    @ResponseBody
    @PreAuthorize("isAuthenticated()")
    public Map<String,String> estadoAvisos(@RequestParam List<Long> ids) {
        if (ids.isEmpty() || ids.size() > 100) throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST);
        return estadosAvisos.consultar(ids);
    }

    @GetMapping("/programaciones/dia")
    public String dia(@RequestParam(required=false) LocalDate dia,Model m) {
        dia=dia==null ? LocalDate.now() : dia; m.addAttribute("dia",dia);
        var filas = seguimiento.dia(dia);
        Map<String,String> estados = new HashMap<>();
        for (var fila : filas) {
            if (fila.get("notificacion") != null) estados.put(fila.get("id").toString(),fila.get("notificacion").toString());
        }
        m.addAttribute("estadosSms", estados);
        m.addAttribute("filas", filas);
        return "seguimiento-dia";
    }

    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    @PostMapping("/programaciones/dia/notificar-todos")
    public String notificarTodos(@RequestParam LocalDate dia,RedirectAttributes r) {
        int enviadas=0,fallidas=0;
        for(var fila:seguimiento.dia(dia)) {
            if(!Set.of("APROBADA","AJUSTADA").contains(fila.get("estado")))continue;
            try {programacion.notificar(((Number)fila.get("id")).longValue());enviadas++;}
            catch(com.mardique.programacion.notification.NotificacionSmsPort.SinConexion e){r.addFlashAttribute("error",e.getMessage());break;}
            catch(IllegalArgumentException|IllegalStateException|com.mardique.programacion.service.TransicionNoValidaException e){fallidas++;}
        }
        if(enviadas>0)r.addFlashAttribute("mensaje",enviadas+" notificaciones del día quedaron en cola de envío.");
        if(fallidas>0 && !r.getFlashAttributes().containsKey("error"))r.addFlashAttribute("error",fallidas+" turnos no pudieron notificarse. Revise sus datos y vuelva a intentar.");
        if(enviadas==0 && fallidas==0 && !r.getFlashAttributes().containsKey("error"))r.addFlashAttribute("mensaje","No hay turnos aprobados pendientes de notificar para este día.");
        return "redirect:/programaciones/dia?dia="+dia;
    }
    @GetMapping("/notificaciones/area")
    public String notificaciones(@RequestParam(required=false) LocalDate dia,Model m) {
        dia=dia==null ? LocalDate.now() : dia; m.addAttribute("dia",dia);
        m.addAttribute("filas",seguimiento.notificaciones(dia));
        m.addAttribute("actualizaciones",actualizaciones.listar(null,50));
        m.addAttribute("esCoordinador",actualizaciones.coordinador());
        m.addAttribute("propuestas",seguimiento.pendientesRevision(500)); return "notificaciones-area";
    }
    @GetMapping("/notificaciones/historial")
    public String historialNotificaciones(@RequestParam(required=false) LocalDate desde,@RequestParam(required=false) LocalDate hasta,@RequestParam(defaultValue="") String q,@RequestParam(defaultValue="0") int pagina,Model m){
        pagina=Math.max(0,Math.min(10000,pagina));var filas=actualizaciones.historial(desde,hasta,q,pagina);
        m.addAttribute("actualizaciones",filas.stream().limit(25).toList());m.addAttribute("siguiente",filas.size()>25);m.addAttribute("pagina",pagina);
        m.addAttribute("desde",desde);m.addAttribute("hasta",hasta);m.addAttribute("q",q);return "notificaciones-historial";
    }
    @PostMapping("/notificaciones/recordar")
    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    public String recordar(RedirectAttributes redireccion) {
        int areas = actualizaciones.recordar();
        if (areas == 0) {
            redireccion.addFlashAttribute("error", "No hay coordinadores activos en las áreas disponibles.");
        } else {
            String destino = areas == 1 ? "1 área" : areas + " áreas";
            redireccion.addFlashAttribute("mensaje", "Recordatorio enviado a la campana de los encargados de " + destino + ".");
        }
        return "redirect:/notificaciones/area";
    }
    @PostMapping("/notificaciones/leidas")
    public String leidas(RedirectAttributes r){actualizaciones.marcarLeidas();r.addFlashAttribute("mensaje","Actualizaciones marcadas como leídas.");return "redirect:/notificaciones/area";}
    @PostMapping("/notificaciones/leidas/rapido") @ResponseBody
    public Map<String,Object> leidasRapido(){actualizaciones.marcarLeidas();return Map.of("ok",true);}
    @GetMapping("/notificaciones/resumen")
    @ResponseBody
    public Map<String,Object> resumen(@RequestParam(required=false) Long despues, jakarta.servlet.http.HttpServletResponse respuesta) {
        respuesta.setHeader("Cache-Control","no-store, no-cache, must-revalidate");
        Map<String,Object> datos=new HashMap<>(actualizaciones.avisos(despues));
        datos.put("total",actualizaciones.pendientes());
        datos.put("recientes",actualizaciones.listar(null,8));
        datos.put("coordinador",true);
        return datos;
    }
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/incidencias")
    public String incidencias(@RequestParam(required=false) LocalDate dia,Model m) {
        dia=dia==null ? LocalDate.now() : dia;m.addAttribute("dia",dia);
        m.addAttribute("eventos",seguimiento.incidencias(dia));return "incidencias";
    }
    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    @GetMapping("/colaboradores/gestion")
    public String personal(Model m) {return "redirect:/colaboradores";}
    @PostMapping("/colaboradores/{id}/estado")
    public String estado(@PathVariable Long id,@RequestParam boolean activo,@RequestParam(required=false) LocalDate hasta,
            @RequestParam String motivo,RedirectAttributes r) {
        return ejecutar(r,"/colaboradores/"+id+"/editar",()->seguimiento.estadoColaborador(id,activo,hasta,motivo));
    }
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/catalogos/cargo/editar")
    public String editarCargo(@RequestParam Long id,@RequestParam String nombre,@RequestParam String motivo,RedirectAttributes r){return ejecutar(r,"/catalogos/organizacion",()->seguimiento.editarCargo(id,nombre,motivo));}
    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    @PostMapping("/colaboradores/{id}/retiro")
    public String retiro(@PathVariable Long id,@RequestParam LocalDate fechaRetiro,@RequestParam String motivo,RedirectAttributes r){return ejecutar(r,"/colaboradores/"+id+"/editar",()->seguimiento.retirarColaborador(id,fechaRetiro,motivo));}
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/catalogos/area/editar")
    public String editarArea(@RequestParam Long id,@RequestParam String nombre,@RequestParam String motivo,RedirectAttributes r){return ejecutar(r,"/catalogos/organizacion",()->seguimiento.editarArea(id,nombre,motivo));}
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/catalogos/organizacion")
    public String catalogos(Model m) {m.addAttribute("areas",seguimiento.catalogo("area"));m.addAttribute("cargos",seguimiento.catalogo("cargo"));return "catalogos-organizacion";}
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/catalogos/{tipo}/baja")
    public String bajaSeleccionada(@PathVariable String tipo,@RequestParam Long id,@RequestParam String motivo,RedirectAttributes r) {
        return ejecutar(r,"/catalogos/organizacion",()->seguimiento.bajaCatalogo(tipo,id,motivo));
    }
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/catalogos/{tipo}/{id}/baja")
    public String baja(@PathVariable String tipo,@PathVariable Long id,@RequestParam String motivo,RedirectAttributes r) {
        return ejecutar(r,"/catalogos/organizacion",()->seguimiento.bajaCatalogo(tipo,id,motivo));
    }
    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    @GetMapping("/entregas")
    public String entregas(@RequestParam(required=false) LocalDate dia,@RequestParam(required=false) Long lista,Model m) {
        LocalDate fecha=dia==null ? LocalDate.now():dia;
        var listas=seguimiento.listas(fecha);
        var seleccionLista=listas.stream().filter(l -> Objects.equals(((Number)l.get("id")).longValue(),lista)).findFirst().orElse(null);
        m.addAttribute("dia",fecha);m.addAttribute("listas",listas);
        m.addAttribute("listaSeleccionada",seleccionLista);
        var resumen=seguimiento.resumenAlimentos(fecha);
        m.addAttribute("resumen",resumen);
        m.addAttribute("conNovedad",resumen.stream().filter(r->"CON_NOVEDAD".equals(r.get("resultado"))).count());
        m.addAttribute("responsables",seleccionLista==null ? List.of() : seguimiento.responsables(lista));
        return "entregas";
    }
    @PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
    @GetMapping("/entregas/historial")
    public String historialRecepcion(@RequestParam(required=false) LocalDate dia,Model m) {
        LocalDate hoy=LocalDate.now(java.time.ZoneId.of("America/Bogota"));
        LocalDate fecha=dia==null ? hoy.minusDays(1):dia;
        var resumen=seguimiento.resumenAlimentos(fecha);
        m.addAttribute("dia",fecha);
        m.addAttribute("hoy",hoy);
        m.addAttribute("resumen",resumen);
        m.addAttribute("conNovedad",resumen.stream().filter(r->"CON_NOVEDAD".equals(r.get("resultado"))).count());
        return "entregas-historial";
    }
    @PostMapping("/entregas/alimentacion/{id}")
    public String comida(@PathVariable Long id,@RequestParam Long responsable,@RequestParam String estado,
            @RequestParam String motivo,@RequestParam LocalDate dia,RedirectAttributes r) {
        return ejecutar(r,"/entregas?dia="+dia+"&lista="+id,()->seguimiento.entregaAlimentacion(id,responsable,estado,motivo));
    }
    @PostMapping("/entregas/transporte/{id}")
    public String viaje(@PathVariable Long id,@RequestParam Long responsable,@RequestParam String estado,@RequestParam String motivo,
            @RequestParam LocalDate dia,RedirectAttributes r) {
        return ejecutar(r,"/entregas?dia="+dia+"&viaje="+id,()->seguimiento.entregaTransporte(id,responsable,estado,motivo));
    }
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/sistemas/parametros")
    public String parametros(@RequestParam(required=false) String clave,Model m) {
        var filas=seguimiento.parametros();
        Map<String,String> opciones=new LinkedHashMap<>();
        filas.forEach(p -> opciones.put((String)p.get("clave"),nombreParametro((String)p.get("clave"))));
        String seleccion=opciones.containsKey(clave) ? clave : opciones.keySet().stream().findFirst().orElse("");
        var historial=filas.stream().filter(p -> seleccion.equals(p.get("clave"))).toList();
        var hoy=LocalDate.now();
        var actual=historial.stream().filter(p -> !LocalDate.parse(p.get("vigencia_desde").toString()).isAfter(hoy)
            && (p.get("vigencia_hasta")==null || !LocalDate.parse(p.get("vigencia_hasta").toString()).isBefore(hoy))).findFirst().orElse(null);
        m.addAttribute("opciones",opciones);m.addAttribute("claveSeleccionada",seleccion);
        m.addAttribute("historial",historial);m.addAttribute("actual",actual);
        m.addAttribute("porcentaje",esPorcentaje(seleccion));
        m.addAttribute("valorActual",actual==null ? null : ((BigDecimal)actual.get("valor")).multiply(esPorcentaje(seleccion)?new BigDecimal("100"):BigDecimal.ONE).stripTrailingZeros().toPlainString());
        m.addAttribute("hoy",hoy);return "parametros";
    }
    private static boolean esPorcentaje(String clave) {return clave.startsWith("RECARGO_") || clave.equals("UMBRAL_NIVELACION");}
    private static String nombreParametro(String clave) {
        return switch(clave) {
            case "RECARGO_EXTRA_DIURNA" -> "Hora extra diurna · recargo";
            case "RECARGO_EXTRA_NOCTURNA" -> "Hora extra nocturna · recargo";
            case "RECARGO_EXTRA_DOMINICAL_DIURNA" -> "Domingos y festivos · extra diurna";
            case "RECARGO_EXTRA_DOMINICAL_NOCTURNA" -> "Domingos y festivos · extra nocturna";
            case "HORAS_MENSUALES_REFERENCIA" -> "Horas mensuales para calcular el valor de una hora";
            case "TOPE_HORAS_EXTRA_DIA" -> "Máximo de horas extra por día";
            case "TOPE_HORAS_EXTRA_SEMANA" -> "Máximo de horas extra por semana";
            case "UMBRAL_NIVELACION" -> "Margen de horas para alertar sobre nivelación";
            default -> clave.replace('_',' ').toLowerCase(java.util.Locale.forLanguageTag("es"));
        };
    }
    @PostMapping("/sistemas/parametros")
    public String parametro(@RequestParam String clave,@RequestParam BigDecimal valorVisible,@RequestParam LocalDate desde,
            @RequestParam String motivo,RedirectAttributes r) {
        return ejecutar(r,"/sistemas/parametros?clave="+java.net.URLEncoder.encode(clave,java.nio.charset.StandardCharsets.UTF_8),
            ()->seguimiento.parametro(clave,esPorcentaje(clave)?valorVisible.movePointLeft(2):valorVisible,desde,motivo));
    }
    private String ejecutar(RedirectAttributes r,String destino,Runnable accion) {
        try {accion.run();r.addFlashAttribute("mensaje","Cambio guardado. El motivo quedó registrado en Incidencias.");}
        catch(IllegalArgumentException | IllegalStateException e) {r.addFlashAttribute("error",e.getMessage());}
        return "redirect:"+destino;
    }
}
