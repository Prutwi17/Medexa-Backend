package com.medexa.medicine;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MedicineRepository extends JpaRepository<Medicine, Long> {

    boolean existsBySlug(String slug);

    Optional<Medicine> findBySlug(String slug);

    boolean existsByNameIgnoreCaseAndBrandIgnoreCaseAndPackSizeIgnoreCase(
            String name, String brand, String packSize);

    Optional<Medicine> findByIdAndPharmacyId(Long id, Long pharmacyId);

    long countByApprovalStatus(MedicineApprovalStatus approvalStatus);

    long countByActiveTrueAndTotalAvailableQuantityLessThanEqual(Integer threshold);

    @Query("""
            SELECT m FROM Medicine m
            LEFT JOIN FETCH m.pharmacy p
            JOIN FETCH m.category c
            ORDER BY m.name ASC
            """)
    List<Medicine> findAllWithRefsForReport();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT m FROM Medicine m WHERE m.id = :id")
    Optional<Medicine> findByIdForUpdate(@Param("id") Long id);

    @Query(value = """
            SELECT m FROM Medicine m
            JOIN FETCH m.category c
            LEFT JOIN FETCH m.pharmacy p
            WHERE m.pharmacy.id = :pharmacyId
              AND (:status IS NULL OR m.approvalStatus = :status)
              AND (:q IS NULL OR :q = ''
                   OR LOWER(m.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.brand) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.composition) LIKE LOWER(CONCAT('%', :q, '%')))
            """,
            countQuery = """
            SELECT COUNT(m) FROM Medicine m
            WHERE m.pharmacy.id = :pharmacyId
              AND (:status IS NULL OR m.approvalStatus = :status)
              AND (:q IS NULL OR :q = ''
                   OR LOWER(m.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.brand) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.composition) LIKE LOWER(CONCAT('%', :q, '%')))
            """)
    Page<Medicine> findByPharmacy(
            @Param("pharmacyId") Long pharmacyId,
            @Param("status") MedicineApprovalStatus status,
            @Param("q") String q,
            Pageable pageable);

    @Query(value = """
            SELECT m FROM Medicine m
            JOIN FETCH m.category c
            LEFT JOIN FETCH m.pharmacy p
            WHERE (:status IS NULL OR m.approvalStatus = :status)
              AND (:q IS NULL OR :q = ''
                   OR LOWER(m.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.brand) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.composition) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR (p IS NOT NULL AND LOWER(p.pharmacyName) LIKE LOWER(CONCAT('%', :q, '%'))))
            """,
            countQuery = """
            SELECT COUNT(m) FROM Medicine m
            LEFT JOIN m.pharmacy p
            WHERE (:status IS NULL OR m.approvalStatus = :status)
              AND (:q IS NULL OR :q = ''
                   OR LOWER(m.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.brand) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.composition) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR (p IS NOT NULL AND LOWER(p.pharmacyName) LIKE LOWER(CONCAT('%', :q, '%'))))
            """)
    Page<Medicine> findForAdminQueue(
            @Param("status") MedicineApprovalStatus status,
            @Param("q") String q,
            Pageable pageable);

    @Query(value = """
            SELECT m FROM Medicine m
            JOIN FETCH m.category c
            WHERE m.approvalStatus = 'APPROVED'
              AND m.active = TRUE
              AND c.active = TRUE
              AND (:categoryId IS NULL OR c.id = :categoryId)
              AND (:q IS NULL OR :q = ''
                   OR LOWER(m.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(m.genericName, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.brand) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.composition) LIKE LOWER(CONCAT('%', :q, '%')))
            """,
            countQuery = """
            SELECT COUNT(m) FROM Medicine m
            JOIN m.category c
            WHERE m.approvalStatus = 'APPROVED'
              AND m.active = TRUE
              AND c.active = TRUE
              AND (:categoryId IS NULL OR c.id = :categoryId)
              AND (:q IS NULL OR :q = ''
                   OR LOWER(m.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(m.genericName, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.brand) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.composition) LIKE LOWER(CONCAT('%', :q, '%')))
            """)
    Page<Medicine> searchCentralCatalogForPharmacy(
            @Param("q") String q,
            @Param("categoryId") Long categoryId,
            Pageable pageable);

    @Query("""
            SELECT DISTINCT m.brand FROM Medicine m
            JOIN m.category c
            LEFT JOIN m.pharmacy p
            LEFT JOIN p.user u
            WHERE m.approvalStatus = 'APPROVED'
              AND m.active = TRUE
              AND c.active = TRUE
              AND (
                (p IS NOT NULL AND p.verificationStatus = 'APPROVED' AND u.accountStatus = 'ACTIVE')
                OR EXISTS (
                    SELECT 1 FROM PharmacyInventory pi
                    JOIN pi.pharmacy pip
                    JOIN pip.user piu
                    WHERE pi.medicine = m AND pi.active = TRUE
                      AND pip.verificationStatus = 'APPROVED' AND piu.accountStatus = 'ACTIVE'
                )
              )
            ORDER BY m.brand ASC
            """)
    List<String> findDistinctApprovedBrands();

    @Query("""
            SELECT m FROM Medicine m
            JOIN m.category c
            LEFT JOIN m.pharmacy p
            LEFT JOIN p.user u
            WHERE m.approvalStatus = 'APPROVED'
              AND m.active = TRUE
              AND c.active = TRUE
              AND (
                (p IS NOT NULL AND p.verificationStatus = 'APPROVED' AND u.accountStatus = 'ACTIVE')
                OR EXISTS (
                    SELECT 1 FROM PharmacyInventory pi
                    JOIN pi.pharmacy pip
                    JOIN pip.user piu
                    WHERE pi.medicine = m AND pi.active = TRUE
                      AND pip.verificationStatus = 'APPROVED' AND piu.accountStatus = 'ACTIVE'
                )
              )
              AND (:q IS NULL OR :q = ''
                   OR LOWER(m.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(m.genericName, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.brand) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.composition) LIKE LOWER(CONCAT('%', :q, '%')))
              AND (:categoryId IS NULL OR c.id = :categoryId)
              AND (:brand IS NULL OR :brand = '' OR LOWER(m.brand) = LOWER(:brand))
              AND (:pharmacyId IS NULL
                   OR (p IS NOT NULL AND p.id = :pharmacyId)
                   OR EXISTS (SELECT 1 FROM PharmacyInventory pi2 WHERE pi2.medicine = m AND pi2.pharmacy.id = :pharmacyId AND pi2.active = TRUE))
              AND (:minPrice IS NULL OR m.sellingPrice >= :minPrice)
              AND (:maxPrice IS NULL OR m.sellingPrice <= :maxPrice)
              AND (:inStockOnly = FALSE OR m.totalAvailableQuantity > 0)
              AND (:prescriptionRequired IS NULL OR m.prescriptionRequired = :prescriptionRequired)
            """)
    Page<Medicine> searchPublicCatalog(
            @Param("q") String q,
            @Param("categoryId") Long categoryId,
            @Param("brand") String brand,
            @Param("pharmacyId") Long pharmacyId,
            @Param("minPrice") BigDecimal minPrice,
            @Param("maxPrice") BigDecimal maxPrice,
            @Param("inStockOnly") boolean inStockOnly,
            @Param("prescriptionRequired") Boolean prescriptionRequired,
            Pageable pageable);

    @Query("""
            SELECT m FROM Medicine m
            JOIN FETCH m.category c
            LEFT JOIN FETCH m.pharmacy p
            LEFT JOIN p.user u
            WHERE m.slug = :slug
              AND m.approvalStatus = 'APPROVED'
              AND m.active = TRUE
              AND c.active = TRUE
              AND (
                (p IS NOT NULL AND p.verificationStatus = 'APPROVED' AND u.accountStatus = 'ACTIVE')
                OR EXISTS (
                    SELECT 1 FROM PharmacyInventory pi
                    JOIN pi.pharmacy pip
                    JOIN pip.user piu
                    WHERE pi.medicine = m AND pi.active = TRUE
                      AND pip.verificationStatus = 'APPROVED' AND piu.accountStatus = 'ACTIVE'
                )
              )
            """)
    Optional<Medicine> findPublicDetailBySlug(@Param("slug") String slug);
}
