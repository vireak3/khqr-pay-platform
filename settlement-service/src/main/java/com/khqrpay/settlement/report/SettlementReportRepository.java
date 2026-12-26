package com.khqrpay.settlement.report;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SettlementReportRepository extends JpaRepository<SettlementReport, Long> {

    Optional<SettlementReport> findByBusinessDate(LocalDate businessDate);

    List<SettlementReport> findTop30ByOrderByBusinessDateDesc();
}
