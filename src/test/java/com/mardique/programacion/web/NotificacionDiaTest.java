package com.mardique.programacion.web;

import static org.mockito.Mockito.*;
import static org.assertj.core.api.Assertions.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import com.mardique.programacion.service.*;

class NotificacionDiaTest {
 @Test void interrumpeElLoteCuandoWhatsAppSeDesconecta() {
  var seguimiento=mock(SeguimientoOperativoService.class);
  var programacion=mock(ProgramacionService.class);
  var controller=new SeguimientoOperativoController(seguimiento,programacion,mock(ActualizacionesAreaService.class),mock(EstadosAvisoService.class));
  var dia=LocalDate.of(2077,1,1);
  when(seguimiento.dia(dia)).thenReturn(List.of(Map.of("id",1L,"estado","APROBADA"),Map.of("id",2L,"estado","APROBADA")));
  when(programacion.notificar(1L)).thenThrow(new com.mardique.programacion.notification.NotificacionSmsPort.SinConexion());
  var flash=new RedirectAttributesModelMap();
  controller.notificarTodos(dia,flash);
  assertThat(flash.getFlashAttributes()).doesNotContainKey("mensaje");
  assertThat(flash.getFlashAttributes().get("error").toString()).contains("WhatsApp no está conectado");
  verify(programacion,never()).notificar(2L);
 }
 @Test void notificaSoloAprobadasYAjustadasYResumeFallos() {
  var seguimiento=mock(SeguimientoOperativoService.class);
  var programacion=mock(ProgramacionService.class);
  var controller=new SeguimientoOperativoController(seguimiento,programacion,mock(ActualizacionesAreaService.class),
          mock(com.mardique.programacion.service.EstadosAvisoService.class));
  var dia=LocalDate.of(2077,1,1);
  when(seguimiento.dia(dia)).thenReturn(List.of(
    Map.of("id",1L,"estado","APROBADA"),Map.of("id",2L,"estado","AJUSTADA"),
    Map.of("id",3L,"estado","NOTIFICADA"),Map.of("id",4L,"estado","CERRADA"),
    Map.of("id",5L,"estado","ENVIADA")));
  when(programacion.notificar(2L)).thenThrow(new IllegalStateException("Datos incompletos"));
  var flash=new RedirectAttributesModelMap();
  assertThat(controller.notificarTodos(dia,flash)).isEqualTo("redirect:/programaciones/dia?dia=2077-01-01");
  verify(programacion).notificar(1L);verify(programacion).notificar(2L);verifyNoMoreInteractions(programacion);
  assertThat(flash.getFlashAttributes()).containsKeys("mensaje","error");
 }
}
