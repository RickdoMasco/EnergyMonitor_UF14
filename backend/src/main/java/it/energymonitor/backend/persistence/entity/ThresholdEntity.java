package it.energymonitor.backend.persistence.entity;

import it.energymonitor.backend.domain.ThresholdScope;
import it.energymonitor.backend.domain.ValidationLimits;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;

/**
 * Soglia su una grandezza, valida per tutti i dispositivi, per un edificio o per un dispositivo.
 * {@code scopeId} è l'id dell'edificio o del dispositivo e resta nullo per l'ambito {@code ALL}.
 */
@Entity
@Table(name = "thresholds")
@Getter
public class ThresholdEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = ValidationLimits.QUANTITY_MAX_LENGTH)
	private String quantity;

	@Enumerated(EnumType.STRING)
	@Column(name = "scope_type", nullable = false)
	private ThresholdScope scopeType;

	@Column(name = "scope_id")
	private Long scopeId;

	@Column(name = "min_value")
	private Double minValue;

	@Column(name = "max_value")
	private Double maxValue;

	private boolean active;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected ThresholdEntity() {
	}

	public ThresholdEntity(String quantity, ThresholdScope scopeType, Long scopeId, Double minValue,
			Double maxValue, boolean active, Instant createdAt) {
		this.quantity = quantity;
		this.scopeType = scopeType;
		this.scopeId = scopeId;
		this.minValue = minValue;
		this.maxValue = maxValue;
		this.active = active;
		this.createdAt = createdAt;
		this.updatedAt = createdAt;
	}

	public void update(String quantity, ThresholdScope scopeType, Long scopeId, Double minValue,
			Double maxValue, boolean active, Instant updatedAt) {
		this.quantity = quantity;
		this.scopeType = scopeType;
		this.scopeId = scopeId;
		this.minValue = minValue;
		this.maxValue = maxValue;
		this.active = active;
		this.updatedAt = updatedAt;
	}
}
