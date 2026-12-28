package com.mardique.programacion.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mardique.programacion.audit.AccionAuditada;
import com.mardique.programacion.audit.AuditoriaService;
import com.mardique.programacion.audit.EntidadAuditada;
import com.mardique.programacion.audit.RegistroAuditoria;
import com.mardique.programacion.domain.Area;
import com.mardique.programacion.domain.EstadoProgramacion;
import com.mardique.programacion.domain.ListaAlimentacion;
import com.mardique.programacion.domain.ListaAlimentacionPersona;
import com.mardique.programacion.domain.ProgramacionExtendido;
import com.mardique.programacion.domain.TipoAlimentacion;
import com.mardique.programacion.repository.AreaRepository;
import com.mardique.programacion.repository.ListaAlimentacionPersonaRepository;
import com.mardique.programacion.repository.ListaAlimentacionRepository;
import com.mardique.programacion.repository.ProgramacionExtendidoRepository;
import com.mardique.programacion.repository.UsuarioRepository;
import com.mardique.programacion.security.ActualUsuario;

/**
 * Meriendas y cenas: arma la lista de personas que comen según las horas de su
 * programación y la guarda como documento histórico.
 *
 * <p>La clasificación no la elige el usuario. Quien entra exactamente a una
 * de las horas de cena configuradas recibe cena; quien termina exactamente a
 * la hora de merienda configurada recibe merienda. Las reglas se administran
 * desde Sistemas y se aplican al turno efectivo.
 */
@Service
public class AlimentacionService {

	/**
	 * Hora de <strong>entrada</strong> que identifica a quien cena.
	 *
	 * <p>Valor predeterminado para llamadas estáticas; la operación diaria toma
	 * la hora configurable guardada por Sistemas.
	 */
	public static final LocalTime HORA_ENTRADA_CENA = LocalTime.of(16, 0);
	public static final LocalTime HORA_ENTRADA_CENA_SECUNDARIA = LocalTime.of(19, 0);

	/**
	 * Hora de <strong>salida</strong> que identifica a quien recibe merienda.
	 *
	 * <p>Valor predeterminado para llamadas estáticas; la operación diaria usa
	 * la hora configurable guardada por Sistemas.
	 */
	public static final LocalTime HORA_SALIDA_MERIENDA = LocalTime.of(19, 0);

	/**
	 * Estados que cuentan como confirmados: lo que Talento Humano ya aprobó,
	 * ajustó o notificó, más lo ya ejecutado o cerrado para poder armar
	 * listas de días pasados.
	 */
	private static final List<EstadoProgramacion> CONFIRMADOS = List.of(EstadoProgramacion.APROBADA,
			EstadoProgramacion.AJUSTADA, EstadoProgramacion.NOTIFICADA, EstadoProgramacion.EJECUTADA,
			EstadoProgramacion.CERRADA);

	/** Candidatos de un día ya clasificados, con lo que ya está en lista. */
	public record Candidatos(List<ProgramacionExtendido> programaciones, Map<Long, TipoAlimentacion> tipoDe,
			Set<Long> enListaMerienda, Set<Long> enListaCena) {

		static Candidatos vacio() {
			return new Candidatos(List.of(), Map.of(), Set.of(), Set.of());
		}
	}

	/** Resultado de guardar una lista: qué se guardó y qué se rechazó. */
	public record ResultadoCreacion(ListaAlimentacion lista, int guardadas, List<String> motivos) {
	}

	/** Resultado de guardar meriendas y cenas del día en un solo paso. */
	public record ResultadoAmbas(int meriendas, int cenas, List<String> motivos) {
	}

	private final ProgramacionExtendidoRepository programaciones;

	private final ListaAlimentacionRepository listas;

	private final ListaAlimentacionPersonaRepository personas;

	private final AreaRepository areas;

	private final UsuarioRepository usuarios;

	private final AlcanceAreaService alcance;

	private final ActualUsuario actualUsuario;

