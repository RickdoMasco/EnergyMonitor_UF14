package it.energymonitor.backend.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import it.energymonitor.backend.persistence.entity.AuditLogEntity;
import it.energymonitor.backend.persistence.repository.AuditLogRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AuditServiceTests {

	@Mock
	private AuditLogRepository repository;

	@InjectMocks
	private AuditService auditService;

	@Test
	void changedValueIsRecorded() {
		auditService.record("mario.rossi", "modifica", "edificio", 1L, "attivo", "disattivo");

		verify(repository).save(any(AuditLogEntity.class));
	}

	@Test
	void unchangedValueIsNotRecorded() {
		auditService.record("mario.rossi", "modifica", "edificio", 1L, "attivo", "attivo");

		verify(repository, never()).save(any(AuditLogEntity.class));
	}

	@Test
	void missingOrBlankAuthorBecomesAnonymous() {
		assertEquals(AuditService.UNKNOWN_AUTHOR, AuditService.normalizeAuthor(null));
		assertEquals(AuditService.UNKNOWN_AUTHOR, AuditService.normalizeAuthor("   "));
	}

	@Test
	void authorIsTrimmedAndTruncated() {
		assertEquals("mario.rossi", AuditService.normalizeAuthor("  mario.rossi "));
		assertEquals(100, AuditService.normalizeAuthor("a".repeat(150)).length());
	}
}
