package it.energymonitor.backend.persistence.entity;

import it.energymonitor.backend.domain.ValidationLimits;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;

/** Una modifica a una configurazione: chi, cosa, quando, valore prima e dopo. */
@Entity
@Table(name = "audit_log")
@Getter
public class AuditLogEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "occurred_at", nullable = false)
	private Instant occurredAt;

	@Column(nullable = false, length = ValidationLimits.NAME_MAX_LENGTH)
	private String author;

	@Column(nullable = false, length = ValidationLimits.NAME_MAX_LENGTH)
	private String action;

	@Column(name = "entity_type", nullable = false, length = ValidationLimits.NAME_MAX_LENGTH)
	private String entityType;

	@Column(name = "entity_id")
	private Long entityId;

	@Column(name = "previous_value", length = ValidationLimits.AUDIT_VALUE_MAX_LENGTH)
	private String previousValue;

	@Column(name = "new_value", length = ValidationLimits.AUDIT_VALUE_MAX_LENGTH)
	private String newValue;

	protected AuditLogEntity() {
	}

	public AuditLogEntity(Instant occurredAt, String author, String action, String entityType,
			Long entityId, String previousValue, String newValue) {
		this.occurredAt = occurredAt;
		this.author = author;
		this.action = action;
		this.entityType = entityType;
		this.entityId = entityId;
		this.previousValue = previousValue;
		this.newValue = newValue;
	}
}
