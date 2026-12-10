package it.energymonitor.backend.persistence.entity;

import it.energymonitor.backend.domain.AnomalyType;
import it.energymonitor.backend.domain.ValidationLimits;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.Getter;

/**
 * Superamento di una soglia da parte di una misura. Grandezza, valore, unità e limite sono
 * copiati al momento della generazione: se la soglia viene modificata in seguito l'anomalia
 * continua a mostrare il limite effettivamente superato. La misura originale non viene mai
 * modificata; la presa visione aggiorna solo {@code acknowledgedBy} e {@code acknowledgedAt}.
 */
@Entity
@Table(
		name = "anomalies",
		indexes = @Index(name = "idx_anomalies_occurred_at", columnList = "occurred_at"))
@Getter
public class AnomalyEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "measurement_id", nullable = false)
	private MeasurementEntity measurement;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "threshold_id", nullable = false)
	private ThresholdEntity threshold;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private AnomalyType type;

	@Column(nullable = false, length = ValidationLimits.QUANTITY_MAX_LENGTH)
	private String quantity;

	@Column(name = "measured_value", nullable = false)
	private double measuredValue;

	@Column(nullable = false, length = ValidationLimits.UNIT_MAX_LENGTH)
	private String unit;

	@Column(name = "limit_value", nullable = false)
	private double limitValue;

	@Column(name = "occurred_at", nullable = false)
	private Instant occurredAt;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "acknowledged_by", length = ValidationLimits.NAME_MAX_LENGTH)
	private String acknowledgedBy;

	@Column(name = "acknowledged_at")
	private Instant acknowledgedAt;

	protected AnomalyEntity() {
	}

	public AnomalyEntity(MeasurementEntity measurement, ThresholdEntity threshold, AnomalyType type,
			double limitValue, Instant createdAt) {
		this.measurement = measurement;
		this.threshold = threshold;
		this.type = type;
		this.quantity = measurement.getQuantity().getName();
		this.measuredValue = measurement.getValue();
		this.unit = measurement.getUnit();
		this.limitValue = limitValue;
		this.occurredAt = measurement.getMeasuredAt();
		this.createdAt = createdAt;
	}

	public boolean isAcknowledged() {
		return acknowledgedAt != null;
	}

	public void acknowledge(String author, Instant when) {
		this.acknowledgedBy = author;
		this.acknowledgedAt = when;
	}
}
