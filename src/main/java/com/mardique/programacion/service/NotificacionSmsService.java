package com.mardique.programacion.service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.mardique.programacion.audit.AccionAuditada;
import com.mardique.programacion.audit.AuditoriaService;
import com.mardique.programacion.audit.EntidadAuditada;
import com.mardique.programacion.audit.RegistroAuditoria;
import com.mardique.programacion.domain.EstadoProgramacion;
import com.mardique.programacion.domain.EstadoSms;
import com.mardique.programacion.domain.NotificacionSms;
import com.mardique.programacion.domain.ProgramacionExtendido;
import com.mardique.programacion.domain.TipoSms;
import com.mardique.programacion.domain.ViajePasajero;


import com.mardique.programacion.notification.NotificacionSmsPort;
import com.mardique.programacion.repository.NotificacionSmsRepository;
import com.mardique.programacion.repository.ViajePasajeroRepository;

@Service
public class NotificacionSmsService {

	private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM");
	private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("hh:mm a", Locale.US);

	/**
	 * Reintento máximo por mensaje. Sin este tope, un número inválido reintentaba
	 * para siempre cada minuto y la cola nunca quedaba quieta.
	 */
	static final int MAX_INTENTOS = 5;


	/**
	 * Estados desde los que tiene sentido avisar la asignación: lo que ya está
	 * aprobado o en ejecución. Avisar un borrador o un rechazo confundiría a la
	 * persona con un turno que no va a cumplir.
	 */
	private static final EnumSet<EstadoProgramacion> NOTIFICABLES = EnumSet.of(EstadoProgramacion.APROBADA,
			EstadoProgramacion.AJUSTADA, EstadoProgramacion.NOTIFICADA, EstadoProgramacion.EJECUTADA,
			EstadoProgramacion.CERRADA);

	private final NotificacionSmsRepository notificaciones;
    @org.springframework.beans.factory.annotation.Autowired private org.springframework.transaction.support.TransactionTemplate transaccion;
    @jakarta.persistence.PersistenceContext private jakarta.persistence.EntityManager em;

	private final NotificacionSmsPort proveedor;
	private final AuditoriaService auditoria;

	private final ViajePasajeroRepository pasajeros;
	private final JdbcTemplate db;
	@org.springframework.beans.factory.annotation.Autowired private ConfiguracionNotificacionThService notificacionesTh;

	@Autowired
	public NotificacionSmsService(NotificacionSmsRepository notificaciones, NotificacionSmsPort proveedor,
			AuditoriaService auditoria, ViajePasajeroRepository pasajeros, JdbcTemplate db) {
		this.notificaciones = notificaciones;
		this.proveedor = proveedor;
		this.auditoria = auditoria;
		this.pasajeros = pasajeros;
		this.db = db;
	}

	/** Constructor compatible con servicios creados manualmente fuera de Spring. */
	public NotificacionSmsService(NotificacionSmsRepository notificaciones, NotificacionSmsPort proveedor,
			AuditoriaService auditoria, ViajePasajeroRepository pasajeros) {
		this(notificaciones, proveedor, auditoria, pasajeros, null);
	}

	@Transactional
	public NotificacionSms crearConfirmacion(ProgramacionExtendido programacion) {
		return crear(programacion, TipoSms.CONFIRMACION, comunicadoConAlimentacion(programacion, "Turno confirmado", programacion.getMotivo()));
	}

	@Transactional
	public NotificacionSms crearActualizacion(ProgramacionExtendido programacion) {
		boolean pendiente = programacion.getEstado() == EstadoProgramacion.ENVIADA || programacion.getEstado() == EstadoProgramacion.EN_REVISION_TH;
		return crear(programacion, TipoSms.ACTUALIZACION, comunicadoConAlimentacion(programacion,
				pendiente ? "Cambio de horario pendiente de aprobación" : "Cambio de horario", programacion.getMotivoAjuste()));
	}

	@Transactional
	public NotificacionSms crearCancelacion(ProgramacionExtendido programacion) {
		return crear(programacion, TipoSms.CANCELACION, comunicadoConAlimentacion(programacion, "Turno cancelado", null)
                + "\nEsta programación queda cancelada.");
	}

	/**
	 * Indica si una programación está en un estado desde el que tiene sentido
	 * avisar la asignación (aprobada o en ejecución).
	 */
	public static boolean esNotificable(EstadoProgramacion estado) {
		return NOTIFICABLES.contains(estado);
	}

