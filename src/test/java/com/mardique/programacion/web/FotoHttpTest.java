package com.mardique.programacion.web;
import static org.assertj.core.api.Assertions.assertThat;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

/** Usa el Tomcat real: MockMvc no ejecuta su parser multipart ni sus límites. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
 "app.datosDemostracion=false","app.inicializador.habilitado=false",
 "spring.servlet.multipart.max-file-size=10MB","spring.servlet.multipart.max-request-size=11MB"})
class FotoHttpTest {
 @LocalServerPort int puerto;
 private HttpResponse<String> enviar(int bytes,boolean chunked) throws Exception {
  byte[] inicio="--foto-prueba\r\nContent-Disposition: form-data; name=\"foto\"; filename=\"foto.png\"\r\nContent-Type: image/png\r\n\r\n".getBytes(StandardCharsets.US_ASCII);
  byte[] fin="\r\n--foto-prueba--\r\n".getBytes(StandardCharsets.US_ASCII);
  byte[] cuerpo=new byte[inicio.length+bytes+fin.length];System.arraycopy(inicio,0,cuerpo,0,inicio.length);System.arraycopy(fin,0,cuerpo,inicio.length+bytes,fin.length);
  var publicador=chunked?HttpRequest.BodyPublishers.ofInputStream(()->new java.io.ByteArrayInputStream(cuerpo)):HttpRequest.BodyPublishers.ofByteArray(cuerpo);
  return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://localhost:"+puerto+"/sistemas/areas/foto")).header("Content-Type","multipart/form-data; boundary=foto-prueba").POST(publicador).build(),HttpResponse.BodyHandlers.ofString());
 }
 @Test void fotoMayorDeUnMbYaNoFallaEnElParser() throws Exception {
  var r=enviar(2*1024*1024,false);
  // No hay sesión ni token: solo puede rechazar por seguridad después de parsear.
  assertThat(r.statusCode()).isEqualTo(303);assertThat(r.headers().firstValue("location").orElse("")).contains("/login?expirado");
  assertThat(r.body()).doesNotContain("Whitelabel","FileSizeLimitExceededException");
 }
 @Test void archivoExcesivoConLongitudConocidaDaAvisoControlado() throws Exception {
  var r=enviar(12*1024*1024,false);assertThat(r.statusCode()).isEqualTo(303);assertThat(r.headers().firstValue("location").orElse("")).endsWith("/sistemas/usuarios?errorFoto=tamano");
 }
 @Test void limiteDuranteParseoChunkedTambienSeCapturaAntesDeMvc() throws Exception {
  var r=enviar(10*1024*1024+2048,true);assertThat(r.statusCode()).isEqualTo(303);assertThat(r.headers().firstValue("location").orElse("")).endsWith("/sistemas/usuarios?errorFoto=tamano");
 }
}
