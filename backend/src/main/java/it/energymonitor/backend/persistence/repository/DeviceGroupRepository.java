package it.energymonitor.backend.persistence.repository;

import it.energymonitor.backend.persistence.entity.DeviceGroupEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeviceGroupRepository extends JpaRepository<DeviceGroupEntity, Long> {

	List<DeviceGroupEntity> findAllByOrderByNameAsc();

	boolean existsByNameIgnoreCase(String name);
}
