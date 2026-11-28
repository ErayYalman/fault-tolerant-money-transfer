package com.fintech.payment.b.domain.port.out;

import java.util.Optional;

import com.fintech.payment.b.domain.model.AccountOpening;

public interface AccountOpeningRepository {

    Optional<AccountOpening> findByOwnerSubjectAndIdempotencyKey(
            String ownerSubject,
            String idempotencyKey
    );

    AccountOpening save(AccountOpening accountOpening);
}
