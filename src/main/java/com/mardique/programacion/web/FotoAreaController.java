package com.mardique.programacion.web;

import java.io.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.http.*;
import org.springframework.transaction.annotation.Transactional;
import com.mardique.programacion.service.TextoSeguro;
import com.mardique.programacion.service.SeguimientoOperativoService;

@Controller @RequiredArgsConstructor
public class FotoAreaController {
 private final JdbcTemplate db;
 private final SeguimientoOperativoService seguimiento;
 @GetMapping("/areas/{id}/foto") @ResponseBody @PreAuthorize("isAuthenticated()")
 public ResponseEntity<byte[]> foto(@PathVariable Long id) {
  var fotos=db.query("SELECT foto_png FROM area WHERE id=? AND foto_png IS NOT NULL",(rs,n)->rs.getBytes(1),id);
  return fotos.isEmpty()?ResponseEntity.notFound().build():ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).cacheControl(CacheControl.noStore()).body(fotos.getFirst());
 }
 @PostMapping("/sistemas/areas/foto") @PreAuthorize("hasRole('ADMIN')") @Transactional
 public String guardar(@RequestParam Long areaId,@RequestParam MultipartFile foto,@RequestParam String motivo,RedirectAttributes r) {
  try {
   motivo=TextoSeguro.motivo(motivo);
   if(foto.isEmpty() || foto.getSize()>10485760)throw new IllegalArgumentException("Seleccione una imagen PNG o JPG de máximo 10 MB.");
   BufferedImage original;
   try(var entrada=ImageIO.createImageInputStream(foto.getInputStream())) {
    var lectores=ImageIO.getImageReaders(entrada);
    if(!lectores.hasNext())throw new IllegalArgumentException("El archivo no es una imagen PNG o JPG válida.");
    var lector=lectores.next();
    try {
     if(!java.util.Set.of("png","jpeg","jpg").contains(lector.getFormatName().toLowerCase()))throw new IllegalArgumentException("Solo se permiten imágenes PNG o JPG.");
     lector.setInput(entrada);
     if((long)lector.getWidth(0)*lector.getHeight(0)>40000000)throw new IllegalArgumentException("La imagen debe tener como máximo 40 megapíxeles.");
     var parametros=lector.getDefaultReadParam();
     int muestra=Math.max(1,Math.max(lector.getWidth(0),lector.getHeight(0))/1024);
     parametros.setSourceSubsampling(muestra,muestra,0,0);
     original=lector.read(0,parametros);
    } finally {lector.dispose();}
   }
   var imagen=new BufferedImage(256,256,BufferedImage.TYPE_INT_ARGB);
   var g=imagen.createGraphics();
   try {g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);int lado=Math.min(original.getWidth(),original.getHeight());int x=(original.getWidth()-lado)/2,y=(original.getHeight()-lado)/2;g.drawImage(original,0,0,256,256,x,y,x+lado,y+lado,null);}finally{g.dispose();}
   var salida=new ByteArrayOutputStream();ImageIO.write(imagen,"png",salida);
   if(db.update("UPDATE area SET foto_png=? WHERE id=? AND activa=true",salida.toByteArray(),areaId)!=1)throw new IllegalArgumentException("Seleccione un área activa.");
   seguimiento.evento(areaId,"area",areaId,"FOTO",motivo);
   r.addFlashAttribute("mensaje","Foto del área actualizada.");
  }catch(IOException|IllegalArgumentException e){r.addFlashAttribute("error",e instanceof IOException?"No se pudo leer la imagen.":e.getMessage());}
  return "redirect:/sistemas/usuarios";
 }
}