	/**
	 * El aviso que sale cuando Talento Humano notifica un turno.
	 *
	 * <p>Es el paso del flujo en el que la persona se entera de que le toca:
	 * si ya se le asignó ruta y vehículo, el mensaje es el de asignación —con
	 * el vehículo en el que se sube—; si todavía no tiene ruta, la
	 * confirmación de siempre. En los dos casos queda en cola, sin enviar
	 * dentro de la decisión.
	 *
	 * @param programacion turno recién notificado.
	 * @return el mensaje dejado en cola (o el que ya existía).
	 * @throws IllegalStateException si el colaborador no tiene celular válido.
	 */
	@Transactional
	public NotificacionSms crearNotificacion(ProgramacionExtendido programacion) {
		boolean conVehiculo = !pasajeros.findByProgramacionId(programacion.getId()).isEmpty();
		return conVehiculo ? crearAsignacion(programacion) : crearConfirmacion(programacion);
	}

	/**
	 * Deja en cola el aviso de asignación con el detalle de lo que se le
	 * confía a la persona: horario, motivo y el vehículo en el que se sube.
	 *
	 * <p>El mensaje no lleva datos sensibles (ni salario ni documento), como
	 * exige la bitácora de SMS: solo lo necesario para que la persona sepa a
	 * qué va y en qué llega.
	 *
	 * @throws IllegalStateException si la programación no está en un estado
	 *                               notificable o el colaborador no tiene
	 *                               celular registrado.
	 */
	@Transactional
	public NotificacionSms crearAsignacion(ProgramacionExtendido programacion) {
		if (!NOTIFICABLES.contains(programacion.getEstado())) {
			throw new IllegalStateException("Solo se notifican programaciones aprobadas o en ejecucion; esta esta en "
					+ programacion.getEstado() + ".");
		}
		ViajePasajero pasajero = pasajeros.findByProgramacionId(programacion.getId()).orElse(null);
		return crear(programacion, TipoSms.ASIGNACION, conAlimentacion(programacion, smsAsignacion(programacion, pasajero)));
	}

	/** Comparte el mismo aviso entre la cola y el enlace de WhatsApp del perfil. */
	public String mensajeAsignacion(ProgramacionExtendido programacion) {
		return mensajeAsignacion(programacion, pasajeros.findByProgramacionId(programacion.getId()).orElse(null));
	}

	public String mensajeAsignacion(ProgramacionExtendido programacion, ViajePasajero pasajero) {
		return conAlimentacion(programacion, smsAsignacion(programacion, pasajero));
	}

	private String comunicadoConAlimentacion(ProgramacionExtendido turno, String asunto, String motivo) {
		return conAlimentacion(turno, comunicado(turno, asunto, motivo));
	}

	/** Añade al aviso la comida que realmente está guardada para esa programación. */
	private String conAlimentacion(ProgramacionExtendido turno, String mensaje) {
		if (db == null) return mensaje;
		List<String> tipos = db.queryForList("""
				SELECT DISTINCT la.tipo
				  FROM lista_alimentacion_persona lap
			  JOIN lista_alimentacion la ON la.id=lap.lista_id
			 WHERE lap.programacion_id=? AND la.fecha=?
			 ORDER BY la.tipo
				""", String.class, turno.getId(), turno.getInicioEfectivo().toLocalDate());
		boolean merienda = tipos.contains("MERIENDA");
		boolean cena = tipos.contains("CENA");
		String detalle = merienda && cena ? "Merienda y cena asignadas."
				: merienda ? "Merienda asignada."
				: cena ? "Cena asignada."
				: "Sin merienda ni cena asignadas.";
		return mensaje + "\n\n• *Alimentación:* " + detalle;
	}

	static String smsAsignacion(ProgramacionExtendido turno, ViajePasajero pasajero) {
		String aviso = comunicado(turno, "Turno confirmado", turno.getMotivo());
		if (pasajero == null) return aviso;
		var vehiculo = pasajero.getViaje().getVehiculo();
		var texto = new StringBuilder(aviso).append("\n\n*Transporte asignado*")
				.append("\n• *Vehículo:* ").append(vehiculo.getPlaca());
		if (vehiculo.getConductor() != null && !vehiculo.getConductor().isBlank()) {
			texto.append("\n• *Conductor:* ").append(vehiculo.getConductor().strip());
		}
		var persona = pasajero.getColaborador();
		if (persona != null) {
			String lugar = persona.getLugarResidencia();
			String ubicacion = persona.getUbicacionResidencia();
			String punto = persona.getPuntoResidencia();
			if (lugar != null && ubicacion != null && barrio(lugar).equalsIgnoreCase(barrio(ubicacion))) {
				punto = lugar.strip().length() >= ubicacion.strip().length() ? lugar.strip() : ubicacion.strip();
			}
			texto.append("\n• *Ruta:* ").append(punto);
		}
		return texto.toString();
	}

