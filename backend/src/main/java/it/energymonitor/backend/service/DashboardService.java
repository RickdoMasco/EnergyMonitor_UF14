package it.energymonitor.backend.service;

import it.energymonitor.backend.domain.AnomalyType;
import it.energymonitor.backend.domain.DashboardAnomaly;
import it.energymonitor.backend.domain.DashboardAnomalySeverity;
import it.energymonitor.backend.domain.DashboardData;
import it.energymonitor.backend.domain.DashboardKpi;
import it.energymonitor.backend.domain.DashboardKpiStatus;
import it.energymonitor.backend.domain.DashboardScope;
import it.energymonitor.backend.domain.DashboardScopes;
import it.energymonitor.backend.domain.DashboardTrendPoint;
import it.energymonitor.backend.domain.Measurement;
import it.energymonitor.backend.domain.SourceStatus;
import it.energymonitor.backend.persistence.entity.AnomalyEntity;
import it.energymonitor.backend.persistence.entity.SensorSimulatorEntity;
import it.energymonitor.backend.persistence.repository.AnomalyRepository;
import it.energymonitor.backend.persistence.repository.BuildingRepository;
import it.energymonitor.backend.persistence.repository.DeviceGroupRepository;
import it.energymonitor.backend.persistence.repository.SensorSimulatorRepository;
import it.energymonitor.backend.service.MeasurementQueryService.HistoryFilter;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Dashboard di sintesi per edificio o gruppo di dispositivi: indicatori aggregati, trend orario
 * della potenza, anomalie recenti e freschezza dei dati. Riusa lo stato delle sorgenti
 * ({@link SourceStatusService}) e la consultazione delle misure ({@link MeasurementQueryService}).
 */
@Service
@Transactional(readOnly = true)
public class DashboardService {

	public static final String SCOPE_BUILDING = "building";
	public static final String SCOPE_GROUP = "group";
	private static final List<String> SCOPE_TYPES = List.of(SCOPE_BUILDING, SCOPE_GROUP);

	static final String KPI_DEVICES_ONLINE = "Dispositivi online";
	static final String KPI_OPEN_ANOMALIES = "Anomalie da gestire";
	static final String KPI_CURRENT_POWER = "Potenza attuale";
	static final String KPI_AVERAGE_TEMPERATURE = "Temperatura media";
	static final String KPI_AVERAGE_HUMIDITY = "Umidità media";

	static final String POWER = "power";
	static final String TEMPERATURE = "temperature";
	static final String HUMIDITY = "humidity";
	static final String POWER_UNIT = "kW";
	static final String TEMPERATURE_UNIT = "Cel";
	static final String HUMIDITY_UNIT = "%";

	/** Da questo numero di anomalie da gestire in su l'indicatore è critico (da 1 è warning). */
	static final long OPEN_ANOMALIES_CRITICAL_FROM = 3;

	/** Fuso orario delle etichette del trend. */
	static final ZoneId DASHBOARD_ZONE = ZoneId.of("Europe/Rome");
	static final int TREND_HOURS = 24;
	private static final Duration ONE_HOUR = Duration.ofHours(1);
	private static final DateTimeFormatter HOUR_LABEL = DateTimeFormatter.ofPattern("HH:00");

	static final int RECENT_ANOMALIES = 10;

	/** Scostamento relativo dal limite oltre il quale l'anomalia è critica, alta, media. */
	static final double CRITICAL_DEVIATION = 0.50;
	static final double HIGH_DEVIATION = 0.20;
	static final double MEDIUM_DEVIATION = 0.05;

	private static final int AVERAGE_DECIMALS = 1;
	private static final int POWER_DECIMALS = 2;
	private static final String DEVICES_SEPARATOR = " / ";

	private static final String ID = "id";
	private static final String MEASUREMENT = "measurement";
	private static final String SIMULATOR = "simulator";
	private static final String BUILDING = "building";
	private static final String GROUP = "group";
	private static final String OCCURRED_AT = "occurredAt";
	private static final String ACKNOWLEDGED_AT = "acknowledgedAt";