	private final AuditoriaService auditoria;
    @org.springframework.beans.factory.annotation.Autowired private HorariosAlimentacionService horarios;
    @org.springframework.beans.factory.annotation.Autowired private org.springframework.jdbc.core.JdbcTemplate db;
    private Map<Long,TipoAlimentacion> reasignables(LocalDate dia){
        Map<Long,TipoAlimentacion> resultado=new LinkedHashMap<>();
        if(db!=null) db.query("SELECT programacion_id,tipo FROM alimentacion_reasignable WHERE fecha=?", (org.springframework.jdbc.core.RowCallbackHandler) r -> resultado.put(r.getLong(1),TipoAlimentacion.valueOf(r.getString(2))),dia);
        return resultado;
    }

	public AlimentacionService(ProgramacionExtendidoRepository programaciones, ListaAlimentacionRepository listas,
			ListaAlimentacionPersonaRepository personas, AreaRepository areas, UsuarioRepository usuarios,
			AlcanceAreaService alcance, ActualUsuario actualUsuario, AuditoriaService auditoria) {
		this.programaciones = programaciones;
		this.listas = listas;
		this.personas = personas;
		this.areas = areas;
		this.usuarios = usuarios;
		this.alcance = alcance;
		this.actualUsuario = actualUsuario;
		this.auditoria = auditoria;
	}

	/**
	 * Clasifica una programación del día según sus horas efectivas.
	 *
	 * <p>Quien <strong>entra</strong> a las 16:00 o a las 19:00 recibe cena;
	 * quien <strong>termina</strong> a las 19:00 en punto se lleva la merienda.
	 * Cualquier otra combinación de horas
	 * es jornada normal y no va en esta pantalla.
	 *
	 * <p>La cena se decide primero: un turno que entrara a las 16:00 y saliera
	 * a las 19:00 es cena, no merienda, porque manda la entrada.
	 *
	 * @param p programación con inicio y fin efectivos.
	 * @return el tipo, o {@code null} si no corresponde a esta pantalla.
	 */
	public static TipoAlimentacion clasificar(ProgramacionExtendido p) { return clasificar(p,HORA_ENTRADA_CENA,HORA_ENTRADA_CENA_SECUNDARIA,HORA_SALIDA_MERIENDA); }
    private TipoAlimentacion clasificarVigente(ProgramacionExtendido p){return horarios==null?clasificar(p):clasificar(p,horarios.hora("cena"),horarios.horaCenaSecundaria(),horarios.hora("merienda"));}
    private static TipoAlimentacion clasificar(ProgramacionExtendido p,LocalTime cena,LocalTime cenaSecundaria,LocalTime merienda) {
		LocalDateTime inicio = p.getInicioEfectivo();
		LocalDateTime fin = p.getFinEfectivo();
		if (inicio == null || fin == null) {
			return null;
		}
		if (inicio.toLocalTime().equals(cena) || (cenaSecundaria != null && inicio.toLocalTime().equals(cenaSecundaria))) {
			return TipoAlimentacion.CENA;
		}
		if (fin.toLocalTime().equals(merienda)) {
			return TipoAlimentacion.MERIENDA;
		}
		return null;
	}

