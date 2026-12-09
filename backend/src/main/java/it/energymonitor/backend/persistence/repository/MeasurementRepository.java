package it.energymonitor.backend.persistence.repository;

import it.energymonitor.backend.persistence.entity.MeasurementEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MeasurementRepository
		extends JpaRepository<MeasurementEntity, Long>, JpaSpecificationExecutor<MeasurementEntity> {

	/**
	 * Ultima misura per ogni coppia (dispositivo, grandezza); i filtri nulli sono ignorati.
	 * Se due misure della stessa coppia hanno lo stesso istante massimo tornano entrambe
	 * (la più recente per id per prima): la deduplica è nel service.
	 */
	@Query("""
			select m from MeasurementEntity m
			join fetch m.simulator s
			join fetch m.quantity q
			where (:simulatorId is null or s.id = :simulatorId)
			and (:buildingId is null or s.building.id = :buildingId)
			and (:groupId is null or s.group.id = :groupId)
			and m.measuredAt = (
				select max(m2.measuredAt) from MeasurementEntity m2
				where m2.simulator = m.simulator and m2.quantity = m.quantity)
			order by s.id, q.name, m.id desc
			""")
	List<MeasurementEntity> findLatest(
			@Param("simulatorId") Long simulatorId,
			@Param("buildingId") Long buildingId,
			@Param("groupId") Long groupId);
}
