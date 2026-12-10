package it.energymonitor.backend.persistence.repository;

import it.energymonitor.backend.persistence.entity.AnomalyEntity;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AnomalyRepository
		extends JpaRepository<AnomalyEntity, Long>, JpaSpecificationExecutor<AnomalyEntity> {

	/**
	 * Legge l'anomalia bloccando la riga fino alla fine della transazione: due prese visione
	 * contemporanee vengono eseguite una dopo l'altra e la seconda trova l'anomalia già presa.
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from AnomalyEntity a where a.id = :id")
	Optional<AnomalyEntity> findByIdForUpdate(@Param("id") Long id);

	/**
	 * Anomalia con misura, dispositivo e grandezza già caricati: usabile anche fuori da una
	 * transazione (per esempio mentre si attende il servizio AI).
	 */
	@Query("""
			select a from AnomalyEntity a
			join fetch a.measurement m
			join fetch m.simulator
			join fetch m.quantity
			where a.id = :id
			""")
	Optional<AnomalyEntity> findWithMeasurementById(@Param("id") Long id);
}