	private final BuildingRepository buildingRepository;
	private final DeviceGroupRepository groupRepository;
	private final SensorSimulatorRepository simulatorRepository;
	private final AnomalyRepository anomalyRepository;
	private final SourceStatusService sourceStatusService;
	private final MeasurementQueryService measurementQueryService;
	private final Clock clock;
	private final Duration offlineAfter;

	public DashboardService(
			BuildingRepository buildingRepository,
			DeviceGroupRepository groupRepository,
			SensorSimulatorRepository simulatorRepository,
			AnomalyRepository anomalyRepository,
			SourceStatusService sourceStatusService,
			MeasurementQueryService measurementQueryService,
			Clock clock,
			@Value("${energymonitor.sources.offline-after-seconds}") long offlineAfterSeconds) {
		this.buildingRepository = buildingRepository;
		this.groupRepository = groupRepository;
		this.simulatorRepository = simulatorRepository;
		this.anomalyRepository = anomalyRepository;
		this.sourceStatusService = sourceStatusService;
		this.measurementQueryService = measurementQueryService;
		this.clock = clock;
		this.offlineAfter = Duration.ofSeconds(offlineAfterSeconds);
	}

	/** Ambito risolto: esattamente uno tra buildingId e groupId è valorizzato. */
	private record Scope(Long buildingId, Long groupId) {
	}

	public DashboardScopes getScopes() {
		List<DashboardScope> buildings = buildingRepository.findAllByOrderByNameAsc().stream()
				.map(building -> new DashboardScope(building.getId(), building.getName(), SCOPE_BUILDING))
				.toList();
		List<DashboardScope> groups = groupRepository.findAllByOrderByNameAsc().stream()
				.map(group -> new DashboardScope(group.getId(), group.getName(), SCOPE_GROUP))
				.toList();
		return new DashboardScopes(buildings, groups);
	}

	/**
	 * Dashboard dell'ambito indicato. {@code scopeType} diverso da {@code building}/{@code group}
	 * è un errore di richiesta; un {@code scopeId} inesistente è un riferimento sconosciuto.
	 */
	public DashboardData getDashboard(String scopeType, Long scopeId) {
		Scope scope = resolve(scopeType, scopeId);
		Instant now = clock.instant();
		List<SensorSimulatorEntity> devices = scope.buildingId() != null
				? simulatorRepository.findByBuildingIdOrderByIdAsc(scope.buildingId())
				: simulatorRepository.findByGroupIdOrderByIdAsc(scope.groupId());
		List<Measurement> latest =
				measurementQueryService.getLatest(null, scope.buildingId(), scope.groupId());
		List<Measurement> fresh = latest.stream()
				.filter(measurement -> !isOlderThanOfflineThreshold(measurement.measuredAt(), now))
				.toList();

		List<DashboardKpi> kpis = List.of(
				devicesOnline(devices, now),
				openAnomalies(anomalyRepository.count(anomaliesOf(scope).and(notAcknowledged()))),
				new DashboardKpi(KPI_CURRENT_POWER,
						round(sum(fresh, POWER), POWER_DECIMALS), POWER_UNIT, null),
				new DashboardKpi(KPI_AVERAGE_TEMPERATURE,
						round(average(fresh, TEMPERATURE), AVERAGE_DECIMALS), TEMPERATURE_UNIT, null),
				new DashboardKpi(KPI_AVERAGE_HUMIDITY,
						round(average(fresh, HUMIDITY), AVERAGE_DECIMALS), HUMIDITY_UNIT, null));

		Instant lastUpdatedAt = latest.stream()
				.map(Measurement::measuredAt)
				.max(Comparator.naturalOrder())
				.orElse(null);
		boolean stale = lastUpdatedAt == null || isOlderThanOfflineThreshold(lastUpdatedAt, now);

		return new DashboardData(kpis, trend(scope, now), recentAnomalies(scope), lastUpdatedAt, stale);
	}

