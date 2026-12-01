package com.mardique.programacion.service;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.prepost.PreAuthorize;
import com.mardique.programacion.domain.*;
@Service @RequiredArgsConstructor
@PreAuthorize("hasRole('TALENTO_HUMANO')")
public class CierreTurnosService {
 private final ProgramacionService programacion;
 private final HoraExtraService horas;
 private final ConsultaService consulta;
 private final com.mardique.programacion.repository.ProgramacionExtendidoRepository repositorio;
 @Transactional public void cerrar(Long id){
  var p=repositorio.bloquearConfirmacion(id).orElseThrow();
  if(p.getEstado()!=EstadoProgramacion.EJECUTADA){
   var tipo = TipoHoraExtra.deProgramacion(p.getTipo(), p.getInicioEfectivo());
   horas.confirmarEjecucion(id,p.getHorasEfectivas(),tipo,null);
  }
  programacion.cerrar(id);
 }
 @Transactional public int cerrarTodos(String q,LocalDate dia){
  var ids=new java.util.ArrayList<Long>();
  int pagina=0; org.springframework.data.domain.Page<com.mardique.programacion.service.dto.ProgramacionFilaDto> filas;
  do {filas=consulta.paraConfirmar(q,dia,pagina++);filas.forEach(p->ids.add(p.id()));}while(filas.hasNext());
  ids.forEach(this::cerrar);return ids.size();
 }
}
