package it.energymonitor.backend.persistence.repository;

import it.energymonitor.backend.persistence.entity.BuildingEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BuildingRepository extends JpaRepository<BuildingEntity, Long> {

	List<BuildingEntity> findAllByOrderByNameAsc();

	boolean existsByNameIgnoreCase(String name);
}