	/**
	 * Personas que pueden ir en la lista de meriendas y en la de cenas de un
	 * día, ya separadas.
	 *
	 * <p>El día se arma por <strong>inicio</strong> efectivo a propósito: en
	 * alimentación importa que la persona entró ese día (es la que se le
	 * sirve el refrigerio o la cena de ese turno), a diferencia del transporte
	 * que la recoge al terminar.
	 */
	@PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
	@Transactional(readOnly = true)
	public Candidatos candidatos(LocalDate dia) {
		Collection<Long> areaIds = areas.findByActivaTrueOrderByNombreAsc().stream().map(Area::getId).toList();
		Set<Long> visibles = alcance.areasVisibles(areaIds);
		if (visibles.isEmpty()) {
			return Candidatos.vacio();
		}
		LocalDateTime desde = dia.atStartOfDay();
		LocalDateTime hasta = dia.plusDays(1).atStartOfDay();
		var delDia = programaciones.findPorInicioEfectivoEnEstadosEnAreas(visibles, CONFIRMADOS, desde, hasta);
		Map<Long, TipoAlimentacion> liberadas = reasignables(dia);
		Map<Long, TipoAlimentacion> tipoDe = new LinkedHashMap<>();
		List<ProgramacionExtendido> clasificadas = new ArrayList<>();
		LocalTime cenaVigente=horarios==null?HORA_ENTRADA_CENA:horarios.hora("cena"),cenaSecundaria=horarios==null?HORA_ENTRADA_CENA_SECUNDARIA:horarios.horaCenaSecundaria(),meriendaVigente=horarios==null?HORA_SALIDA_MERIENDA:horarios.hora("merienda");
		for (ProgramacionExtendido p : delDia) {
            if(!p.getColaborador().disponibleEn(dia))continue;
			TipoAlimentacion tipo = liberadas.getOrDefault(p.getId(), clasificar(p,cenaVigente,cenaSecundaria,meriendaVigente));
			if (tipo != null) {
				tipoDe.put(p.getId(), tipo);
				clasificadas.add(p);
			}
		}
		// Personas que ya entraron en una lista de este día: la pantalla las
		// deshabilita y el servidor las rechaza, para no servir dos veces.
		Set<Long> enMerienda = personas.colaboradoresEnListasDe(dia, TipoAlimentacion.MERIENDA);
		Set<Long> enCena = personas.colaboradoresEnListasDe(dia, TipoAlimentacion.CENA);
		return new Candidatos(clasificadas, tipoDe, enMerienda, enCena);
	}

	/**
	 * Guarda la lista de meriendas o cenas de un día.
	 *
	 * <p>Cada persona se valida por su cuenta y los rechazos se acumulan en un
	 * resumen: que una no corresponda al tipo no debe frenar a las demás. Si
	 * ninguna pasa, no se crea la cabecera: una lista vacía en el historial
	 * solo ensucia la pantalla.
	 *
	 * @return la lista creada (nula si ninguna persona pasó) y los motivos.
	 */
	@PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
	@Transactional
	public ResultadoCreacion crearLista(LocalDate dia, TipoAlimentacion tipo, List<Long> programacionIds) {
		if (dia == null || tipo == null) {
			throw new IllegalArgumentException("Indique el dia y el tipo de alimento.");
		}
		if (programacionIds == null || programacionIds.isEmpty()) {
			throw new IllegalArgumentException("Marque al menos una persona.");
		}
        if(db!=null)db.execute("LOCK TABLE lista_alimentacion IN SHARE ROW EXCLUSIVE MODE");
		Collection<Long> areaIds = areas.findByActivaTrueOrderByNombreAsc().stream().map(Area::getId).toList();
		Set<Long> visibles = alcance.areasVisibles(areaIds);
		// El filtro de áreas va en la consulta: un id de otra área ni siquiera
		// llega de vuelta, igual que en la asignación masiva de transporte.
		List<ProgramacionExtendido> encontradas = programaciones.findByIdInAndAreaIdIn(programacionIds, visibles);
		Set<Long> enLista = new LinkedHashSet<>(personas.colaboradoresEnListasDe(dia, tipo));
        Map<Long,TipoAlimentacion> liberadas=reasignables(dia);
		String nombreTipo = tipo == TipoAlimentacion.MERIENDA ? "merienda" : "cena";

		List<String> motivos = new ArrayList<>();
		List<ProgramacionExtendido> aceptadas = new ArrayList<>();
		Set<Long> devueltas = new LinkedHashSet<>();
		encontradas.forEach(p -> devueltas.add(p.getId()));
		for (Long programacionId : programacionIds) {
			if (!devueltas.contains(programacionId)) {
				motivos.add("La programacion " + programacionId + " no esta disponible en su alcance.");
			}
		}
		LocalTime cenaVigente=horarios==null?HORA_ENTRADA_CENA:horarios.hora("cena"),cenaSecundaria=horarios==null?HORA_ENTRADA_CENA_SECUNDARIA:horarios.horaCenaSecundaria(),meriendaVigente=horarios==null?HORA_SALIDA_MERIENDA:horarios.hora("merienda");
		for (ProgramacionExtendido p : encontradas) {
			String nombre = p.getColaborador().getNombres() + " " + p.getColaborador().getApellidos();
			if (!p.getColaborador().disponibleEn(dia)) {
                motivos.add(nombre + ": colaborador inactivo, retirado o fuera de vigencia.");
            } else if (!CONFIRMADOS.contains(p.getEstado())) {
				motivos.add(nombre + ": su programacion no esta confirmada.");
			} else if (!p.getInicioEfectivo().toLocalDate().equals(dia)) {
				motivos.add(nombre + ": su turno no es de este dia.");
			} else if (liberadas.getOrDefault(p.getId(),clasificar(p,cenaVigente,cenaSecundaria,meriendaVigente)) != tipo) {
				motivos.add(nombre + ": sus horas no corresponden a " + nombreTipo + ".");
			} else if (!enLista.add(p.getColaborador().getId())) {
				motivos.add(nombre + ": ya esta en una lista de " + nombreTipo + " de este dia.");
			} else {
				aceptadas.add(p);
			}
		}
		if (aceptadas.isEmpty()) {
			return new ResultadoCreacion(null, 0, motivos);
		}

		ListaAlimentacion lista = listas.findByFechaOrderByIdDesc(dia).stream().filter(l->l.getTipo()==tipo).findFirst().orElseGet(ListaAlimentacion::new);
		lista.setFecha(dia);
		lista.setTipo(tipo);
		if(lista.getId()==null)lista.setCreadoPor(usuarios.findById(actualUsuario.principal().usuarioId())
				.orElseThrow(() -> new IllegalStateException("El usuario autenticado no existe.")));
		ListaAlimentacion guardada = listas.save(lista);
		for (ProgramacionExtendido p : aceptadas) {
			ListaAlimentacionPersona fila = new ListaAlimentacionPersona();
			fila.setLista(guardada);
			fila.setColaborador(p.getColaborador());
			// El área como estaba hoy: la lista es un documento con fecha y el
			// proveedor recibe el área del día que se armó, no la de mañana.
			fila.setArea(p.getArea());
			fila.setProgramacion(p);
			personas.save(fila);
            if(db!=null) db.update("DELETE FROM alimentacion_reasignable WHERE programacion_id=? AND fecha=?",p.getId(),dia);
		}
		auditoria.registrarEnTransaccionActual(RegistroAuditoria.de(AccionAuditada.CREAR, EntidadAuditada.LISTA_ALIMENTACION)
				.entidadId(guardada.getId()).motivo("Lista de " + nombreTipo + " guardada con " + aceptadas.size()
						+ (aceptadas.size() == 1 ? " persona" : " personas")));
		return new ResultadoCreacion(guardada, aceptadas.size(), motivos);
	}

