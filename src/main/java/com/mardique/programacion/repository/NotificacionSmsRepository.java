package com.mardique.programacion.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import com.mardique.programacion.domain.EstadoSms;
import com.mardique.programacion.domain.NotificacionSms;

public interface NotificacionSmsRepository extends JpaRepository<NotificacionSms, Long> {
    @org.springframework.data.jpa.repository.Query("""
        select n.id from NotificacionSms n where n.envioWhatsapp = true and n.envioAndroid = false
        and n.estado in (PENDIENTE, FALLIDO) and ((n.estado = PENDIENTE and n.idMensajeProveedor is not null) or n.intentos < :max) and n.celularDestino <> ''
        and (n.proximaConsulta is null or n.proximaConsulta <= :limite) order by n.proximaConsulta nulls first, n.id
        """)
    List<Long> pendientesDeEnvio(LocalDateTime limite, int max, Pageable pagina);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select n from NotificacionSms n where n.id = :id")
    java.util.Optional<NotificacionSms> bloquearEnvio(Long id);

	/**
	 * SMS pendientes de reintento. La toma el proceso programado con
	 * {@code @Scheduled}.
	 */
	List<NotificacionSms> findByEstadoInAndCreatedAtLessThan(Collection<EstadoSms> estados,
			LocalDateTime limite);

	/**
	 * Pantalla de fallos de Talento Humano. Con el grafo de colaborador y
	 * programación la vista pinta sin sesión abierta (la app corre con
	 * {@code open-in-view=false}).
	 */
	@EntityGraph(attributePaths = { "colaborador", "programacion" })
	Page<NotificacionSms> findByEnvioWhatsappTrueAndEstadoOrderByCreatedAtDesc(EstadoSms estado, Pageable pageable);

	@EntityGraph(attributePaths = { "colaborador", "programacion" })
	Page<NotificacionSms> findByEnvioWhatsappTrueOrderByCreatedAtDesc(Pageable pageable);

	List<NotificacionSms> findTop1ByCelularDestinoAndIdGreaterThanEqualAndEstadoInAndIntentosLessThanOrderByCreatedAtAsc(
            String celular, long desde, Collection<EstadoSms> estados, int intentos);

    @org.springframework.data.jpa.repository.Query("select coalesce(max(n.id), 0) + 1 from NotificacionSms n")
    long siguienteIdParaDemo();

    List<NotificacionSms> findFirstByEnvioAndroidTrueAndEstadoInAndIntentosLessThanOrderByIdAsc(
            Collection<EstadoSms> estados, int intentos);

    List<NotificacionSms> findFirstByEnvioWhatsappTrueAndEstadoInAndIntentosLessThanOrderByIdAsc(
            Collection<EstadoSms> estados, int intentos);

    long countByEstado(EstadoSms estado);

	List<NotificacionSms> findByProgramacionIdOrderByCreatedAtAsc(Long programacionId);

	/** Los SMS de un listado de programaciones, para el perfil del colaborador. */
	List<NotificacionSms> findByProgramacionIdIn(Collection<Long> programacionIds);
}
