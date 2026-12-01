package com.medexa.medicine.dto;

import com.medexa.inventory.PharmacyInventory;
import com.medexa.medicine.Medicine;
import com.medexa.medicine.MedicineApprovalStatus;
import com.medexa.medicine.MedicineClassificationRule;
import com.medexa.medicine.MedicineImage;
import com.medexa.pharmacy.Pharmacy;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class MedicineDtos {

    private MedicineDtos() {
    }

    public record MedicineUpsertRequest(
            @NotNull(message = "Category is required.")
            Long categoryId,

            @NotBlank(message = "Medicine name is required.")
            @Size(min = 2, max = 200)
            String name,

            @Size(max = 200)
            String genericName,

            @NotBlank(message = "Brand is required.")
            @Size(min = 1, max = 150)
            String brand,

            @Size(max = 80)
            String strength,

            @NotBlank(message = "Manufacturer is required.")
            @Size(min = 2, max = 180)
            String manufacturer,

            @NotBlank(message = "Composition is required.")
            @Size(min = 2, max = 500)
            String composition,

            @NotBlank(message = "Dosage form is required.")
            @Size(max = 80)
            String dosageForm,

            @NotBlank(message = "Pack size is required.")
            @Size(max = 80)
            String packSize,

            @Size(max = 4000)
            String description,

            @NotNull(message = "MRP price is required.")
            @DecimalMin(value = "0.01", message = "MRP price must be greater than zero.")
            BigDecimal mrpPrice,

            @NotNull(message = "Selling price is required.")
            @DecimalMin(value = "0.01", message = "Selling price must be greater than zero.")
            BigDecimal sellingPrice,

            @NotNull(message = "Prescription requirement flag is required.")
            Boolean prescriptionRequired,

            @Size(max = 40)
            String classificationCode,

            Boolean active
    ) {
    }

    public record ClassificationRuleResponse(
            String classificationCode,
            String displayName,
            boolean prescriptionRequired,
            Integer defaultRxValidityDays,
            Integer maxUnitsPerOrder,
            boolean autoSubstitutionAllowed,
            boolean requiresPharmacistLicenseCheck,
            String warningText,
            boolean active
    ) {
        public static ClassificationRuleResponse from(MedicineClassificationRule rule) {
            return new ClassificationRuleResponse(
                    rule.getClassificationCode(),
                    rule.getDisplayName(),
                    rule.isPrescriptionRequired(),
                    rule.getDefaultRxValidityDays(),
                    rule.getMaxUnitsPerOrder(),
                    rule.isAutoSubstitutionAllowed(),
                    rule.isRequiresPharmacistLicenseCheck(),
                    rule.getWarningText(),
                    rule.isActive()
            );
        }
    }

    public record ClassificationRuleUpdateRequest(
            @NotBlank @Size(max = 120) String displayName,
            @NotNull Boolean prescriptionRequired,
            @NotNull @Min(1) @Max(730) Integer defaultRxValidityDays,
            @NotNull @Min(1) @Max(500) Integer maxUnitsPerOrder,
            Boolean autoSubstitutionAllowed,
            @NotNull Boolean requiresPharmacistLicenseCheck,
            @Size(max = 500) String warningText,
            Boolean active
    ) {
    }

    public record MedicineReviewRequest(
            @NotNull(message = "Approval decision is required.")
            Boolean approved,

            @Size(max = 500)
            String rejectionReason
    ) {
    }

    public record MedicineImageResponse(
            Long id,
            String imageUrl,
            String altText,
            boolean primaryImage,
            Integer displayOrder
    ) {
        public static MedicineImageResponse from(MedicineImage image) {
            return new MedicineImageResponse(
                    image.getId(),
                    image.getImageUrl(),
                    image.getAltText(),
                    image.isPrimaryImage(),
                    image.getDisplayOrder()
            );
        }
    }

    public record PharmacyOfferResponse(
            Long inventoryId,
            Long pharmacyId,
            String pharmacyName,
            String pharmacyCity,
            BigDecimal sellingPrice,
            BigDecimal mrpPrice,
            Integer availableQuantity
    ) {
        public static PharmacyOfferResponse from(PharmacyInventory inv) {
            return new PharmacyOfferResponse(
                    inv.getId(),
                    inv.getPharmacy().getId(),
                    inv.getPharmacy().getPharmacyName(),
                    inv.getPharmacy().getCity(),
                    inv.getSellingPrice(),
                    inv.getMrpPrice(),
                    inv.getAvailableQuantity()
            );
        }
    }

    public record PharmacyMedicineResponse(
            Long id,
            Long categoryId,
            String categoryName,
            Long pharmacyId,
            String pharmacyName,
            String name,
            String genericName,
            String slug,
            String brand,
            String strength,
            String manufacturer,
            String composition,
            String dosageForm,
            String packSize,
            String description,
            BigDecimal mrpPrice,
            BigDecimal sellingPrice,
            boolean prescriptionRequired,
            String classificationCode,
            MedicineApprovalStatus approvalStatus,
            String rejectionReason,
            Instant reviewedAt,
            boolean active,
            Integer totalAvailableQuantity,
            List<MedicineImageResponse> images,
            Instant createdAt,
            Instant updatedAt
    ) {
        public static PharmacyMedicineResponse from(Medicine m, List<MedicineImage> images) {
            Pharmacy ph = m.getPharmacy();
            return new PharmacyMedicineResponse(
                    m.getId(),
                    m.getCategory().getId(),
                    m.getCategory().getName(),
                    ph != null ? ph.getId() : null,
                    ph != null ? ph.getPharmacyName() : "Central Catalog",
                    m.getName(),
                    m.getGenericName(),
                    m.getSlug(),
                    m.getBrand(),
                    m.getStrength(),
                    m.getManufacturer(),
                    m.getComposition(),
                    m.getDosageForm(),
                    m.getPackSize(),
                    m.getDescription(),
                    m.getMrpPrice(),
                    m.getSellingPrice(),
                    m.isPrescriptionRequired(),
                    m.getClassificationCode(),
                    m.getApprovalStatus(),
                    m.getRejectionReason(),
                    m.getReviewedAt(),
                    m.isActive(),
                    m.getTotalAvailableQuantity(),
                    images.stream().map(MedicineImageResponse::from).toList(),
                    m.getCreatedAt(),
                    m.getUpdatedAt()
            );
        }
    }

    public record PublicMedicineResponse(
            Long id,
            String name,
            String genericName,
            String slug,
            String brand,
            String strength,
            String manufacturer,
            String composition,
            String dosageForm,
            String packSize,
            String description,
            BigDecimal mrpPrice,
            BigDecimal sellingPrice,
            boolean prescriptionRequired,
            String classificationCode,
            String classificationDisplayName,
            boolean autoSubstitutionAllowed,
            Integer maxUnitsPerOrder,
            String classificationWarning,
            boolean inStock,
            Integer availableQuantity,
            Long categoryId,
            String categoryName,
            String categorySlug,
            Long pharmacyId,
            String pharmacyName,
            String pharmacySlug,
            String pharmacyCity,
            String primaryImageUrl,
            List<MedicineImageResponse> images,
            List<PharmacyOfferResponse> pharmacyOffers
    ) {
        public static PublicMedicineResponse from(Medicine m, List<MedicineImage> images) {
            return from(m, images, null, List.of());
        }

        public static PublicMedicineResponse from(
                Medicine m,
                List<MedicineImage> images,
                MedicineClassificationRule rule) {
            return from(m, images, rule, List.of());
        }

        public static PublicMedicineResponse from(
                Medicine m,
                List<MedicineImage> images,
                MedicineClassificationRule rule,
                List<PharmacyOfferResponse> offers) {
            List<MedicineImageResponse> imageDtos = images.stream().map(MedicineImageResponse::from).toList();
            String primaryUrl = imageDtos.stream()
                    .filter(MedicineImageResponse::primaryImage)
                    .map(MedicineImageResponse::imageUrl)
                    .findFirst()
                    .orElse(imageDtos.isEmpty() ? null : imageDtos.get(0).imageUrl());

            int available = m.getTotalAvailableQuantity() != null ? m.getTotalAvailableQuantity() : 0;
            String classCode = m.getClassificationCode() != null ? m.getClassificationCode() : (m.isPrescriptionRequired() ? "SCHEDULE_H" : "OTC");
            String className = rule != null ? rule.getDisplayName() : (m.isPrescriptionRequired() ? "Prescription Medicine" : "Over-the-Counter (OTC)");
            boolean autoSub = rule != null && !m.isPrescriptionRequired() && rule.isAutoSubstitutionAllowed();
            Integer maxUnits = rule != null ? rule.getMaxUnitsPerOrder() : (m.isPrescriptionRequired() ? 30 : 50);
            String warning = rule != null ? rule.getWarningText() : null;

            Pharmacy ph = m.getPharmacy();
            PharmacyOfferResponse bestOffer = offers.isEmpty() ? null : offers.get(0);
            Long pharmacyId = ph != null ? ph.getId() : (bestOffer != null ? bestOffer.pharmacyId() : null);
            String pharmacyName = ph != null ? ph.getPharmacyName() : (bestOffer != null ? bestOffer.pharmacyName() : "Verified Partner Pharmacy");
            String pharmacySlug = ph != null ? ph.getSlug() : "";
            String pharmacyCity = ph != null ? ph.getCity() : (bestOffer != null ? bestOffer.pharmacyCity() : "");

            return new PublicMedicineResponse(
                    m.getId(),
                    m.getName(),
                    m.getGenericName(),
                    m.getSlug(),
                    m.getBrand(),
                    m.getStrength(),
                    m.getManufacturer(),
                    m.getComposition(),
                    m.getDosageForm(),
                    m.getPackSize(),
                    m.getDescription(),
                    m.getMrpPrice(),
                    m.getSellingPrice(),
                    m.isPrescriptionRequired() || (rule != null && rule.isPrescriptionRequired()),
                    classCode,
                    className,
                    autoSub,
                    maxUnits,
                    warning,
                    available > 0,
                    available,
                    m.getCategory().getId(),
                    m.getCategory().getName(),
                    m.getCategory().getSlug(),
                    pharmacyId,
                    pharmacyName,
                    pharmacySlug,
                    pharmacyCity,
                    primaryUrl,
                    imageDtos,
                    offers
            );
        }
    }

    public record PharmacyInventoryUpsertRequest(
            @NotNull(message = "Medicine ID is required.")
            Long medicineId,

            @NotNull(message = "Selling price is required.")
            @DecimalMin(value = "0.01", message = "Selling price must be greater than zero.")
            BigDecimal sellingPrice,

            @NotNull(message = "MRP price is required.")
            @DecimalMin(value = "0.01", message = "MRP price must be greater than zero.")
            BigDecimal mrpPrice,

            @Min(0)
            Integer minimumStock,

            Boolean active,

            @Size(max = 100)
            String batchNumber,

            LocalDate manufacturingDate,

            LocalDate expiryDate,

            @Min(1)
            Integer initialQuantity,

            @DecimalMin(value = "0.01")
            BigDecimal purchasePrice
    ) {
    }

    public record PharmacyInventoryUpdateRequest(
            @NotNull @DecimalMin("0.01") BigDecimal sellingPrice,
            @NotNull @DecimalMin("0.01") BigDecimal mrpPrice,
            @NotNull @Min(0) Integer minimumStock,
            @NotNull Boolean active
    ) {
    }

    public record PharmacyInventoryResponse(
            Long id,
            Long pharmacyId,
            String pharmacyName,
            Long medicineId,
            String medicineName,
            String genericName,
            String brand,
            String strength,
            String packSize,
            String categoryName,
            BigDecimal sellingPrice,
            BigDecimal mrpPrice,
            Integer availableQuantity,
            Integer minimumStock,
            boolean active,
            boolean prescriptionRequired,
            Instant updatedAt
    ) {
        public static PharmacyInventoryResponse from(PharmacyInventory pi) {
            Medicine m = pi.getMedicine();
            return new PharmacyInventoryResponse(
                    pi.getId(),
                    pi.getPharmacy().getId(),
                    pi.getPharmacy().getPharmacyName(),
                    m.getId(),
                    m.getName(),
                    m.getGenericName(),
                    m.getBrand(),
                    m.getStrength(),
                    m.getPackSize(),
                    m.getCategory().getName(),
                    pi.getSellingPrice(),
                    pi.getMrpPrice(),
                    pi.getAvailableQuantity(),
                    pi.getMinimumStock(),
                    pi.isActive(),
                    m.isPrescriptionRequired(),
                    pi.getUpdatedAt()
            );
        }
    }

    public record CsvImportResultResponse(
            int totalRows,
            int importedCount,
            int skippedDuplicatesCount,
            int errorCount,
            List<String> errors
    ) {
    }
}
