package com.medexa.rider;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RiderMonthlyStatementRepository extends JpaRepository<RiderMonthlyStatement, Long> {

    boolean existsByRiderIdAndStatementYearAndStatementMonth(
            Long riderId,
            Integer statementYear,
            Integer statementMonth);

    Optional<RiderMonthlyStatement> findByIdAndRiderId(Long id, Long riderId);

    Page<RiderMonthlyStatement> findByRiderIdOrderByStatementYearDescStatementMonthDesc(
            Long riderId,
            Pageable pageable);

    long countByStatus(RiderStatementStatus status);

    @Query(
            value = """
                    SELECT s FROM RiderMonthlyStatement s
                    JOIN FETCH s.rider r
                    JOIN FETCH r.user u
                    WHERE (:riderId IS NULL OR r.id = :riderId)
                      AND (:year IS NULL OR s.statementYear = :year)
                      AND (:month IS NULL OR s.statementMonth = :month)
                      AND (:status IS NULL OR s.status = :status)
                    ORDER BY s.statementYear DESC, s.statementMonth DESC, s.id DESC
                    """,
            countQuery = """
                    SELECT COUNT(s) FROM RiderMonthlyStatement s
                    WHERE (:riderId IS NULL OR s.rider.id = :riderId)
                      AND (:year IS NULL OR s.statementYear = :year)
                      AND (:month IS NULL OR s.statementMonth = :month)
                      AND (:status IS NULL OR s.status = :status)
                    """
    )
    Page<RiderMonthlyStatement> findForAdmin(
            @Param("riderId") Long riderId,
            @Param("year") Integer year,
            @Param("month") Integer month,
            @Param("status") RiderStatementStatus status,
            Pageable pageable);
}
