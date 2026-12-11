package com.payflow.accounts.repository;

import com.payflow.accounts.domain.FundsHold;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FundsHoldRepository extends JpaRepository<FundsHold, UUID> {

    Optional<FundsHold> findByReference(String reference);

    /** Locks the hold row so a capture and a release of the same hold cannot run at the same time. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from FundsHold h where h.id = :id")
    Optional<FundsHold> findByIdForUpdate(@Param("id") UUID id);
}
