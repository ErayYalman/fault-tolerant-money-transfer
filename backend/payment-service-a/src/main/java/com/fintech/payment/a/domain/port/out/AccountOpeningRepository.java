package com.fintech.payment.a.domain.port.out;

import java.util.Optional;

import com.fintech.payment.a.domain.model.AccountOpening;

public interface AccountOpeningRepository {

    Optional<AccountOpening> findByOwnerSubjectAndIdempotencyKey(
            String ownerSubject,
            String idempotencyKey);

    AccountOpening save(AccountOpening accountOpening);
}
