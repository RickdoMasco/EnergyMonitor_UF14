package it.energymonitor.backend.persistence.entity;

import it.energymonitor.backend.domain.ValidationLimits;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;

/** Gruppo logico di dispositivi (es. "Climatizzazione"), indipendente dall'edificio. */
@Entity
@Table(
		name = "device_groups",
		uniqueConstraints = @UniqueConstraint(name = "uk_device_groups_name", columnNames = "name"))
@Getter
public class DeviceGroupEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = ValidationLimits.NAME_MAX_LENGTH)
	private String name;

	protected DeviceGroupEntity() {
	}

	public DeviceGroupEntity(String name) {
		this.name = name;
	}
}
