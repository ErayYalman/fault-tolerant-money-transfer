package com.fintech.payment.b.domain.port.out;

import com.fintech.payment.b.domain.model.Account;
import com.fintech.payment.b.domain.model.AccountPage;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository {

    Optional<Account> findById(UUID accountId);

    Optional<Account> findByAccountNumber(String accountNumber);

    List<Account> findAllByIdsForUpdate(List<UUID> accountIds);

    AccountPage findAllByOwnerSubject(
            String ownerSubject,
            int page,
            int size
    );

    void update(Account account);

    Account save(Account account);
}