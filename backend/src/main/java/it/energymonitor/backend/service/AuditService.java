package it.energymonitor.backend.service;

import it.energymonitor.backend.domain.AuditEntry;
import it.energymonitor.backend.domain.ValidationLimits;
import it.energymonitor.backend.persistence.entity.AuditLogEntity;
import it.energymonitor.backend.persistence.repository.AuditLogRepository;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Traccia le modifiche alle configurazioni principali (edifici, gruppi, dispositivi, soglie).
 * Finché l'RBAC non è attivo l'autore arriva dall'header {@link #AUTHOR_HEADER}; dopo l'RBAC
 * andrà preso dal token dell'utente autenticato.
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class AuditService {

	public static final String AUTHOR_HEADER = "X-Autore";
	public static final String UNKNOWN_AUTHOR = "anonimo";

	private final AuditLogRepository repository;

	/**
	 * Registra una modifica. Se il valore prima e dopo è uguale non è cambiato nulla e non
	 * scrive nessuna riga (per esempio "Salva" premuto senza modifiche).
	 */
	public void record(String author, String action, String entityType, Long entityId,
			String previousValue, String newValue) {
		if (Objects.equals(previousValue, newValue)) {
			return;
		}
		String normalizedAuthor = normalizeAuthor(author);
		String previous = truncate(previousValue);
		String next = truncate(newValue);
		repository.save(new AuditLogEntity(Instant.now(), normalizedAuthor, action, entityType,
				entityId, previous, next));
		log.info("audit autore={} azione={} entita={} id={} prima={} dopo={}",
				normalizedAuthor, action, entityType, entityId, previous, next);
	}

	@Transactional(readOnly = true)
	public List<AuditEntry> getEntries(String entityType) {
		List<AuditLogEntity> entries = entityType == null || entityType.isBlank()
				? repository.findAllByOrderByOccurredAtDescIdDesc()
				: repository.findByEntityTypeOrderByOccurredAtDescIdDesc(entityType.trim());
		return entries.stream()
				.map(entry -> new AuditEntry(entry.getId(), entry.getOccurredAt(), entry.getAuthor(),
						entry.getAction(), entry.getEntityType(), entry.getEntityId(),
						entry.getPreviousValue(), entry.getNewValue()))
				.toList();
	}

	static String normalizeAuthor(String author) {
		if (author == null || author.isBlank()) {
			return UNKNOWN_AUTHOR;
		}
		String trimmed = author.trim();
		return trimmed.length() <= ValidationLimits.NAME_MAX_LENGTH
				? trimmed
				: trimmed.substring(0, ValidationLimits.NAME_MAX_LENGTH);
	}

	private static String truncate(String value) {
		if (value == null || value.length() <= ValidationLimits.AUDIT_VALUE_MAX_LENGTH) {
			return value;
		}
		return value.substring(0, ValidationLimits.AUDIT_VALUE_MAX_LENGTH);
	}
}
