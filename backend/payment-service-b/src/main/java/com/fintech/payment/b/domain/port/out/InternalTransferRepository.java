package com.fintech.payment.b.domain.port.out;

import com.fintech.payment.b.domain.model.InternalTransfer;

import java.util.Optional;

public interface InternalTransferRepository {

    InternalTransfer save(InternalTransfer transfer);

    Optional<InternalTransfer> findByOwnerSubjectAndIdempotencyKey(
            String ownerSubject,
            String idempotencyKey
    );
}
