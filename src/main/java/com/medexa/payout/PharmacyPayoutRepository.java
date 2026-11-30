package com.medexa.payout;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PharmacyPayoutRepository extends JpaRepository<PharmacyPayout, Long> {

    Optional<PharmacyPayout> findByIdAndPharmacyId(Long id, Long pharmacyId);

    Page<PharmacyPayout> findByPharmacyIdOrderByCreatedAtDesc(Long pharmacyId, Pageable pageable);

    Page<PharmacyPayout> findByPharmacyIdAndStatusOrderByCreatedAtDesc(
            Long pharmacyId,
            PayoutStatus status,
            Pageable pageable);

    long countByStatus(PayoutStatus status);

    @Query("SELECT COALESCE(SUM(p.netPayable), 0) FROM PharmacyPayout p WHERE p.status = :status")
    BigDecimal sumNetPayableByStatus(@Param("status") PayoutStatus status);

    @Query("""
            SELECT COUNT(p) > 0 FROM PharmacyPayout p
            WHERE p.pharmacy.id = :pharmacyId
              AND p.status <> 'REJECTED'
              AND p.periodStart <= :periodEnd
              AND p.periodEnd >= :periodStart
            """)
    boolean existsOverlappingActivePayout(
            @Param("pharmacyId") Long pharmacyId,
            @Param("periodStart") LocalDate periodStart,
            @Param("periodEnd") LocalDate periodEnd);

    @Query(
            value = """
                    SELECT p FROM PharmacyPayout p
                    JOIN FETCH p.pharmacy ph
                    WHERE (:pharmacyId IS NULL OR ph.id = :pharmacyId)
                      AND (:status IS NULL OR p.status = :status)
                    ORDER BY p.createdAt DESC, p.id DESC
                    """,
            countQuery = """
                    SELECT COUNT(p) FROM PharmacyPayout p
                    WHERE (:pharmacyId IS NULL OR p.pharmacy.id = :pharmacyId)
                      AND (:status IS NULL OR p.status = :status)
                    """
    )
    Page<PharmacyPayout> findForAdmin(
            @Param("pharmacyId") Long pharmacyId,
            @Param("status") PayoutStatus status,
            Pageable pageable);

    @Query("""
            SELECT p FROM PharmacyPayout p
            JOIN FETCH p.pharmacy ph
            WHERE (:from IS NULL OR p.createdAt >= :from)
              AND (:to IS NULL OR p.createdAt < :to)
              AND (:status IS NULL OR p.status = :status)
            ORDER BY p.createdAt DESC, p.id DESC
            """)
    List<PharmacyPayout> findAllForReport(
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("status") PayoutStatus status);
}
