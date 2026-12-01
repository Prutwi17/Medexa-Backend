package com.medexa.inventory;

import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PharmacyInventoryRepository extends JpaRepository<PharmacyInventory, Long> {

    Optional<PharmacyInventory> findByPharmacyIdAndMedicineId(Long pharmacyId, Long medicineId);

    Optional<PharmacyInventory> findByIdAndPharmacyId(Long id, Long pharmacyId);

    List<PharmacyInventory> findByMedicineId(Long medicineId);

    @Query(value = """
            SELECT pi FROM PharmacyInventory pi
            JOIN FETCH pi.medicine m
            JOIN FETCH m.category c
            JOIN FETCH pi.pharmacy p
            WHERE pi.pharmacy.id = :pharmacyId
              AND (:q IS NULL OR :q = ''
                   OR LOWER(m.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.brand) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.composition) LIKE LOWER(CONCAT('%', :q, '%')))
            """,
            countQuery = """
            SELECT COUNT(pi) FROM PharmacyInventory pi
            JOIN pi.medicine m
            WHERE pi.pharmacy.id = :pharmacyId
              AND (:q IS NULL OR :q = ''
                   OR LOWER(m.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.brand) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.composition) LIKE LOWER(CONCAT('%', :q, '%')))
            """)
    Page<PharmacyInventory> findForPharmacy(@Param("pharmacyId") Long pharmacyId, @Param("q") String q, Pageable pageable);

    @Query(value = """
            SELECT pi FROM PharmacyInventory pi
            JOIN FETCH pi.medicine m
            JOIN FETCH m.category c
            JOIN FETCH pi.pharmacy p
            WHERE (:pharmacyId IS NULL OR p.id = :pharmacyId)
              AND (:q IS NULL OR :q = ''
                   OR LOWER(m.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.brand) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(p.pharmacyName) LIKE LOWER(CONCAT('%', :q, '%')))
            """,
            countQuery = """
            SELECT COUNT(pi) FROM PharmacyInventory pi
            JOIN pi.medicine m
            JOIN pi.pharmacy p
            WHERE (:pharmacyId IS NULL OR p.id = :pharmacyId)
              AND (:q IS NULL OR :q = ''
                   OR LOWER(m.name) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(m.brand) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(p.pharmacyName) LIKE LOWER(CONCAT('%', :q, '%')))
            """)
    Page<PharmacyInventory> findForAdmin(@Param("pharmacyId") Long pharmacyId, @Param("q") String q, Pageable pageable);

    @Query("""
            SELECT pi FROM PharmacyInventory pi
            JOIN FETCH pi.pharmacy p
            JOIN p.user u
            WHERE pi.medicine.id = :medicineId
              AND pi.active = TRUE
              AND p.verificationStatus = 'APPROVED'
              AND u.accountStatus = 'ACTIVE'
            ORDER BY pi.sellingPrice ASC, pi.availableQuantity DESC
            """)
    List<PharmacyInventory> findActiveOffersForMedicine(@Param("medicineId") Long medicineId);

    @Query("SELECT COALESCE(SUM(pi.availableQuantity), 0) FROM PharmacyInventory pi WHERE pi.medicine.id = :medicineId AND pi.active = TRUE")
    Integer sumActiveQuantityForMedicine(@Param("medicineId") Long medicineId);
}
