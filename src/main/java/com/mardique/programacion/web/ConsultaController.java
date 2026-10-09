package com.mardique.programacion.web;

import java.util.List;
import java.util.Map;
import java.time.LocalDate;

import jakarta.validation.Valid;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.validation.BindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;

import com.mardique.programacion.domain.Area;
import com.mardique.programacion.domain.EstadoProgramacion;
import com.mardique.programacion.service.AuditoriaConsultaService;
import com.mardique.programacion.service.AcumuladoHorasService;
import com.mardique.programacion.service.ColaboradorGestionService;
import com.mardique.programacion.service.ConsultaService;
import com.mardique.programacion.service.SalarioService;
import com.mardique.programacion.service.dto.ColaboradorGestionDto;
import com.mardique.programacion.service.dto.AuditoriaFilaDto;
import com.mardique.programacion.service.dto.ColaboradorFilaDto;

/**
 * Pantallas de lectura de la primera prueba.
 *
 * <p>Cada método arma el modelo y devuelve el nombre de la plantilla. No
 * consulta la base directamente ni decide el alcance por área: eso es de
 * {@code ConsultaService}, que siempre acota las áreas candidatas antes de
 * tocar la base.
 *
 * <p>Las pantallas de dato sensible y de auditoría llevan {@link PreAuthorize}
 * para que la anotación sea la que autoriza, y no la visibilidad del enlace
 * en el menú. Un coordinator que escriba la URL a mano recibe un 403 igual.
 */
@Controller
public class ConsultaController {

	private final ConsultaService consulta;

	private final AuditoriaConsultaService auditoria;

	private final SalarioService salarios;

	private final ColaboradorGestionService gestionColaboradores;

	private final AcumuladoHorasService acumulados;


	public ConsultaController(ConsultaService consulta, AuditoriaConsultaService auditoria, SalarioService salarios,
			ColaboradorGestionService gestionColaboradores, AcumuladoHorasService acumulados) {
		this.consulta = consulta;
		this.auditoria = auditoria;
		this.salarios = salarios;
		this.gestionColaboradores = gestionColaboradores;
		this.acumulados = acumulados;
	}

	@GetMapping("/")
	public String inicio(Model modelo) {
		Map<EstadoProgramacion, Long> porEstado = consulta.programacionesPorEstado();

		modelo.addAttribute("totalColaboradores", consulta.totalColaboradores());
		modelo.addAttribute("porRevisar", consulta.programacionesPorRevisar());
		modelo.addAttribute("horas", consulta.horasProgramadas());
		modelo.addAttribute("totalProgramaciones", porEstado.values().stream().mapToLong(Long::longValue).sum());
		modelo.addAttribute("areas", consulta.areasVisibles());
		modelo.addAttribute("porEstado", porEstado);
		return "inicio";
	}

	@GetMapping("/colaboradores")
	public String colaboradores(@RequestParam(required = false) Long area,
			@RequestParam(required = false) String q, Model modelo) {
		List<ColaboradorFilaDto> filas = consulta.colaboradores(area, q);

		modelo.addAttribute("areas", consulta.areasVisibles());
		modelo.addAttribute("areaSeleccionada", area);
		modelo.addAttribute("busqueda", q);
		modelo.addAttribute("colaboradores", filas);
		modelo.addAttribute("muestraSalario",
				filas.stream().anyMatch(ColaboradorFilaDto::puedeVerSalario));
		return "colaboradores";
	}

	@PreAuthorize("hasRole('TALENTO_HUMANO')")
	@GetMapping("/colaboradores/nuevo")
	public String nuevoColaborador(Model modelo) {
		modelo.addAttribute("gestion", gestionColaboradores.catalogo());
		modelo.addAttribute("formulario", new FormularioColaborador());
		return "colaborador-nuevo";
	}

	@PreAuthorize("hasRole('TALENTO_HUMANO')")
	@PostMapping("/colaboradores")
	public String crearColaborador(@ModelAttribute("formulario") @Valid FormularioColaborador formulario,
			BindingResult errores, Model modelo, RedirectAttributes redireccion) {
		if (errores.hasErrors()) {
			modelo.addAttribute("gestion", gestionColaboradores.catalogo());
			return "colaborador-nuevo";
		}
		try {
			Long id = gestionColaboradores.crearColaborador(formulario);
			redireccion.addFlashAttribute("mensaje", "Colaborador creado correctamente.");
			return "redirect:/colaboradores/" + id + "/editar";
		} catch (IllegalArgumentException | IllegalStateException excepcion) {
			redireccion.addFlashAttribute("error", excepcion.getMessage());
			return "redirect:/colaboradores/nuevo";
		}
	}

