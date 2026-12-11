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

@Entity
@Table(
		name = "buildings",
		uniqueConstraints = @UniqueConstraint(name = "uk_buildings_name", columnNames = "name"))
@Getter
public class BuildingEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = ValidationLimits.NAME_MAX_LENGTH)
	private String name;

	@Column(length = ValidationLimits.ADDRESS_MAX_LENGTH)
	private String address;

	protected BuildingEntity() {
	}

	public BuildingEntity(String name, String address) {
		this.name = name;
		this.address = address;
	}
}
