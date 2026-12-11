package it.energymonitor.backend.persistence.entity;

import it.energymonitor.backend.domain.IngestionOutcome;
import it.energymonitor.backend.domain.ValidationLimits;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;

@Entity
@Table(
		name = "sensor_simulators",
		uniqueConstraints = {
				@UniqueConstraint(name = "uk_sensor_simulators_ip_address", columnNames = "ip_address"),
				@UniqueConstraint(name = "uk_sensor_simulators_mac_address", columnNames = "mac_address")
		})
@Getter
public class SensorSimulatorEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "ip_address", nullable = false, unique = true)
	private String ipAddress;

	@Column(name = "mac_address", nullable = false, unique = true)
	private String macAddress;

	private boolean functioning;

	// Colonne nullable: ddl-auto=update deve poterle aggiungere a tabelle che contengono già righe
	@Column(name = "last_contact_at")
	private Instant lastContactAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "last_outcome")
	private IngestionOutcome lastOutcome;

	@Column(name = "last_outcome_reason", length = ValidationLimits.OUTCOME_REASON_MAX_LENGTH)
	private String lastOutcomeReason;

	// Facoltativi: un dispositivo può essere registrato prima di essere assegnato
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "building_id")
	private BuildingEntity building;

	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "group_id")
	private DeviceGroupEntity group;

	protected SensorSimulatorEntity() {
	}

	public SensorSimulatorEntity(String ipAddress, String macAddress) {
		this.ipAddress = ipAddress;
		this.macAddress = macAddress;
		this.functioning = true;
	}

	public void assign(BuildingEntity building, DeviceGroupEntity group) {
		this.building = building;
		this.group = group;
	}

	/** Un dispositivo disattivato non accetta nuove misure; lo storico resta consultabile. */
	public void changeFunctioning(boolean functioning) {
		this.functioning = functioning;
	}

	public void recordContact(IngestionOutcome outcome, String reason, Instant contactAt) {
		this.lastOutcome = outcome;
		this.lastOutcomeReason = truncate(reason);
		this.lastContactAt = contactAt;
	}

	private String truncate(String reason) {
		if (reason == null || reason.length() <= ValidationLimits.OUTCOME_REASON_MAX_LENGTH) {
			return reason;
		}
		return reason.substring(0, ValidationLimits.OUTCOME_REASON_MAX_LENGTH);
	}
}
