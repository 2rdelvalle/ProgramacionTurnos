package com.mardique.programacion.web;
import java.time.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import com.mardique.programacion.service.PanelEquipoService;
@Controller @RequiredArgsConstructor
public class PanelEquipoController {
 private final PanelEquipoService panel;
 @GetMapping("/mi-equipo") public String equipo(@RequestParam(required=false) LocalDate mes,@RequestParam(required=false) Long colaborador,Model m){mes=mes==null?LocalDate.now(ZoneId.of("America/Bogota")):mes;var filas=panel.equipo(mes);m.addAttribute("mes",mes);m.addAttribute("equipo",filas);m.addAttribute("persona",filas.stream().filter(f->((Number)f.get("id")).longValue()==(colaborador==null?-1:colaborador)).findFirst().orElse(null));m.addAttribute("historial",colaborador==null?java.util.List.of():panel.historial(colaborador,mes));return "mi-equipo";}

 @GetMapping("/colaboradores/{id}/historial") public String historial(@PathVariable Long id,@RequestParam(required=false) LocalDate mes,Model m){
  var fecha=mes==null?LocalDate.now(ZoneId.of("America/Bogota")):mes;
  m.addAttribute("persona",panel.persona(id));m.addAttribute("mes",fecha);m.addAttribute("historial",panel.historial(id,fecha));m.addAttribute("indicadores",panel.indicadores(id,fecha));
  var meses=panel.meses(id);m.addAttribute("meses",meses);m.addAttribute("maximo",meses.stream().map(f->new java.math.BigDecimal(f.get("horas").toString())).max(java.math.BigDecimal::compareTo).orElse(java.math.BigDecimal.ONE).max(java.math.BigDecimal.ONE));return "colaborador-historial";
 }
}
