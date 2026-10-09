package com.mardique.programacion.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
// Spring Boot 4 movió las anotaciones de prueba de Web MVC a este paquete.
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.mardique.programacion.domain.Area;
import com.mardique.programacion.domain.Colaborador;
import com.mardique.programacion.domain.EstadoProgramacion;
import com.mardique.programacion.domain.ProgramacionExtendido;
import com.mardique.programacion.domain.TipoProgramacion;
import com.mardique.programacion.domain.Usuario;
import com.mardique.programacion.domain.UsuarioArea;
import com.mardique.programacion.domain.UsuarioAreaId;
import com.mardique.programacion.repository.AreaRepository;
import com.mardique.programacion.repository.ColaboradorRepository;
import com.mardique.programacion.repository.ProgramacionExtendidoRepository;
import com.mardique.programacion.repository.UsuarioAreaRepository;
import com.mardique.programacion.repository.UsuarioRepository;
import com.mardique.programacion.service.dto.FichasPreparadas;

/**
 * Los tres atajos que llenan el formulario de propuesta sin redactar: cargar
 * el área entera de un día, repetir el día decidido en otro y agregar la cola
 * del turno en un clic. Más los botones de hora rápida que esos formularios
 * ofrecen.
 *
 * <p>La regla común de los tres es que el atajo salta el teclado, no las
 * reglas: lo que prepara pasa por alcance, límite de lote, estados decididos
 * y choque de horario igual que si se digita a mano, y cuando no hay nada que
 * preparar se vuelve con el por qué en vez de pintar un formulario vacío.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AtajosProgramacionPantallaTest {

	/** Días lejos de cualquier dato sembrado, para que la escena sea solo nuestra. */
	private static final LocalDate DIA_COMPLETO = LocalDate.of(2041, 4, 15);

	private static final LocalDate ORIGEN = LocalDate.of(2041, 5, 10);

	private static final LocalDate DESTINO = LocalDate.of(2041, 5, 11);

	@Autowired
	private MockMvc mvc;

	@Autowired
	private AreaRepository areas;

	@Autowired
	private ColaboradorRepository colaboradores;

	@Autowired
	private ProgramacionExtendidoRepository programaciones;

	@Autowired
	private UsuarioRepository usuarios;

	@Autowired
	private UsuarioAreaRepository usuarioAreas;

	private final List<Long> programacionesCreadas = new ArrayList<>();

	private Long areaVaciaId;

	private UsuarioArea asignacionCreada;

	@AfterEach
	void limpiar() {
		programaciones.deleteAllById(programacionesCreadas);
		if (asignacionCreada != null) {
			usuarioAreas.delete(asignacionCreada);
		}
		if (areaVaciaId != null) {
			areas.deleteById(areaVaciaId);
		}
	}

	// ------------------------------------------------------------------
	// 1. Día completo
	// ------------------------------------------------------------------

	@Test
	@DisplayName("Día completo: una ficha por persona del área, con su turno y la nota de cuántas")
	void elDiaCompletoCargaUnaFichaPorPersonaConSuTurno() throws Exception {
		MockHttpSession sesion = iniciarSesion("operaciones");
		Long ope = areaDe("OPE").getId();
		int gente = colaboradores.findByAreaIdAndActivoTrue(ope).size();

		String html = mvc.perform(get("/programaciones/nueva").queryParam("areaId", String.valueOf(ope))
				.queryParam("fecha", DIA_COMPLETO.toString()).session(sesion)).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsString(StandardCharsets.UTF_8);

		assertThat(html).as("la nota dice qué hizo el atajo")
				.contains("Formulario preparado")
				.contains(gente + " ficha(s) preparadas con el turno de cada persona.");
		assertThat(fichasPintadas(html)).as("una ficha por persona activa del área").hasSize(gente);
	}

	@Test
	@DisplayName("Día completo en un área sin personal vuelve con el aviso, no con un formulario vacío")
	void unAreaSinPersonalVuelveConElAviso() throws Exception {
		Area area = new Area();
		area.setCodigo("V" + clave());
		area.setNombre("Área vacía de prueba " + clave());
		area.setActiva(true);
		areaVaciaId = areas.save(area).getId();
		Usuario coordinador = usuarios.findByUsername("operaciones")
				.orElseThrow(() -> new AssertionError("el usuario de coordinación debe existir"));
		asignacionCreada = new UsuarioArea();
		asignacionCreada.setId(new UsuarioAreaId(coordinador.getId(), areaVaciaId));
		asignacionCreada.setUsuario(coordinador);
		asignacionCreada.setArea(area);
		usuarioAreas.save(asignacionCreada);
		// El login arma el principal con sus áreas: recién después de guardada la
		// asignación la sesión del coordinador puede ver el área nueva.
		MockHttpSession sesion = iniciarSesion("operaciones");

		mvc.perform(get("/programaciones/nueva").queryParam("areaId", String.valueOf(areaVaciaId))
				.queryParam("fecha", DIA_COMPLETO.toString()).session(sesion))
				.andExpect(status().is3xxRedirection())
				.andExpect(redirectedUrl("/programaciones/nueva"))
				.andExpect(flash().attribute("error", containsString("no tiene personal activo que programar")));
	}

	@Test
	@DisplayName("El tope de fichas se corta con nota de cuántas quedaron fuera")
	void elTopeDeFichasSeAnuncia() {
		List<com.mardique.programacion.web.FormularioProgramacion> fichas = new ArrayList<>();
		for (int i = 0; i < FichasPreparadas.LIMITE; i++) {
			fichas.add(new com.mardique.programacion.web.FormularioProgramacion());
		}
		int total = FichasPreparadas.LIMITE + 37;

		FichasPreparadas preparadas = FichasPreparadas.conTope(fichas, total);

		assertThat(preparadas.fichas()).hasSize(FichasPreparadas.LIMITE);
		assertThat(preparadas.nota()).as("la nota dice el tope y cuántas se dejaron fuera")
				.contains("máximo " + FichasPreparadas.LIMITE + " fichas")
				.contains(FichasPreparadas.LIMITE + " de " + total);
		assertThat(FichasPreparadas.conTope(fichas, FichasPreparadas.LIMITE).nota())
				.as("sin exceso no hay nota que mostrar").isNull();
	}

	// ------------------------------------------------------------------
	// 2. Repetir día
	// ------------------------------------------------------------------

	@Test
	@DisplayName("Repetir día copia las fichas decididas con el horario efectivo del original")
	void repetirElDiaCopiaLasFichasDecididas() throws Exception {
		MockHttpSession sesion = iniciarSesion("operaciones");
		programar(personaDe("OPE"), ORIGEN, EstadoProgramacion.APROBADA);

		String html = mvc.perform(get("/programaciones/nueva").queryParam("repetirDesde", ORIGEN.toString())
				.queryParam("repetirPara", DESTINO.toString()).session(sesion)).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsString(StandardCharsets.UTF_8);

		assertThat(html).contains("Formulario preparado")
				.contains("1 ficha(s) copiadas del " + ORIGEN + ".")
				.as("la ficha copiada lleva la huella de su fecha de origen")
				.contains("Repetido del " + ORIGEN);
	}

	@Test
	@DisplayName("Repetir a un día donde la persona ya tiene programación vuelve con el aviso")
	void repetirAUnDiaYaProgramadoVuelveConElAviso() throws Exception {
		MockHttpSession sesion = iniciarSesion("operaciones");
		Colaborador persona = personaDe("OPE");
		programar(persona, ORIGEN, EstadoProgramacion.APROBADA);
		programar(persona, DESTINO, EstadoProgramacion.BORRADOR);

		mvc.perform(get("/programaciones/nueva").queryParam("repetirDesde", ORIGEN.toString())
				.queryParam("repetirPara", DESTINO.toString()).session(sesion))
				.andExpect(status().is3xxRedirection())
				.andExpect(flash().attribute("error",
						containsString("No hay programaciones repetibles del " + ORIGEN)));
	}

	@Test
	@DisplayName("Repetir un día sin programaciones vuelve con el aviso")
	void repetirUnDiaVacioVuelveConElAviso() throws Exception {
		MockHttpSession sesion = iniciarSesion("operaciones");
		LocalDate vacio = LocalDate.of(2041, 7, 1);

		mvc.perform(get("/programaciones/nueva").queryParam("repetirDesde", vacio.toString())
				.queryParam("repetirPara", vacio.plusDays(1).toString()).session(sesion))
				.andExpect(status().is3xxRedirection())
				.andExpect(flash().attribute("error", containsString("No hay programaciones repetibles del")));
	}

	// ------------------------------------------------------------------
	// 3. Cola del mismo día
	// ------------------------------------------------------------------

	@Test
	@DisplayName("Extender agrega la cola del mismo día hasta la hora pedida, en borrador")
	void extenderAgregaLaColaDelMismoDiaEnBorrador() throws Exception {
		MockHttpSession sesion = iniciarSesion("operaciones");
		Colaborador persona = personaDe("OPE");
		ProgramacionExtendido original = programar(persona, LocalDate.of(2041, 6, 1),
				EstadoProgramacion.APROBADA);

		mvc.perform(post("/programaciones/{id}/extender", original.getId()).param("hasta", "06:00")
				.with(csrf()).session(sesion))
				.andExpect(status().is3xxRedirection())
				.andExpect(flash().attribute("mensaje", containsString("Cola creada hasta las 06:00")));

		ProgramacionExtendido extension = buscarEn(persona, LocalDate.of(2041, 6, 2));
		assertThat(extension.getEstado())
				.as("nace en borrador, lista para revisar y enviar").isEqualTo(EstadoProgramacion.BORRADOR);
		assertThat(extension.getInicioEfectivo())
				.as("la cola arranca donde terminó la propuesta original")
				.isEqualTo(LocalDate.of(2041, 6, 2).atTime(2, 0));
		assertThat(extension.getFinEfectivo())
				.as("y termina en la hora que se pidió, el mismo día")
				.isEqualTo(LocalDate.of(2041, 6, 2).atTime(6, 0));
		assertThat(extension.getMotivo()).as("la huella de la fecha original queda escrita")
				.contains("Extensión automática del turno del " + LocalDate.of(2041, 6, 1));
	}

	@Test
	@DisplayName("Agregar la cola dos veces choca con la recién creada y lo dice en el aviso")
	void agregarLaColaDosVecesChocaConLaRecienCreada() throws Exception {
		MockHttpSession sesion = iniciarSesion("operaciones");
		Colaborador persona = personaDe("OPE");
		ProgramacionExtendido original = programar(persona, LocalDate.of(2041, 6, 10),
				EstadoProgramacion.APROBADA);

		mvc.perform(post("/programaciones/{id}/extender", original.getId()).param("hasta", "06:00")
				.with(csrf()).session(sesion))
				.andExpect(status().is3xxRedirection())
				.andExpect(flash().attribute("mensaje", containsString("Cola creada hasta las 06:00")));
		buscarEn(persona, LocalDate.of(2041, 6, 11));

		mvc.perform(post("/programaciones/{id}/extender", original.getId()).param("hasta", "06:00")
				.with(csrf()).session(sesion))
				.andExpect(status().is3xxRedirection())
				.andExpect(flash().attribute("error",
						containsString("ya tiene una programación que empieza el " + LocalDate.of(2041, 6, 11))));
	}

	@Test
	@DisplayName("Agregar cola a algo que todavía no está decidido se rechaza con el motivo")
	void agregarColaAUnBorradorSeRechaza() throws Exception {
		MockHttpSession sesion = iniciarSesion("operaciones");
		ProgramacionExtendido sinDecidir = programar(personaDe("OPE"), LocalDate.of(2041, 6, 20),
				EstadoProgramacion.BORRADOR);

		mvc.perform(post("/programaciones/{id}/extender", sinDecidir.getId()).param("hasta", "06:00")
				.with(csrf()).session(sesion))
				.andExpect(status().is3xxRedirection())
				.andExpect(flash().attribute("error",
						containsString("Solo se extienden turnos aprobados, ajustados, notificados o ejecutados")));
	}

	@Test
	@DisplayName("El botón Cola solo se ofrece a coordinadores y en estados decididos")
	void elBotonColaSoloSeOfreceALosCoordinadores() throws Exception {
		ProgramacionExtendido decidida = programar(personaDe("OPE"), LocalDate.of(2041, 6, 25),
				EstadoProgramacion.APROBADA);
		String enlace = "action=\"/programaciones/" + decidida.getId() + "/extender\"";

		String paraQuienPropone = listadoDe(LocalDate.of(2041, 6, 25), iniciarSesion("operaciones"));
		assertThat(paraQuienPropone)
				.as("para quien propone, la fila lleva el form de cola con su reloj").contains(enlace)
				.contains("name=\"hasta\"");
		assertThat(listadoDe(LocalDate.of(2041, 6, 25), iniciarSesion("th")))
				.as("TH decide, no propone: el form no se pinta").doesNotContain(enlace);
	}

	// ------------------------------------------------------------------
	// 4. Los botones de hora rápida
	// ------------------------------------------------------------------

	@Test
	@DisplayName("El formulario ofrece los botones de hora y el enlace a gestionarlos")
	void elFormularioOfreceLosBotonesDeHora() throws Exception {
		String html = mvc.perform(get("/programaciones/nueva").session(iniciarSesion("operaciones")))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

		assertThat(html).as("los chips con su script y su enlace de gestión en pestaña nueva")
				.contains("chips-horas.js").contains("chip-hora")
				.contains("<a class=\"chip-hora chip-hora--mas\" href=\"/turnos\" target=\"_blank\"");
	}

	@Test
	@DisplayName("La pantalla de ajuste también ofrece los botones de hora")
	void laPantallaDeAjusteTambienOfreceLosBotones() throws Exception {
		ProgramacionExtendido propuesta = programar(personaDe("OPE"), LocalDate.of(2041, 6, 5),
				EstadoProgramacion.APROBADA);

		String html = mvc.perform(get("/programaciones/{id}/ajustar", propuesta.getId())
				.session(iniciarSesion("th"))).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsString(StandardCharsets.UTF_8);

		assertThat(html).contains("chips-horas.js").contains("chip-hora");
	}

	// ------------------------------------------------------------------
	// Utilidades
	// ------------------------------------------------------------------

	private String listadoDe(LocalDate dia, MockHttpSession sesion) throws Exception {
		return mvc.perform(get("/programaciones").queryParam("dia", dia.toString()).session(sesion))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
	}

	/** Los índices de ficha con su persona cargada, sin repetir el índice. */
	private static Set<String> fichasPintadas(String html) {
		Matcher buscador = Pattern
				.compile("name=\"extendidos\\[(\\d+)\\]\\.colaboradorId\"").matcher(html);
		Set<String> indices = new HashSet<>();
		while (buscador.find()) {
			indices.add(buscador.group(1));
		}
		return indices;
	}

	/**
	 * Encuentra la extensión creada por el servidor (que no pasó por el helper
	 * {@link #programar}) y la anota para que {@link #limpiar} la borre: sin esto
	 * la fila se queda en la base y el siguiente diagnóstico la encuentra a él.
	 */
	private ProgramacionExtendido buscarEn(Colaborador persona, LocalDate dia) {
		ProgramacionExtendido encontrada = programaciones.findAll().stream()
				.filter(p -> p.getColaborador().getId().equals(persona.getId())
						&& p.getInicioEfectivo().toLocalDate().equals(dia)
						&& p.getMotivo() != null && p.getMotivo().startsWith("Extensión automática"))
				.findFirst()
				.orElseThrow(() -> new AssertionError("debe existir la programación del " + dia));
		if (!programacionesCreadas.contains(encontrada.getId())) {
			programacionesCreadas.add(encontrada.getId());
		}
		return encontrada;
	}

	private ProgramacionExtendido programar(Colaborador persona, LocalDate dia, EstadoProgramacion estado) {
		Usuario responsable = usuarios.findByUsername("operaciones")
				.orElseThrow(() -> new AssertionError("el usuario de coordinación debe existir"));
		ProgramacionExtendido programacion = new ProgramacionExtendido();
		programacion.setColaborador(persona);
		programacion.setArea(persona.getArea());
		programacion.setTipo(TipoProgramacion.EXTENDIDO);
		programacion.setInicioProgramado(dia.atTime(18, 0));
		programacion.setFinProgramado(dia.plusDays(1).atTime(2, 0));
		programacion.setHorasProgramadas(BigDecimal.valueOf(8));
		programacion.setMotivo("Programación de prueba de atajos");
		programacion.setEstado(estado);
		programacion.setSolicitante(responsable);
		programacionesCreadas.add(programaciones.save(programacion).getId());
		return programacion;
	}

	private Area areaDe(String codigo) {
		return areas.findByCodigo(codigo)
				.orElseThrow(() -> new AssertionError("el área " + codigo + " debe existir"));
	}

	private Colaborador personaDe(String codigoArea) {
		List<Colaborador> gente = colaboradores
				.findByAreaIdInAndActivoTrueOrderByNombresAsc(List.of(areaDe(codigoArea).getId()));
		assertThat(gente).as("el área %s necesita personal sembrado", codigoArea)
				.isNotEmpty();
		return gente.get(0);
	}

	private static String clave() {
		return UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
	}

	private MockHttpSession iniciarSesion(String usuario) throws Exception {
		MvcResult resultado = mvc.perform(formLogin().user(usuario).password("basico"))
				.andExpect(status().is3xxRedirection()).andExpect(authenticated().withUsername(usuario)).andReturn();
		return (MockHttpSession) resultado.getRequest().getSession(false);
	}
}