	/**
	 * Guarda las meriendas <strong>y</strong> las cenas del día de una sola
	 * vez, con todas las candidatas que aún no estén en lista.
	 *
	 * <p>La clasificación ya la hace el servidor: marcar casilla por casilla
	 * era un paso mecánico que no cambiaba el resultado. Quien solo quiere una
	 * de las dos sigue pudiendo usar el formulario de su tarjeta.
	 *
	 * @return cuántas entraron en cada lista y qué se dejó fuera.
	 */
	@PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
	@Transactional
	public ResultadoAmbas guardarAmbas(LocalDate dia) {
		if (dia == null) {
			throw new IllegalArgumentException("Indique el dia de las listas.");
		}
		Candidatos candidatos = candidatos(dia);
		List<Long> merienda = new ArrayList<>();
		List<Long> cena = new ArrayList<>();
		for (ProgramacionExtendido p : candidatos.programaciones()) {
			TipoAlimentacion tipo = candidatos.tipoDe().get(p.getId());
			boolean yaEnLista = tipo == TipoAlimentacion.MERIENDA
					? candidatos.enListaMerienda().contains(p.getColaborador().getId())
					: candidatos.enListaCena().contains(p.getColaborador().getId());
			if (yaEnLista) {
				continue;
			}
			(tipo == TipoAlimentacion.MERIENDA ? merienda : cena).add(p.getId());
		}
		return guardarSeleccion(dia, merienda, cena);
	}

