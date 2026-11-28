package com.fintech.payment.b.domain.port.out;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.fintech.payment.b.domain.model.LedgerEntry;
import com.fintech.payment.b.domain.model.LedgerEntryPage;
import com.fintech.payment.b.domain.model.LedgerEntryType;

public interface LedgerEntryRepository {

    void save(LedgerEntry entry);

    List<LedgerEntry> findByCreatedAtRange(
            Instant fromInclusive,
            Instant toExclusive,
            int page,
            int size);

    LedgerEntryPage findPageByAccountId(
            UUID accountId,
            int page,
            int size);

    Optional<LedgerEntry> findByCorrelationIdAndEntryType(
            UUID correlationId,
            LedgerEntryType entryType);
}