	/**
	 * Un valore più vecchio della soglia offline viene da un dispositivo che non trasmette più:
	 * non entra negli indicatori, così potenza e medie descrivono solo i dispositivi attivi.
	 */
	private boolean isOlderThanOfflineThreshold(Instant measuredAt, Instant now) {
		return Duration.between(measuredAt, now).compareTo(offlineAfter) > 0;
	}

	private Scope resolve(String scopeType, Long scopeId) {
		String type = scopeType == null ? "" : scopeType.trim().toLowerCase(Locale.ROOT);
		if (!SCOPE_TYPES.contains(type)) {
			throw new IllegalArgumentException(
					"scopeType deve essere uno tra " + String.join(", ", SCOPE_TYPES));
		}
		if (SCOPE_BUILDING.equals(type)) {
			if (!buildingRepository.existsById(scopeId)) {
				throw new UnknownReferenceException("edificio non trovato: " + scopeId);
			}
			return new Scope(scopeId, null);
		}
		if (!groupRepository.existsById(scopeId)) {
			throw new UnknownReferenceException("gruppo non trovato: " + scopeId);
		}
		return new Scope(null, scopeId);
	}

	/** Tutti online (o nessun dispositivo): normal; nessuno online: critical; altrimenti warning. */
	private DashboardKpi devicesOnline(List<SensorSimulatorEntity> devices, Instant now) {
		long total = devices.size();
		long online = devices.stream()
				.filter(device -> sourceStatusService.statusOf(device, now) == SourceStatus.ONLINE)
				.count();
		DashboardKpiStatus status;
		if (online == total) {
			status = DashboardKpiStatus.NORMAL;
		} else if (online == 0) {
			status = DashboardKpiStatus.CRITICAL;
		} else {
			status = DashboardKpiStatus.WARNING;
		}
		return new DashboardKpi(KPI_DEVICES_ONLINE, online + DEVICES_SEPARATOR + total, null, status);
	}

	private static DashboardKpi openAnomalies(long open) {
		DashboardKpiStatus status;
		if (open == 0) {
			status = DashboardKpiStatus.NORMAL;
		} else if (open < OPEN_ANOMALIES_CRITICAL_FROM) {
			status = DashboardKpiStatus.WARNING;
		} else {
			status = DashboardKpiStatus.CRITICAL;
		}
		return new DashboardKpi(KPI_OPEN_ANOMALIES, open, null, status);
	}

	/**
	 * Potenza totale media di ogni ora nelle ultime {@link #TREND_HOURS} ore, dall'inizio dell'ora
	 * corrente all'indietro: un punto per ogni ora con dati, in ordine cronologico. Per ogni ora si
	 * fa la media delle misure di ciascun dispositivo e poi la somma tra i dispositivi, come per
	 * l'indicatore "Potenza attuale", così i due valori sono confrontabili. Lo storico è
	 * letto un'ora alla volta, così il limite massimo di misure per lettura vale per singola ora
	 * e non tronca le ore più vecchie quando i dispositivi inviano spesso. Europe/Rome ha uno
	 * scostamento di ore intere da UTC: troncare l'istante all'ora coincide con l'ora locale.
	 */
	private List<DashboardTrendPoint> trend(Scope scope, Instant now) {
		Instant currentHour = now.truncatedTo(ChronoUnit.HOURS);
		List<DashboardTrendPoint> points = new ArrayList<>();
		for (int hoursAgo = TREND_HOURS - 1; hoursAgo >= 0; hoursAgo--) {
			Instant hourStart = currentHour.minus(Duration.ofHours(hoursAgo));
			Instant hourEnd = hoursAgo == 0 ? now : hourStart.plus(ONE_HOUR).minus(1, ChronoUnit.MICROS);
			List<Measurement> power = measurementQueryService.getHistory(new HistoryFilter(
					null, scope.buildingId(), scope.groupId(), POWER, hourStart, hourEnd,
					MeasurementQueryService.MAX_LIMIT));
			if (!power.isEmpty()) {
				points.add(new DashboardTrendPoint(HOUR_LABEL.format(hourStart.atZone(DASHBOARD_ZONE)),
						round(totalOfDeviceAverages(power), POWER_DECIMALS), POWER_UNIT));
			}
		}
		return points;
	}