	@PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
	@Transactional
	public ResultadoAmbas guardarSeleccion(LocalDate dia, List<Long> merienda, List<Long> cena) {
		ResultadoCreacion m = merienda.isEmpty() ? new ResultadoCreacion(null, 0, List.of())
				: crearLista(dia, TipoAlimentacion.MERIENDA, merienda);
		ResultadoCreacion c = cena.isEmpty() ? new ResultadoCreacion(null, 0, List.of())
				: crearLista(dia, TipoAlimentacion.CENA, cena);
		List<String> motivos = new ArrayList<>(m.motivos());
		motivos.addAll(c.motivos());
		return new ResultadoAmbas(m.guardadas(), c.guardadas(), motivos);
	}

	/** Listas guardadas para un día, con su creador ya cargado. */
	@PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
	@Transactional(readOnly = true)
	public List<ListaAlimentacion> listasDelDia(LocalDate dia) {
		return listas.findByFechaOrderByIdDesc(dia);
	}

	/** Historial completo, de lo más reciente a lo más antiguo. */
	@PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
	@Transactional(readOnly = true)
	public List<ListaAlimentacion> historial() {
		return listas.findAllByOrderByIdDesc();
	}

	@PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
	@Transactional(readOnly = true)
	public java.util.Map<LocalDate, Long> personasPorDia(Collection<Long> ids) {
		if (ids.isEmpty()) return java.util.Map.of();
		return personas.contarPersonasPorDia(ids).stream()
				.collect(java.util.stream.Collectors.toMap(fila -> fila.getDia(), fila -> fila.getPersonas()));
	}

	/** Personas que lleva cada lista, para los listados. */
	@PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
	@Transactional(readOnly = true)
	public Map<Long, Long> conteos(Collection<Long> listaIds) {
		Map<Long, Long> conteos = new LinkedHashMap<>();
		if (listaIds == null || listaIds.isEmpty()) {
			return conteos;
		}
		for (Object[] fila : personas.contarPorLista(listaIds)) {
			conteos.put((Long) fila[0], (Long) fila[1]);
		}
		return conteos;
	}

	/** Una lista para su reporte, con el creador ya cargado. */
	@PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
	@Transactional(readOnly = true)
	public ListaAlimentacion lista(Long listaId) {
		return listas.findConCreadoPorById(listaId)
				.orElseThrow(() -> new IllegalArgumentException("La lista no existe."));
	}

	/** Personas de una lista en el orden en que se eligieron. */
	@PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
	@Transactional(readOnly = true)
	public List<ListaAlimentacionPersona> personasDe(Long listaId) {
		return personas.findByListaIdOrderByIdAsc(listaId);
	}

	/**
	 * Elimina una lista guardada y sus personas.
	 *
	 * <p>Después de borrar, las personas vuelven a estar disponibles para
	 * armar otra lista del mismo día: lo que se quitó es el documento, no la
	 * programación de nadie.
	 */
	@PreAuthorize("hasAnyRole('TALENTO_HUMANO','ADMIN')")
	@Transactional
	public void eliminarLista(Long listaId) {
		ListaAlimentacion lista = listas.findById(listaId)
				.orElseThrow(() -> new IllegalArgumentException("La lista no existe."));
		if(db!=null) db.update("INSERT INTO alimentacion_reasignable(programacion_id,fecha,tipo) SELECT programacion_id,?,? FROM lista_alimentacion_persona WHERE lista_id=? AND programacion_id IS NOT NULL ON CONFLICT(programacion_id,fecha) DO UPDATE SET tipo=EXCLUDED.tipo",lista.getFecha(),lista.getTipo().name(),listaId);
        personas.deleteByListaId(listaId);
		// Los borrados derivados entran en la sesión y se ejecutan al volcar;
		// se vuelcan aquí para que las personas desaparezcan antes que la lista.
		personas.flush();
		listas.delete(lista);
		auditoria.registrarEnTransaccionActual(RegistroAuditoria.de(AccionAuditada.ELIMINAR, EntidadAuditada.LISTA_ALIMENTACION)
				.entidadId(listaId)
				.motivo("Lista de " + (lista.getTipo() == TipoAlimentacion.MERIENDA ? "merienda" : "cena")
						+ " del " + lista.getFecha() + " eliminada"));
	}
}
