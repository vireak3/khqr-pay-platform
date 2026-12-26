package com.khqrpay.settlement.statement;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface StatementRepository extends JpaRepository<StatementLine, Long> {

    List<StatementLine> findByBusinessDateOrderById(LocalDate businessDate);

    long countByBusinessDate(LocalDate businessDate);

    @Modifying
    @Query("delete from StatementLine s where s.businessDate = :date")
    int deleteByBusinessDate(LocalDate date);
}
