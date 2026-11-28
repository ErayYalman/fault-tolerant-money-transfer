package com.fintech.payment.b.infrastructure.persistence.repository;

import java.util.List;
import java.util.UUID;

import com.fintech.payment.b.infrastructure.persistence.entity.AccountJpaEntity;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import io.quarkus.panache.common.Page;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class AccountPanacheRepository
        implements PanacheRepositoryBase<AccountJpaEntity, UUID> {

    public List<AccountJpaEntity> findByOwnerSubject(
            String ownerSubject,
            int page,
            int size
    ) {
        return find(
                "ownerSubject = ?1 order by accountNumber asc, id asc",
                ownerSubject
        )
                .page(Page.of(page, size))
                .list();
    }

    public long countByOwnerSubject(String ownerSubject) {
        return count("ownerSubject = ?1", ownerSubject);
    }
}
