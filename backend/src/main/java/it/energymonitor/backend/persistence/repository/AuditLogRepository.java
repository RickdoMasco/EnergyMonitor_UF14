package it.energymonitor.backend.persistence.repository;

import it.energymonitor.backend.persistence.entity.AuditLogEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditLogRepository extends JpaRepository<AuditLogEntity, Long> {

	List<AuditLogEntity> findAllByOrderByOccurredAtDescIdDesc();

	List<AuditLogEntity> findByEntityTypeOrderByOccurredAtDescIdDesc(String entityType);
}