	private static double totalOfDeviceAverages(List<Measurement> measurements) {
		return measurements.stream()
				.collect(Collectors.groupingBy(Measurement::simulatorId,
						Collectors.averagingDouble(Measurement::value)))
				.values().stream()
				.mapToDouble(Double::doubleValue)
				.sum();
	}

	private List<DashboardAnomaly> recentAnomalies(Scope scope) {
		Sort newestFirst = Sort.by(Sort.Order.desc(OCCURRED_AT), Sort.Order.desc(ID));
		return anomalyRepository
				.findAll(anomaliesOf(scope), PageRequest.of(0, RECENT_ANOMALIES, newestFirst))
				.stream()
				.map(DashboardService::toDashboardAnomaly)
				.toList();
	}

	private static DashboardAnomaly toDashboardAnomaly(AnomalyEntity anomaly) {
		boolean above = anomaly.getType() == AnomalyType.ABOVE_MAX;
		String title = anomaly.getQuantity() + (above ? " sopra il massimo" : " sotto il minimo");
		String description = "Valore " + anomaly.getMeasuredValue() + " " + anomaly.getUnit()
				+ ", limite " + anomaly.getLimitValue() + " " + anomaly.getUnit()
				+ " (dispositivo " + anomaly.getMeasurement().getSimulator().getId() + ")";
		return new DashboardAnomaly(
				anomaly.getId(),
				title,
				description,
				severityOf(anomaly.getMeasuredValue(), anomaly.getLimitValue()),
				anomaly.getOccurredAt(),
				anomaly.isAcknowledged());
	}

	/**
	 * Gravità in base allo scostamento relativo dal limite: oltre il 50% critical, oltre il 20%
	 * high, oltre il 5% medium, altrimenti low. Con limite 0 lo scostamento relativo non è definito:
	 * si confronta lo scostamento assoluto (nell'unità della grandezza) con le stesse soglie.
	 */
	static DashboardAnomalySeverity severityOf(double measuredValue, double limitValue) {
		double deviation = Math.abs(measuredValue - limitValue);
		double relative = limitValue == 0 ? deviation : deviation / Math.abs(limitValue);
		if (relative > CRITICAL_DEVIATION) {
			return DashboardAnomalySeverity.CRITICAL;
		}
		if (relative > HIGH_DEVIATION) {
			return DashboardAnomalySeverity.HIGH;
		}
		if (relative > MEDIUM_DEVIATION) {
			return DashboardAnomalySeverity.MEDIUM;
		}
		return DashboardAnomalySeverity.LOW;
	}

	private static Specification<AnomalyEntity> anomaliesOf(Scope scope) {
		if (scope.buildingId() != null) {
			return (root, query, cb) -> cb.equal(
					root.get(MEASUREMENT).get(SIMULATOR).get(BUILDING).get(ID), scope.buildingId());
		}
		return (root, query, cb) -> cb.equal(
				root.get(MEASUREMENT).get(SIMULATOR).get(GROUP).get(ID), scope.groupId());
	}

	private static Specification<AnomalyEntity> notAcknowledged() {
		return (root, query, cb) -> cb.isNull(root.get(ACKNOWLEDGED_AT));
	}

	private static List<Double> valuesOf(List<Measurement> measurements, String quantity) {
		return measurements.stream()
				.filter(measurement -> quantity.equalsIgnoreCase(measurement.quantity()))
				.map(Measurement::value)
				.toList();
	}

	private static Double sum(List<Measurement> measurements, String quantity) {
		List<Double> values = valuesOf(measurements, quantity);
		return values.isEmpty() ? null : values.stream().mapToDouble(Double::doubleValue).sum();
	}

	private static Double average(List<Measurement> measurements, String quantity) {
		List<Double> values = valuesOf(measurements, quantity);
		return values.isEmpty()
				? null
				: values.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
	}

	private static Double round(Double value, int decimals) {
		if (value == null) {
			return null;
		}
		return BigDecimal.valueOf(value).setScale(decimals, RoundingMode.HALF_UP).doubleValue();
	}
}
