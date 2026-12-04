package com.mardique.programacion.web;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithUserDetails;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.mock.web.MockMultipartFile;
import com.mardique.programacion.service.UsuariosAdministracionService;
@SpringBootTest(properties={"app.datosDemostracion=false","app.inicializador.habilitado=false"}) @AutoConfigureMockMvc @Transactional
class FotosAccesosTest {
 @Autowired MockMvc mvc; @Autowired JdbcTemplate db; @Autowired UsuariosAdministracionService usuarios;
 @Test @WithUserDetails("sistemas") void fotoValidaSeNormalizaYSeSirve() throws Exception {
  Long area=db.queryForObject("SELECT id FROM area WHERE activa=true LIMIT 1",Long.class);
  var out=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(10,20,2),"png",out);
  mvc.perform(multipart("/sistemas/areas/foto").file(new MockMultipartFile("foto","foto.png","image/png",out.toByteArray())).param("areaId",area.toString()).param("motivo","Actualizar imagen del area").with(csrf())).andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("mensaje"));
  var res=mvc.perform(get("/areas/"+area+"/foto")).andExpect(status().isOk()).andExpect(content().contentType("image/png")).andReturn();
  var img=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(res.getResponse().getContentAsByteArray()));assertThat(img.getWidth()).isEqualTo(256);
  mvc.perform(multipart("/sistemas/areas/foto").file(new MockMultipartFile("foto","malo.png","image/png","<script>".getBytes())).param("areaId",area.toString()).param("motivo","Imagen no valida").with(csrf())).andExpect(flash().attributeExists("error"));
 }
 @Test @WithUserDetails("basculas") void coordinadorNoCargaFotosYMarcaLecturas() throws Exception {
  mvc.perform(multipart("/sistemas/areas/foto").file(new MockMultipartFile("foto","x.png","image/png",new byte[]{1})).param("areaId","1").param("motivo","Intento de cambio").with(csrf())).andExpect(status().isForbidden());
  mvc.perform(post("/notificaciones/leidas/rapido").with(csrf())).andExpect(status().isOk()).andExpect(jsonPath("$.ok").value(true));
  mvc.perform(post("/notificaciones/leidas/rapido")).andExpect(status().isForbidden());
  String area = db.queryForObject("""
      SELECT a.nombre FROM area a JOIN usuario_area ua ON ua.area_id=a.id
      JOIN usuario u ON u.id=ua.usuario_id WHERE u.username='basculas' ORDER BY a.nombre LIMIT 1
      """, String.class);
  var pagina = mvc.perform(get("/")).andExpect(status().isOk()).andReturn().getResponse();
  assertThat(pagina.getContentAsString(java.nio.charset.StandardCharsets.UTF_8))
      .contains("COORD " + area.toUpperCase(java.util.Locale.forLanguageTag("es")));
 }
 @Test @WithUserDetails("sistemas") void retiroConservaHistorialYProtegeCuentaPropia() {
  Long id=db.queryForObject("SELECT id FROM usuario WHERE username='basculas'",Long.class);
  usuarios.retirar(id,true,"Retiro solicitado de cuenta");
  assertThat(db.queryForMap("SELECT activo,eliminado FROM usuario WHERE id=?",id)).containsEntry("activo",false).containsEntry("eliminado",true);
  assertThat(usuarios.usuarios()).noneMatch(u->id.equals(u.get("id")));
  assertThatThrownBy(()->usuarios.retirar(db.queryForObject("SELECT id FROM usuario WHERE username='sistemas'",Long.class),true,"Intento de retiro propio")).isInstanceOf(IllegalArgumentException.class);
  assertThat(db.queryForObject("SELECT count(*) FROM usuario WHERE lower(username)='nomina' AND activo",Integer.class)).isZero();
 }

 @Test @WithUserDetails("sistemas") void nominaNoSeOfreceNiSePuedeAsignar() throws Exception {
  assertThatThrownBy(()->usuarios.guardar(null,"nomina.nueva","Cuenta Prueba",true,java.util.List.of(com.mardique.programacion.domain.TipoUsuarioRol.NOMINA),java.util.List.of(),"Clave de prueba segura","Clave de prueba segura","Intento de rol retirado")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Nómina");
  mvc.perform(get("/sistemas/usuarios")).andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("value=\"NOMINA\""))));
  mvc.perform(get("/sistemas/usuarios").param("errorFoto","tamano")).andExpect(content().string(org.hamcrest.Matchers.containsString("máximo 10 MB")));
 }
 @Test @WithUserDetails("sistemas") void imagenRealMayorDeUnMbSeGuardaReducida() throws Exception {
  var imagen=new java.awt.image.BufferedImage(800,800,java.awt.image.BufferedImage.TYPE_INT_RGB);var azar=new java.util.Random(123);
  for(int y=0;y<800;y++)for(int x=0;x<800;x++)imagen.setRGB(x,y,azar.nextInt());
  var out=new java.io.ByteArrayOutputStream();javax.imageio.ImageIO.write(imagen,"png",out);assertThat(out.size()).isGreaterThan(1048576);
  Long area=db.queryForObject("SELECT id FROM area WHERE activa=true LIMIT 1",Long.class);
  mvc.perform(multipart("/sistemas/areas/foto").file(new MockMultipartFile("foto","grande.png","image/png",out.toByteArray())).param("areaId",area.toString()).param("motivo","Foto de alta resolucion").with(csrf())).andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("mensaje"));
  assertThat(db.queryForObject("SELECT octet_length(foto_png) FROM area WHERE id=?",Integer.class,area)).isLessThan(1048576);
 }
}
