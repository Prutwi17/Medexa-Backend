package com.medexa.review;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReviewRepository extends JpaRepository<Review, Long> {

    boolean existsByOrderId(Long orderId);

    long countByPharmacyIdAndApprovedTrue(Long pharmacyId);

    @Query("SELECT COALESCE(AVG(r.rating), 0) FROM Review r WHERE r.pharmacy.id = :pharmacyId AND r.approved = TRUE")
    Double findAverageRatingByPharmacyId(@Param("pharmacyId") Long pharmacyId);

    @Query(
            value = """
                    SELECT r FROM Review r
                    JOIN FETCH r.customer c
                    JOIN FETCH r.pharmacy p
                    JOIN FETCH r.order o
                    WHERE r.pharmacy.id = :pharmacyId
                      AND r.approved = TRUE
                    ORDER BY r.createdAt DESC, r.id DESC
                    """,
            countQuery = """
                    SELECT COUNT(r) FROM Review r
                    WHERE r.pharmacy.id = :pharmacyId
                      AND r.approved = TRUE
                    """
    )
    Page<Review> findByPharmacyIdAndApprovedTrueOrderByCreatedAtDesc(
            @Param("pharmacyId") Long pharmacyId,
            Pageable pageable);

    @Query(
            value = """
                    SELECT r FROM Review r
                    JOIN FETCH r.customer c
                    JOIN FETCH r.pharmacy p
                    JOIN FETCH r.order o
                    WHERE r.customer.id = :customerId
                    ORDER BY r.createdAt DESC, r.id DESC
                    """,
            countQuery = """
                    SELECT COUNT(r) FROM Review r
                    WHERE r.customer.id = :customerId
                    """
    )
    Page<Review> findByCustomerIdOrderByCreatedAtDesc(
            @Param("customerId") Long customerId,
            Pageable pageable);

    @Query(
            value = """
                    SELECT r FROM Review r
                    JOIN FETCH r.customer c
                    JOIN FETCH r.pharmacy p
                    JOIN FETCH r.order o
                    WHERE (:pharmacyId IS NULL OR p.id = :pharmacyId)
                      AND (:approved IS NULL OR r.approved = :approved)
                    ORDER BY r.createdAt DESC, r.id DESC
                    """,
            countQuery = """
                    SELECT COUNT(r) FROM Review r
                    WHERE (:pharmacyId IS NULL OR r.pharmacy.id = :pharmacyId)
                      AND (:approved IS NULL OR r.approved = :approved)
                    """
    )
    Page<Review> findForAdmin(
            @Param("pharmacyId") Long pharmacyId,
            @Param("approved") Boolean approved,
            Pageable pageable);
}
