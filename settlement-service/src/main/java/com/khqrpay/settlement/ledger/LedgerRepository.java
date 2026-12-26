package com.khqrpay.settlement.ledger;

import java.time.LocalDate;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LedgerRepository extends JpaRepository<LedgerEntry, Long> {

    boolean existsByTransactionRef(String transactionRef);

    Slice<LedgerEntry> findByBusinessDate(LocalDate businessDate, Pageable pageable);

    long countByBusinessDate(LocalDate businessDate);
}
