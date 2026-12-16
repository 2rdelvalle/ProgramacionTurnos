package com.mardique.programacion;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import org.springframework.core.env.Environment;
import org.springframework.test.context.ContextConfigurationAttributes;
import org.springframework.test.context.ContextCustomizer;
import org.springframework.test.context.ContextCustomizerFactory;
import org.springframework.test.context.support.TestPropertySourceUtils;

/** Comparte una base desechable entre los contextos de una misma ejecución de JUnit. */
public class BaseTemporalPruebas implements ContextCustomizerFactory {
	private static String urlTemporal;
	private static final ContextCustomizer PERSONALIZAR = (contexto, configuracion) -> {
		String url = obtenerBase(contexto.getEnvironment());
		TestPropertySourceUtils.addInlinedPropertiesToEnvironment(contexto,
				"spring.datasource.url=" + url, "spring.flyway.url=" + url,
				"spring.flyway.user=${spring.datasource.username}",
				"spring.flyway.password=${spring.datasource.password}");
	};

	@Override
	public ContextCustomizer createContextCustomizer(Class<?> clase, List<ContextConfigurationAttributes> atributos) {
		return PERSONALIZAR;
	}

	private static synchronized String obtenerBase(Environment entorno) {
		if (urlTemporal != null) {
			return urlTemporal;
		}
		int puerto = entorno.getProperty("PRUEBAS_PG_PUERTO", Integer.class, 5432);
		String servidor = "jdbc:postgresql://localhost:" + puerto;
		String usuario = entorno.getRequiredProperty("spring.datasource.username");
		String clave = entorno.getRequiredProperty("spring.datasource.password");
		String nombre = "turnos_test_" + UUID.randomUUID().toString().replace("-", "");
		String admin = servidor + "/postgres";
		ejecutar(admin, usuario, clave, "CREATE DATABASE " + nombre + " TEMPLATE template0");
		Runtime.getRuntime().addShutdownHook(new Thread(
				() -> ejecutar(admin, usuario, clave, "DROP DATABASE " + nombre + " WITH (FORCE)"),
				"limpiar-base-pruebas"));
		// Las pruebas existentes usan los catálogos, roles y escenarios de desarrollo.
		// pg_dump lee una instantánea consistente incluso si IntelliJ tiene la aplicación abierta.
		String origen = entorno.getProperty("PRUEBAS_PG_ORIGEN", "programacion_db");
		if (!origen.matches("[a-zA-Z_][a-zA-Z0-9_]*")) {
			throw new IllegalArgumentException("Nombre de base local de referencia inválido");
		}
		copiarDatosLocales(admin, usuario, clave, puerto, origen, nombre);
		urlTemporal = servidor + "/" + nombre;
		return urlTemporal;
	}

	private static void copiarDatosLocales(String admin, String usuario, String clave, int puerto,
			String origen, String destino) {
		try (var conexion = DriverManager.getConnection(admin, usuario, clave);
				var sentencia = conexion.createStatement();
				var fila = sentencia.executeQuery("SELECT setting FROM pg_config WHERE name='BINDIR'")) {
			fila.next();
			Path bin = Path.of(fila.getString(1));
			var exportar = comando(bin, "pg_dump", origen, usuario, clave, puerto);
			exportar.command().addAll(List.of("--no-owner", "--no-acl"));
			var importar = comando(bin, "psql", destino, usuario, clave, puerto);
			importar.command().addAll(List.of("-X", "-v", "ON_ERROR_STOP=1"));
			importar.redirectOutput(ProcessBuilder.Redirect.DISCARD);
			var procesos = ProcessBuilder.startPipeline(List.of(exportar, importar));
			try {
				int resultadoExportar = procesos.getFirst().waitFor();
				int resultadoImportar = procesos.getLast().waitFor();
				if (resultadoExportar != 0 || resultadoImportar != 0) {
					throw new IllegalStateException("Falló la copia de la base de referencia local");
				}
			} finally {
				procesos.forEach(Process::destroy);
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException("Copia de pruebas interrumpida", e);
		} catch (SQLException | IOException e) {
			throw new IllegalStateException("No se pudo copiar la base de referencia local", e);
		}
	}

	private static ProcessBuilder comando(Path bin, String programa, String base, String usuario,
			String clave, int puerto) {
		String archivo = System.getProperty("os.name").startsWith("Windows") ? programa + ".exe" : programa;
		Path ruta = bin.resolve(archivo);
		var proceso = new ProcessBuilder(Files.isExecutable(ruta) ? ruta.toString() : programa,
				"-w", "-h", "localhost", "-p", Integer.toString(puerto), "-U", usuario, "-d", base);
		proceso.environment().put("PGPASSWORD", clave);
		proceso.redirectError(ProcessBuilder.Redirect.INHERIT);
		return proceso;
	}

	private static void ejecutar(String url, String usuario, String clave, String sql) {
		try (var conexion = DriverManager.getConnection(url, usuario, clave);
				var sentencia = conexion.createStatement()) {
			sentencia.execute(sql);
		} catch (SQLException e) {
			throw new IllegalStateException("No se pudo preparar o limpiar la base temporal de JUnit", e);
		}
	}
}