	private static String barrio(String valor) {
		return valor.strip().replaceFirst("(?iu)^barrio\\s+", "").replaceAll("\\s+", " ");
	}

    private static String comunicado(ProgramacionExtendido turno, String asunto, String motivo) {
        String tipo = switch (turno.getTipo()) {
            case EXTENDIDO -> "Extendido";
            case INGRESO -> "Ingreso";
            case SABADO -> "Sábado";
            case DOMINGO -> "Domingo";
            case FESTIVO -> "Festivo";
        };
        var inicio = turno.getInicioEfectivo();
        var fin = turno.getFinEfectivo();
        String horario = inicio.toLocalDate().equals(fin.toLocalDate())
                ? inicio.format(FECHA) + " de " + inicio.format(HORA) + " a " + fin.format(HORA)
                : inicio.format(FECHA) + " " + inicio.format(HORA) + " a " + fin.format(FECHA) + " " + fin.format(HORA);
        String aviso = "*SOCIEDAD PORTUARIA MARDIQUE*\nTalento Humano | _" + asunto + "_\n\n*"
                + turno.getColaborador().getNombreCompleto().strip().toUpperCase(Locale.ROOT)
                + "*\n• *Turno:* " + tipo + "\n• *Horario:* " + horario;
        return motivo == null || motivo.isBlank() ? aviso : aviso + "\n• *Motivo:* " + motivo;
    }

	/**
	 * Enlace de WhatsApp con el mensaje ya armado: la vía gratuita de avisar a
	 * la persona. El celular colombiano a diez dígitos se marca con el 57.
	 *
	 * @param celular celular del colaborador; sin uno no hay enlace.
	 * @param mensaje texto del mensaje, codificado para la URL.
	 * @return la URL wa.me, o {@code null} si no hay celular.
	 */
	public static String whatsappEnlace(String celular, String mensaje) {
		if (celular == null || celular.isBlank()) {
			return null;
		}
		String digitos = celular.replaceAll("\\D", "");
		if (digitos.isEmpty()) {
			return null;
		}
		if (digitos.length() == 10) {
			digitos = "57" + digitos;
		}
		return "https://wa.me/" + digitos + "?text="
				+ URLEncoder.encode(mensaje, StandardCharsets.UTF_8);
	}

	/**
	 * Página de la bandeja de SMS para la pantalla de Talento Humano.
	 *
	 * @param estado estado a filtrar, o {@code null} para todos.
	 * @param pagina número de página, desde cero.
	 * @return los mensajes más recientes primero.
	 */
	@Transactional(readOnly = true)
	public Page<NotificacionSms> bandeja(EstadoSms estado, int pagina) {
		PageRequest solicitud = PageRequest.of(Math.max(0, pagina), 50);
		return estado == null ? notificaciones.findByEnvioWhatsappTrueOrderByCreatedAtDesc(solicitud)
				: notificaciones.findByEnvioWhatsappTrueAndEstadoOrderByCreatedAtDesc(estado, solicitud);
	}

	/** Comprueba que Evolution esté conectado antes de crear un aviso manual. */
	public void verificarConexionWhatsapp() {
		proveedor.verificarConexion();
	}

	/** Procesa mensajes pendientes sin revertir la decision de TH. */
	@Scheduled(fixedDelayString = "${app.sms.reintento-ms:60000}")
	public void procesarPendientes() {
        var ids = notificaciones.pendientesDeEnvio(LocalDateTime.now(),
                MAX_INTENTOS, PageRequest.of(0, 50));
        for (Long id : ids) {
            transaccion.executeWithoutResult(tx -> {
                var aviso = notificaciones.bloquearEnvio(id).orElse(null);
                if (aviso != null && aviso.isEnvioWhatsapp() && !aviso.isEnvioAndroid()
                        && (aviso.getEstado() == EstadoSms.PENDIENTE || aviso.getEstado() == EstadoSms.FALLIDO)
                        && (aviso.getProximaConsulta() == null || !aviso.getProximaConsulta().isAfter(LocalDateTime.now()))
                        && !aviso.getCelularDestino().isBlank() && (aviso.getEstado() == EstadoSms.PENDIENTE && aviso.getIdMensajeProveedor() != null || aviso.getIntentos() < MAX_INTENTOS)) {
                    enviar(aviso);
                }
            });
        }
    }

