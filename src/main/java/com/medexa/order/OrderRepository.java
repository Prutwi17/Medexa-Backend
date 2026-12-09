package com.medexa.order;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<Order, Long> {

    List<Order> findByCheckoutSessionIdOrderByIdAsc(Long checkoutSessionId);

    Optional<Order> findByIdAndCustomerId(Long id, Long customerId);

    Optional<Order> findByIdAndPharmacyId(Long id, Long pharmacyId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id AND o.customer.id = :customerId")
    Optional<Order> findByIdAndCustomerIdForUpdate(@Param("id") Long id, @Param("customerId") Long customerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT o FROM Order o WHERE o.id = :id AND o.pharmacy.id = :pharmacyId")
    Optional<Order> findByIdAndPharmacyIdForUpdate(@Param("id") Long id, @Param("pharmacyId") Long pharmacyId);

    long countByStatus(OrderStatus status);

    long countByStatusIn(Collection<OrderStatus> statuses);

    long countByPaymentStatus(OrderPaymentStatus paymentStatus);

    @Query("SELECT COALESCE(SUM(o.grandTotal), 0) FROM Order o WHERE o.paymentStatus = 'PAID'")
    BigDecimal sumPaidGrandTotal();

    @Query("SELECT COALESCE(SUM(o.platformCommissionAmount), 0) FROM Order o WHERE o.paymentStatus = 'PAID' AND o.status = 'DELIVERED'")
    BigDecimal sumDeliveredPlatformCommission();

    @Query("""
            SELECT o FROM Order o
            WHERE o.pharmacy.id = :pharmacyId
              AND o.status = :status
              AND o.paymentStatus = :paymentStatus
              AND COALESCE(o.placedAt, o.createdAt) >= :start
              AND COALESCE(o.placedAt, o.createdAt) < :end
            ORDER BY o.createdAt ASC
            """)
    List<Order> findForPayoutCalculation(
            @Param("pharmacyId") Long pharmacyId,
            @Param("status") OrderStatus status,
            @Param("paymentStatus") OrderPaymentStatus paymentStatus,
            @Param("start") Instant start,
            @Param("end") Instant end);

    @Query("""
            SELECT o FROM Order o
            JOIN FETCH o.pharmacy p
            JOIN FETCH o.customer c
            WHERE (:from IS NULL OR o.createdAt >= :from)
              AND (:to IS NULL OR o.createdAt < :to)
              AND (:status IS NULL OR o.status = :status)
              AND (:pharmacyId IS NULL OR p.id = :pharmacyId)
            ORDER BY o.createdAt DESC, o.id DESC
            """)
    List<Order> findOrdersForReport(
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("status") OrderStatus status,
            @Param("pharmacyId") Long pharmacyId);

    @Query("""
            SELECT o FROM Order o
            JOIN FETCH o.pharmacy p
            WHERE o.status = 'DELIVERED'
              AND o.paymentStatus = 'PAID'
              AND (:from IS NULL OR COALESCE(o.placedAt, o.createdAt) >= :from)
              AND (:to IS NULL OR COALESCE(o.placedAt, o.createdAt) < :to)
            ORDER BY p.id ASC, o.createdAt DESC
            """)
    List<Order> findDeliveredPaidForSalesReport(
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query(
            value = """
                    SELECT o FROM Order o
                    JOIN FETCH o.pharmacy p
                    JOIN FETCH o.checkoutSession cs
                    WHERE o.customer.id = :customerId
                      AND (:status IS NULL OR o.status = :status)
                      AND (:q IS NULL OR :q = ''
                           OR LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                           OR LOWER(p.pharmacyName) LIKE LOWER(CONCAT('%', :q, '%')))
                    """,
            countQuery = """
                    SELECT COUNT(o) FROM Order o
                    JOIN o.pharmacy p
                    WHERE o.customer.id = :customerId
                      AND (:status IS NULL OR o.status = :status)
                      AND (:q IS NULL OR :q = ''
                           OR LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                           OR LOWER(p.pharmacyName) LIKE LOWER(CONCAT('%', :q, '%')))
                    """
    )
    Page<Order> findForCustomer(
            @Param("customerId") Long customerId,
            @Param("status") OrderStatus status,
            @Param("q") String q,
            Pageable pageable);

    @Query(
            value = """
                    SELECT o FROM Order o
                    JOIN FETCH o.customer c
                    JOIN FETCH o.pharmacy p
                    JOIN FETCH o.checkoutSession cs
                    WHERE o.pharmacy.id = :pharmacyId
                      AND (:status IS NULL OR o.status = :status)
                      AND (:q IS NULL OR :q = ''
                           OR LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                           OR LOWER(c.fullName) LIKE LOWER(CONCAT('%', :q, '%')))
                    """,
            countQuery = """
                    SELECT COUNT(o) FROM Order o
                    JOIN o.customer c
                    WHERE o.pharmacy.id = :pharmacyId
                      AND (:status IS NULL OR o.status = :status)
                      AND (:q IS NULL OR :q = ''
                           OR LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                           OR LOWER(c.fullName) LIKE LOWER(CONCAT('%', :q, '%')))
                    """
    )
    Page<Order> findForPharmacy(
            @Param("pharmacyId") Long pharmacyId,
            @Param("status") OrderStatus status,
            @Param("q") String q,
            Pageable pageable);

    @Query(
            value = """
                    SELECT o FROM Order o
                    JOIN FETCH o.customer c
                    JOIN FETCH o.pharmacy p
                    JOIN FETCH o.checkoutSession cs
                    WHERE (:status IS NULL OR o.status = :status)
                      AND (:paymentStatus IS NULL OR o.paymentStatus = :paymentStatus)
                      AND (:pharmacyId IS NULL OR o.pharmacy.id = :pharmacyId)
                      AND (:q IS NULL OR :q = ''
                           OR LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                           OR LOWER(c.fullName) LIKE LOWER(CONCAT('%', :q, '%'))
                           OR LOWER(p.pharmacyName) LIKE LOWER(CONCAT('%', :q, '%')))
                    """,
            countQuery = """
                    SELECT COUNT(o) FROM Order o
                    JOIN o.customer c
                    JOIN o.pharmacy p
                    WHERE (:status IS NULL OR o.status = :status)
                      AND (:paymentStatus IS NULL OR o.paymentStatus = :paymentStatus)
                      AND (:pharmacyId IS NULL OR o.pharmacy.id = :pharmacyId)
                      AND (:q IS NULL OR :q = ''
                           OR LOWER(o.orderNumber) LIKE LOWER(CONCAT('%', :q, '%'))
                           OR LOWER(c.fullName) LIKE LOWER(CONCAT('%', :q, '%'))
                           OR LOWER(p.pharmacyName) LIKE LOWER(CONCAT('%', :q, '%')))
                    """
    )
    Page<Order> findForAdmin(
            @Param("status") OrderStatus status,
            @Param("paymentStatus") OrderPaymentStatus paymentStatus,
            @Param("pharmacyId") Long pharmacyId,
            @Param("q") String q,
            Pageable pageable);
}
