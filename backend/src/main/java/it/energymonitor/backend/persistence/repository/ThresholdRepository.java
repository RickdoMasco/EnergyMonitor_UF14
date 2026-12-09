package it.energymonitor.backend.persistence.repository;

import it.energymonitor.backend.persistence.entity.ThresholdEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ThresholdRepository extends JpaRepository<ThresholdEntity, Long> {

	List<ThresholdEntity> findAllByOrderByIdAsc();

	List<ThresholdEntity> findByActiveOrderByIdAsc(boolean active);

	/** Soglie attive di una grandezza, senza distinguere maiuscole e minuscole. */
	List<ThresholdEntity> findByQuantityIgnoreCaseAndActiveTrue(String quantity);
}
