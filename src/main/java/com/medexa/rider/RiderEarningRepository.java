package com.medexa.rider;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RiderEarningRepository extends JpaRepository<RiderEarning, Long> {

    Optional<RiderEarning> findByDeliveryId(Long deliveryId);

    Page<RiderEarning> findByRiderIdOrderByEarnedAtDesc(Long riderId, Pageable pageable);

    List<RiderEarning> findByRiderIdAndEarnedAtGreaterThanEqualAndEarnedAtLessThanOrderByEarnedAtDesc(
            Long riderId,
            Instant start,
            Instant end);

    @Query("""
            SELECT e FROM RiderEarning e
            JOIN FETCH e.rider r
            JOIN FETCH r.user u
            JOIN FETCH e.order o
            JOIN FETCH e.delivery d
            WHERE (:from IS NULL OR e.earnedAt >= :from)
              AND (:to IS NULL OR e.earnedAt < :to)
            ORDER BY e.earnedAt DESC, e.id DESC
            """)
    List<RiderEarning> findAllForReport(
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query("""
            SELECT COALESCE(SUM(e.totalEarning), 0)
            FROM RiderEarning e
            WHERE e.rider.id = :riderId
              AND e.earnedAt >= :since
            """)
    BigDecimal sumEarningsSince(@Param("riderId") Long riderId, @Param("since") Instant since);

    @Query("""
            SELECT COALESCE(SUM(e.totalEarning), 0)
            FROM RiderEarning e
            WHERE e.rider.id = :riderId
            """)
    BigDecimal sumTotalEarnings(@Param("riderId") Long riderId);

    long countByRiderIdAndEarnedAtGreaterThanEqual(Long riderId, Instant since);

    long countByRiderId(Long riderId);
}