	@PreAuthorize("hasRole('TALENTO_HUMANO')")
	@PostMapping("/colaboradores/cargos")
	public String crearCargo(@RequestParam String nombre, RedirectAttributes redireccion) {
		try {
			gestionColaboradores.crearCargo(nombre);
			redireccion.addFlashAttribute("mensaje", "Cargo creado correctamente.");
		} catch (IllegalArgumentException | IllegalStateException excepcion) {
			redireccion.addFlashAttribute("error", excepcion.getMessage());
		}
		return "redirect:/colaboradores/nuevo";
	}

	@PreAuthorize("hasRole('TALENTO_HUMANO')")
	@GetMapping("/colaboradores/{id}/editar")
	public String editarColaborador(@PathVariable Long id, Model modelo) {
		ColaboradorGestionDto gestion = gestionColaboradores.obtener(id);
		modelo.addAttribute("gestion", gestion);
		modelo.addAttribute("formulario", formularioDe(gestion));
		agregarSalarioVigente(id, modelo);
		return "colaborador-edicion";
	}

	@PreAuthorize("hasRole('TALENTO_HUMANO')")
	@PostMapping("/colaboradores/{id}")
	public String actualizarColaborador(@PathVariable Long id,
			@ModelAttribute("formulario") @Valid FormularioColaborador formulario, BindingResult errores,
			Model modelo, RedirectAttributes redireccion) {
		if (errores.hasErrors()) {
			modelo.addAttribute("gestion", gestionColaboradores.obtener(id));
			agregarSalarioVigente(id, modelo);
			return "colaborador-edicion";
		}
		gestionColaboradores.actualizar(id, formulario);
		redireccion.addFlashAttribute("mensaje", "Perfil del colaborador actualizado correctamente.");
		return "redirect:/colaboradores/" + id + "/editar";
	}

	/**
	 * Salario vigente del colaborador, para precargar la tarjeta de salario de la
	 * pantalla de edición.
	 *
	 * <p>No hace falta protegerlo aparte: este controlador solo se abre con
	 * {@code TALENTO_HUMANO}, que es uno de los dos roles que el servicio acepta
	 * para leer el dato.
	 */
	private void agregarSalarioVigente(Long id, Model modelo) {
		modelo.addAttribute("salarioActual", salarios.vigente(id, LocalDate.now()).orElse(null));
	}

	@PreAuthorize("hasRole('TALENTO_HUMANO')")
	@PostMapping("/colaboradores/{id}/salario")
	public String guardarSalario(@PathVariable Long id, @RequestParam BigDecimal salarioBase,
			@RequestParam LocalDate vigenciaDesde, RedirectAttributes redireccion) {
		salarios.guardar(id, salarioBase, vigenciaDesde);
		redireccion.addFlashAttribute("mensaje", "Salario actualizado correctamente.");
		return "redirect:/colaboradores/" + id + "/editar";
	}

	@PreAuthorize("hasAnyRole('TALENTO_HUMANO','COORD_OPERACIONES','COORD_AREA')")
	@GetMapping("/colaboradores/{id}/turno")
	public String turnoColaborador(@PathVariable Long id, Model modelo) {
		ColaboradorGestionDto gestion = gestionColaboradores.obtener(id);
		modelo.addAttribute("gestion", gestion);
		return "colaborador-turno";
	}

	@PreAuthorize("hasAnyRole('TALENTO_HUMANO','COORD_OPERACIONES','COORD_AREA')")
	@PostMapping("/colaboradores/{id}/turno")
	public String actualizarTurno(@PathVariable Long id, @RequestParam(required = false) Long turnoId,
			RedirectAttributes redireccion) {
		try {
			gestionColaboradores.actualizarTurno(id, turnoId);
			redireccion.addFlashAttribute("mensaje", "Turno actualizado correctamente.");
		} catch (IllegalArgumentException | IllegalStateException excepcion) {
			redireccion.addFlashAttribute("error", excepcion.getMessage());
		}
		return "redirect:/colaboradores/" + id + "/turno";
	}

	@PreAuthorize("hasRole('TALENTO_HUMANO')")
	@PostMapping("/colaboradores/{id}/aptitudes")
	public String guardarAptitud(@PathVariable Long id, @RequestParam Long habilitacionId,
			@RequestParam LocalDate vigenteDesde, @RequestParam(required = false) LocalDate vigenteHasta,
			RedirectAttributes redireccion) {
		gestionColaboradores.guardarAptitud(id, habilitacionId, vigenteDesde, vigenteHasta);
		redireccion.addFlashAttribute("mensaje", "Aptitud actualizada correctamente.");
		return "redirect:/colaboradores/" + id + "/editar";
	}

	@PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
	@PostMapping("/colaboradores/{id}/aptitudes/{asignacionId}/retirar")
	public String retirarAptitud(@PathVariable Long id, @PathVariable Long asignacionId,
			RedirectAttributes redireccion) {
		gestionColaboradores.eliminarAptitud(id, asignacionId);
		redireccion.addFlashAttribute("mensaje", "Aptitud retirada correctamente.");
		return "redirect:/colaboradores/" + id + "/editar";
	}