	private NotificacionSms crear(ProgramacionExtendido programacion, TipoSms tipo, String mensaje) {
		String celular;
		try {
			celular = celularEnviado(programacion.getColaborador().getCelular());
		} catch (IllegalStateException | IllegalArgumentException e) {
			if (tipo != TipoSms.ACTUALIZACION && tipo != TipoSms.CANCELACION) throw e;
			// La decisión sobre el turno conserva su efecto aunque falte el contacto.
			celular = "";
		}
		if (tipo == TipoSms.CONFIRMACION || tipo == TipoSms.ASIGNACION) proveedor.verificarConexion();
        EstadoSms estado = celular.isEmpty() ? EstadoSms.FALLIDO : EstadoSms.PENDIENTE;
		String error = celular.isEmpty() ? "Registre un celular válido en el perfil y reintente el aviso." : null;
		List<NotificacionSms> anteriores = notificaciones.findByProgramacionIdOrderByCreatedAtAsc(programacion.getId());
		for (NotificacionSms anterior : anteriores.reversed()) {
			if (!anterior.isEnvioWhatsapp() || anterior.getTipo() != tipo || anterior.getEstado()==EstadoSms.CANCELADO) {
				continue;
			}
			if (mensaje.equals(anterior.getMensaje()) && celular.equals(anterior.getCelularDestino())) {
				return anterior;
			}
			if (anterior.getEstado() == EstadoSms.ENVIADO || anterior.getIdMensajeProveedor() != null) {
				// El aviso anterior ya llegó a la persona: lo que sigue es un
				// mensaje nuevo y no una corrección del que está en cola.
				break;
			}
			// El turno cambió (horario, motivo o vehículo) y el aviso sigue en
			// cola o fallido: se reemplaza en el lugar, sin duplicar filas.
			anterior.setMensaje(mensaje);
            anterior.setPartesAceptadas(0);
            anterior.setIdMensajeProveedor(null);
			anterior.setCelularDestino(celular);
			anterior.setEnvioWhatsapp(true);
			anterior.setEstado(estado);
			anterior.setIntentos(0);
            anterior.setProximaConsulta(null);
			anterior.setUltimoError(error);
			return notificaciones.save(anterior);
		}
		NotificacionSms notificacion = new NotificacionSms();
		notificacion.setEnvioWhatsapp(true);
        notificacion.setColaborador(programacion.getColaborador());
		notificacion.setProgramacion(programacion);
		notificacion.setTipo(tipo);
		notificacion.setCelularDestino(celular);
		notificacion.setMensaje(mensaje);
		notificacion.setEstado(estado);
		notificacion.setUltimoError(error);
		notificacion.setIntentos(0);
		NotificacionSms guardada = notificaciones.save(notificacion);
		auditoria.registrarEnTransaccionActual(RegistroAuditoria.de(AccionAuditada.NOTIFICAR,
				EntidadAuditada.NOTIFICACION_SMS).entidadId(guardada.getId()).motivo(error == null ? "SMS dejado en cola" : error));
		return guardada;
	}

	/**
	 * El celular tal como se va a marcar: diez dígitos colombianos, sin símbolos.
	 *
	 * <p>Un celular mal escrito no llega a tiempo de avisar nada, así que se
	 * rechaza aquí —antes de dejar nada en cola— con un mensaje que dice el
	 * formato esperado. El número con código de país ({@code 57} + diez) se
	 * normaliza a los diez; así el proveedor y el enlace de WhatsApp marcan lo
	 * mismo.
	 *
	 * @param celular celular guardado en el colaborador.
	 * @return los diez dígitos, listos para el proveedor.
	 * @throws IllegalStateException si no tiene celular.
	 * @throws IllegalArgumentException si el número no es colombiano válido.
	 */
	static String celularEnviado(String celular) {
		if (celular == null || celular.isBlank()) {
			throw new IllegalStateException("El colaborador no tiene celular registrado para SMS.");
		}
		String digitos = celular.replaceAll("\\D", "");
		if (digitos.length() == 12 && digitos.startsWith("57")) {
			digitos = digitos.substring(2);
		}
		if (digitos.length() != 10 || !digitos.startsWith("3")) {
			throw new IllegalArgumentException("Celular invalido (" + celular.trim()
					+ "): se espera un numero colombiano de 10 digitos que empiece por 3, por ejemplo 3001234567.");
		}
		return digitos;
	}