	/**
	 * Listado de programaciones paginado.
	 *
	 * <p>Diez filas por página y orden por creación, de lo más reciente a lo más
	 * antiguo: así se ve todo el alcance sin que una sola pantalla cargue cientos
	 * de filas, que era lo que pasaba cuando el listado venía con un tope fijo y
	 * sin forma de pasar a la siguiente página.
	 */
	@GetMapping("/programaciones")
	public String programaciones(@RequestParam(required = false) EstadoProgramacion estado,
			@RequestParam(required = false) String q, @RequestParam(required = false) LocalDate dia,
			@RequestParam(defaultValue = "0") int pagina, Model modelo) {
		var filas = consulta.programaciones(estado, q, dia, pagina);

		modelo.addAttribute("estados", EstadoProgramacion.values());
		modelo.addAttribute("estadoSeleccionado", estado);
		modelo.addAttribute("busqueda", q);
		modelo.addAttribute("dia", dia);
		modelo.addAttribute("programaciones", filas.getContent());
		modelo.addAttribute("totalElementos", filas.getTotalElements());
		modelo.addAttribute("pagina", filas.getNumber());
		modelo.addAttribute("totalPaginas", Math.max(filas.getTotalPages(), 1));
		modelo.addAttribute("hayAnterior", filas.hasPrevious());
		modelo.addAttribute("haySiguiente", filas.hasNext());
		modelo.addAttribute("porEstado", consulta.programacionesPorEstado());
		return "programaciones";
	}

	@GetMapping("/horas-extra/acumulado")
	public String acumuladoHoras(@RequestParam(required = false) LocalDate desde,
			@RequestParam(required = false) LocalDate hasta, @RequestParam(required = false) Long area, Model modelo) {
		LocalDate fin = hasta == null ? LocalDate.now() : hasta;
		LocalDate inicio = desde == null ? fin.withDayOfMonth(1) : desde;
		modelo.addAttribute("desde", inicio);
		modelo.addAttribute("hasta", fin);
		modelo.addAttribute("areaSeleccionada", area);
		modelo.addAttribute("areas", consulta.areasVisibles());
		modelo.addAttribute("acumulados", acumulados.listar(inicio, fin, area));
		modelo.addAttribute("muestraValor", salarios.usuarioActualPuedeVerSalario());
		return "horas-extra-acumulado";
	}


	/**
	 * El mismo filtro de roles que {@code AuditoriaConsultaService#veBitacoraCompleta}:
	 * quien ve la bitácora completa entra a la pantalla; el resto, no. Oculta el
	 * enlace de la navegación no basta: sin esta anotación la URL directa sigue
	 * abriéndose.
	 */
	@PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN','AUDITOR')")
	@GetMapping("/auditoria")
	public String auditoria(Model modelo) {
		List<AuditoriaFilaDto> entradas = auditoria.visibles(100);

		modelo.addAttribute("entradas", entradas);
		modelo.addAttribute("total", entradas.size());
		return "auditoria";
	}

	/**
	 * Prueba deliberada del filtro de alcance. El servicio verifica el área
	 * pedida: si el usuario no la tiene, lanza la excepción, queda el asiento
	 * en la bitácora y el usuario aterriza en el 403. Está aquí para que la
	 * primera prueba pueda comprobar las tres cosas de una vez, sin tener que
	 * inventar datos para forzar el caso.
	 * <p>El parámetro es opcional a propósito: entrar a la URL sin él no es un
	 * error, es la pantalla pidiendo un área que ver. Así la ruta nunca responde
	 * con la página de error cruda de Spring.
	 */
	@GetMapping("/prueba-alcance")
	public String pruebaAlcance(@RequestParam(required = false) Long areaId, Model modelo) {
		if (areaId == null) {
			modelo.addAttribute("area", null);
			modelo.addAttribute("areas", consulta.areasVisibles());
			return "prueba-alcance";
		}

		consulta.verificarAlcance(areaId);

		Area area = consulta.area(areaId);
		modelo.addAttribute("area", area);
		return "prueba-alcance";
	}

	private FormularioColaborador formularioDe(ColaboradorGestionDto gestion) {
		FormularioColaborador formulario = new FormularioColaborador();
		formulario.setDocumento(gestion.documento());
		formulario.setNombres(gestion.nombres());
		formulario.setApellidos(gestion.apellidos());
		formulario.setAreaId(gestion.areaId());
		formulario.setCargoId(gestion.cargoId());
		formulario.setTurnoId(gestion.turnoId());
		formulario.setCelular(gestion.celular());
		formulario.setFechaIngreso(gestion.fechaIngreso());
		formulario.setLugarResidencia(gestion.lugarResidencia());
		formulario.setUbicacionResidencia(gestion.ubicacionResidencia());
		formulario.setActivo(gestion.activo());
		return formulario;
	}
}