	/**
	 * Pone un mensaje fallido en cola de nuevo, con las cuentas a cero.
	 *
	 * <p>Es el reintento manual de la bandeja: la cola automática se rinde al
	 * tope de {@link #MAX_INTENTOS} y ahí el mensaje se queda FALLIDO para
	 * siempre; si el celular se corrigió o el proveedor volvió, alguien tiene
	 * que poder pedir otro intento.
	 *
	 * @param id identificador del mensaje.
	 * @throws NoSuchElementException si el mensaje no existe.
	 * @throws IllegalStateException si el mensaje no está fallido.
	 */
	@Transactional
	public void reintentar(Long id) {
		NotificacionSms notificacion = notificaciones.findById(id)
				.orElseThrow(() -> new NoSuchElementException("No existe el mensaje SMS " + id + "."));
		if(em!=null)em.refresh(notificacion,jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
		if (!notificacion.isEnvioWhatsapp()) {
            throw new IllegalStateException("Este aviso pertenece a otro canal.");
        }
        if (notificacion.getEstado() != EstadoSms.FALLIDO) {
			throw new IllegalStateException(
					"Solo se reintantan los mensajes fallidos; este esta en " + notificacion.getEstado() + ".");
		}
		if (notificacion.getTipo() == TipoSms.AVISO_TALENTO_HUMANO) {
			String destino = notificacionesTh.telefono();
			if (destino == null || destino.isBlank())
				throw new IllegalStateException("Configure el teléfono de Talento Humano en Sistemas antes de reintentar este aviso.");
			notificacion.setCelularDestino(destino);
		} else if ("".equals(notificacion.getCelularDestino())) {
			if (notificacion.getColaborador() == null)
				throw new IllegalStateException("El aviso no tiene número de destino. Configure el teléfono de Talento Humano y vuelva a generar el aviso.");
			notificacion.setCelularDestino(celularEnviado(notificacion.getColaborador().getCelular()));
		}
		proveedor.verificarConexion();
        notificacion.setProximaConsulta(null);
        notificacion.setIdMensajeProveedor(null);
        notificacion.setEstado(EstadoSms.PENDIENTE);
		notificacion.setIntentos(0);
		notificacion.setUltimoError(null);
		notificaciones.save(notificacion);
		auditoria.registrarEnTransaccionActual(RegistroAuditoria.de(AccionAuditada.NOTIFICAR,
				EntidadAuditada.NOTIFICACION_SMS).entidadId(notificacion.getId()).motivo("Reintento manual"));
	}

	void enviar(NotificacionSms notificacion) {
		String id = notificacion.getIdMensajeProveedor();
        try {
            if (id == null) {
                notificacion.setIntentos(notificacion.getIntentos() + 1);
                proveedor.verificarConexion();
                id = proveedor.enviar(notificacion.getCelularDestino(), notificacion.getMensaje());
                if (id == null || id.isBlank()) throw new IllegalStateException("WhatsApp no devolvió el identificador del mensaje.");
                notificacion.setIdMensajeProveedor(id);
            }
            if (proveedor.envioConfirmado(id)) {
                notificacion.setEstado(EstadoSms.ENVIADO);
                notificacion.setEnviadoAt(LocalDateTime.now());
                notificacion.setUltimoError(null);
                notificacion.setProximaConsulta(null);
            } else {
                esperarConfirmacion(notificacion);
            }
        } catch (NotificacionSmsPort.EnvioRechazado e) {
            notificacion.setEstado(EstadoSms.FALLIDO);
            notificacion.setIntentos(MAX_INTENTOS);
            notificacion.setUltimoError(e.getMessage());
        } catch (RuntimeException e) {
            if (id != null) {
                esperarConfirmacion(notificacion);
            } else {
                notificacion.setEstado(EstadoSms.FALLIDO);
                notificacion.setUltimoError(e instanceof NotificacionSmsPort.SinConexion ? e.getMessage()
                        : "WhatsApp no confirmó el envío. Revise la conexión y el número del colaborador.");
                notificacion.setProximaConsulta(LocalDateTime.now().plusMinutes(1));
            }
        }
        notificaciones.save(notificacion);
    }

    private void esperarConfirmacion(NotificacionSms aviso) {
        aviso.setEstado(EstadoSms.PENDIENTE);
        aviso.setUltimoError("Pendiente de confirmación de WhatsApp.");
        var ahora = LocalDateTime.now();
        boolean antiguo = aviso.getCreatedAt() != null && aviso.getCreatedAt().isBefore(ahora.minusDays(1));
        aviso.setProximaConsulta(antiguo ? ahora.plusDays(1) : ahora.plusMinutes(1));
    }
}
