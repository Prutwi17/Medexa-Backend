package com.medexa.medicine.service;

import com.medexa.category.Category;
import com.medexa.category.CategoryRepository;
import com.medexa.common.exception.BadRequestException;
import com.medexa.common.exception.BusinessRuleException;
import com.medexa.common.exception.ResourceNotFoundException;
import com.medexa.common.storage.FileStorageService;
import com.medexa.common.util.SlugUtils;
import com.medexa.inventory.PharmacyInventory;
import com.medexa.inventory.PharmacyInventoryRepository;
import com.medexa.medicine.Medicine;
import com.medexa.medicine.MedicineApprovalStatus;
import com.medexa.medicine.MedicineClassificationRule;
import com.medexa.medicine.MedicineImage;
import com.medexa.medicine.MedicineImageRepository;
import com.medexa.medicine.MedicineRepository;
import com.medexa.medicine.dto.MedicineDtos.CsvImportResultResponse;
import com.medexa.medicine.dto.MedicineDtos.MedicineImageResponse;
import com.medexa.medicine.dto.MedicineDtos.MedicineReviewRequest;
import com.medexa.medicine.dto.MedicineDtos.MedicineUpsertRequest;
import com.medexa.medicine.dto.MedicineDtos.PharmacyMedicineResponse;
import com.medexa.medicine.dto.MedicineDtos.PharmacyOfferResponse;
import com.medexa.notification.NotificationType;
import com.medexa.notification.service.NotificationService;
import com.medexa.medicine.dto.MedicineDtos.PublicMedicineResponse;
import com.medexa.pharmacy.Pharmacy;
import com.medexa.pharmacy.service.PharmacyService;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class MedicineService {

    private final MedicineRepository medicineRepository;
    private final MedicineImageRepository medicineImageRepository;
    private final CategoryRepository categoryRepository;
    private final PharmacyService pharmacyService;
    private final FileStorageService fileStorageService;
    private final MedicineClassificationService classificationService;
    private final NotificationService notificationService;
    private final PharmacyInventoryRepository pharmacyInventoryRepository;

    @Transactional(readOnly = true)
    public Page<PharmacyMedicineResponse> listOwnMedicines(
            Long userId,
            MedicineApprovalStatus status,
            String query,
            Pageable pageable) {
        Pharmacy pharmacy = pharmacyService.requirePharmacyByUserId(userId);
        Page<Medicine> page = medicineRepository.findByPharmacy(pharmacy.getId(), status, query, pageable);
        Map<Long, List<MedicineImage>> imagesByMedicine = loadImagesMap(page.getContent());
        return page.map(m -> PharmacyMedicineResponse.from(m, imagesByMedicine.getOrDefault(m.getId(), List.of())));
    }

    @Transactional(readOnly = true)
    public PharmacyMedicineResponse getOwnMedicine(Long userId, Long medicineId) {
        Pharmacy pharmacy = pharmacyService.requirePharmacyByUserId(userId);
        Medicine medicine = medicineRepository.findByIdAndPharmacyId(medicineId, pharmacy.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Medicine listing not found."));
        List<MedicineImage> images = medicineImageRepository
                .findByMedicineIdOrderByPrimaryImageDescDisplayOrderAscIdAsc(medicine.getId());
        return PharmacyMedicineResponse.from(medicine, images);
    }

    @Transactional
    public PharmacyMedicineResponse createMedicine(Long userId, MedicineUpsertRequest request) {
        Pharmacy pharmacy = pharmacyService.requireVerifiedActivePharmacy(userId);
        Category category = requireActiveCategory(request.categoryId());
        validatePricing(request.mrpPrice(), request.sellingPrice());

        MedicineClassificationRule rule = classificationService.resolveRule(
                request.classificationCode(),
                Boolean.TRUE.equals(request.prescriptionRequired())
        );
        boolean rxRequired = rule.isPrescriptionRequired() || Boolean.TRUE.equals(request.prescriptionRequired());

        String slug = SlugUtils.toUniqueSlug(
                request.name() + "-" + pharmacy.getId(),
                "medicine",
                medicineRepository::existsBySlug
        );

        Medicine medicine = Medicine.builder()
                .pharmacy(pharmacy)
                .category(category)
                .name(request.name().trim())
                .genericName(trimToNull(request.genericName()))
                .slug(slug)
                .brand(request.brand().trim())
                .strength(trimToNull(request.strength()))
                .manufacturer(request.manufacturer().trim())
                .composition(request.composition().trim())
                .dosageForm(request.dosageForm().trim())
                .packSize(request.packSize().trim())
                .description(request.description() != null ? request.description().trim() : null)
                .mrpPrice(request.mrpPrice())
                .sellingPrice(request.sellingPrice())
                .prescriptionRequired(rxRequired)
                .classificationCode(rule.getClassificationCode())
                .approvalStatus(MedicineApprovalStatus.PENDING_APPROVAL)
                .active(request.active() == null || request.active())
                .totalAvailableQuantity(0)
                .build();

        medicineRepository.save(medicine);
        return PharmacyMedicineResponse.from(medicine, List.of());
    }

    @Transactional
    public PharmacyMedicineResponse updateMedicine(Long userId, Long medicineId, MedicineUpsertRequest request) {
        Pharmacy pharmacy = pharmacyService.requireVerifiedActivePharmacy(userId);
        Medicine medicine = medicineRepository.findByIdAndPharmacyId(medicineId, pharmacy.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Medicine listing not found."));
        Category category = requireActiveCategory(request.categoryId());
        validatePricing(request.mrpPrice(), request.sellingPrice());

        medicine.setCategory(category);
        medicine.setName(request.name().trim());
        medicine.setGenericName(trimToNull(request.genericName()));
        medicine.setBrand(request.brand().trim());
        medicine.setStrength(trimToNull(request.strength()));
        medicine.setManufacturer(request.manufacturer().trim());
        medicine.setComposition(request.composition().trim());
        medicine.setDosageForm(request.dosageForm().trim());
        medicine.setPackSize(request.packSize().trim());
        medicine.setDescription(request.description() != null ? request.description().trim() : null);
        medicine.setMrpPrice(request.mrpPrice());
        medicine.setSellingPrice(request.sellingPrice());
        MedicineClassificationRule rule = classificationService.resolveRule(
                request.classificationCode(),
                Boolean.TRUE.equals(request.prescriptionRequired())
        );
        medicine.setPrescriptionRequired(rule.isPrescriptionRequired() || Boolean.TRUE.equals(request.prescriptionRequired()));
        medicine.setClassificationCode(rule.getClassificationCode());
        if (request.active() != null) {
            medicine.setActive(request.active());
        }

        // Edits to a rejected or approved listing re-enter compliance review
        medicine.setApprovalStatus(MedicineApprovalStatus.PENDING_APPROVAL);
        medicine.setRejectionReason(null);
        medicine.setReviewedBy(null);
        medicine.setReviewedAt(null);

        medicineRepository.save(medicine);
        List<MedicineImage> images = medicineImageRepository
                .findByMedicineIdOrderByPrimaryImageDescDisplayOrderAscIdAsc(medicine.getId());
        return PharmacyMedicineResponse.from(medicine, images);
    }

    @Transactional
    public void deleteMedicine(Long userId, Long medicineId) {
        Pharmacy pharmacy = pharmacyService.requirePharmacyByUserId(userId);
        Medicine medicine = medicineRepository.findByIdAndPharmacyId(medicineId, pharmacy.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Medicine listing not found."));
        medicine.setActive(false);
        medicineRepository.save(medicine);
    }

    @Transactional
    public MedicineImageResponse uploadImage(
            Long userId,
            Long medicineId,
            MultipartFile file,
            boolean primary,
            String altText) {
        Pharmacy pharmacy = pharmacyService.requireVerifiedActivePharmacy(userId);
        Medicine medicine = medicineRepository.findByIdAndPharmacyId(medicineId, pharmacy.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Medicine listing not found."));

        String imageUrl = fileStorageService.storeImage(FileStorageService.BUCKET_MEDICINES, file);
        List<MedicineImage> existingImages = medicineImageRepository
                .findByMedicineIdOrderByPrimaryImageDescDisplayOrderAscIdAsc(medicine.getId());

        boolean makePrimary = primary || existingImages.isEmpty();
        if (makePrimary) {
            for (MedicineImage existing : existingImages) {
                if (existing.isPrimaryImage()) {
                    existing.setPrimaryImage(false);
                    medicineImageRepository.save(existing);
                }
            }
        }

        MedicineImage image = MedicineImage.builder()
                .medicine(medicine)
                .imageUrl(imageUrl)
                .altText(altText != null && !altText.isBlank() ? altText.trim() : medicine.getName())
                .primaryImage(makePrimary)
                .displayOrder(existingImages.size())
                .build();
        medicineImageRepository.save(image);
        return MedicineImageResponse.from(image);
    }

    @Transactional
    public void deleteImage(Long userId, Long medicineId, Long imageId) {
        Pharmacy pharmacy = pharmacyService.requirePharmacyByUserId(userId);
        Medicine medicine = medicineRepository.findByIdAndPharmacyId(medicineId, pharmacy.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Medicine listing not found."));
        MedicineImage image = medicineImageRepository.findByIdAndMedicineId(imageId, medicine.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Medicine image not found."));
        medicineImageRepository.delete(image);
    }

    @Transactional(readOnly = true)
    public Page<PublicMedicineResponse> searchPublicCatalog(
            String query,
            Long categoryId,
            Long pharmacyId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            boolean inStockOnly,
            Boolean prescriptionRequired,
            Pageable pageable) {
        return searchPublicCatalog(
                query, categoryId, null, pharmacyId, minPrice, maxPrice, inStockOnly, prescriptionRequired, pageable
        );
    }

    @Transactional(readOnly = true)
    public Page<PublicMedicineResponse> searchPublicCatalog(
            String query,
            Long categoryId,
            String brand,
            Long pharmacyId,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            boolean inStockOnly,
            Boolean prescriptionRequired,
            Pageable pageable) {
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw new BadRequestException("Minimum price cannot exceed maximum price.");
        }
        Page<Medicine> page = medicineRepository.searchPublicCatalog(
                query, categoryId, brand, pharmacyId, minPrice, maxPrice, inStockOnly, prescriptionRequired, pageable
        );
        Map<Long, List<MedicineImage>> imagesByMedicine = loadImagesMap(page.getContent());
        Map<String, MedicineClassificationRule> ruleMap = classificationService.loadRuleMap();
        return page.map(m -> PublicMedicineResponse.from(
                m,
                imagesByMedicine.getOrDefault(m.getId(), List.of()),
                ruleMap.get(m.getClassificationCode() != null ? m.getClassificationCode().toUpperCase() : "OTC")
        ));
    }

    @Transactional(readOnly = true)
    public List<String> listDistinctApprovedBrands() {
        return medicineRepository.findDistinctApprovedBrands();
    }

    @Transactional(readOnly = true)
    public Page<PharmacyMedicineResponse> searchCentralCatalogForPharmacy(
            String query,
            Long categoryId,
            Pageable pageable) {
        Page<Medicine> page = medicineRepository.searchCentralCatalogForPharmacy(query, categoryId, pageable);
        Map<Long, List<MedicineImage>> imagesByMedicine = loadImagesMap(page.getContent());
        return page.map(m -> PharmacyMedicineResponse.from(m, imagesByMedicine.getOrDefault(m.getId(), List.of())));
    }

    @Transactional(readOnly = true)
    public PublicMedicineResponse getPublicMedicineDetail(String slug) {
        Medicine medicine = medicineRepository.findPublicDetailBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine not found in catalog."));
        List<MedicineImage> images = medicineImageRepository
                .findByMedicineIdOrderByPrimaryImageDescDisplayOrderAscIdAsc(medicine.getId());
        Map<String, MedicineClassificationRule> ruleMap = classificationService.loadRuleMap();
        List<PharmacyOfferResponse> offers = pharmacyInventoryRepository
                .findActiveOffersForMedicine(medicine.getId())
                .stream()
                .map(PharmacyOfferResponse::from)
                .toList();
        return PublicMedicineResponse.from(
                medicine,
                images,
                ruleMap.get(medicine.getClassificationCode() != null ? medicine.getClassificationCode().toUpperCase() : "OTC"),
                offers
        );
    }

    @Transactional(readOnly = true)
    public List<MedicineImageResponse> getPublicMedicineImages(Long medicineId) {
        Medicine medicine = medicineRepository.findById(medicineId)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine not found."));
        if (medicine.getApprovalStatus() != MedicineApprovalStatus.APPROVED || !medicine.isActive()) {
            throw new ResourceNotFoundException("Medicine images not available.");
        }
        return medicineImageRepository.findByMedicineIdOrderByPrimaryImageDescDisplayOrderAscIdAsc(medicineId)
                .stream()
                .map(MedicineImageResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<PharmacyMedicineResponse> listAdminQueue(
            MedicineApprovalStatus status,
            String query,
            Pageable pageable) {
        Page<Medicine> page = medicineRepository.findForAdminQueue(status, query, pageable);
        Map<Long, List<MedicineImage>> imagesByMedicine = loadImagesMap(page.getContent());
        return page.map(m -> PharmacyMedicineResponse.from(m, imagesByMedicine.getOrDefault(m.getId(), List.of())));
    }

    @Transactional
    public PharmacyMedicineResponse reviewMedicine(Long adminUserId, Long medicineId, MedicineReviewRequest request) {
        Medicine medicine = medicineRepository.findById(medicineId)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine listing not found."));

        if (Boolean.TRUE.equals(request.approved())) {
            medicine.setApprovalStatus(MedicineApprovalStatus.APPROVED);
            medicine.setRejectionReason(null);
        } else {
            if (request.rejectionReason() == null || request.rejectionReason().isBlank()) {
                throw new BadRequestException("A rejection reason is required when rejecting a medicine listing.");
            }
            medicine.setApprovalStatus(MedicineApprovalStatus.REJECTED);
            medicine.setRejectionReason(request.rejectionReason().trim());
        }
        medicine.setReviewedBy(adminUserId);
        medicine.setReviewedAt(Instant.now());
        medicineRepository.save(medicine);

        if (medicine.getPharmacy() != null && medicine.getPharmacy().getUser() != null) {
            Long pharmacyOwnerId = medicine.getPharmacy().getUser().getId();
            if (Boolean.TRUE.equals(request.approved())) {
                notificationService.sendAndEmail(
                        pharmacyOwnerId,
                        NotificationType.MEDICINE_APPROVED,
                        "Medicine Approved",
                        "Your medicine listing '" + medicine.getName() + "' has been approved for sale.",
                        "MEDICINE",
                        medicine.getId()
                );
            } else {
                notificationService.sendAndEmail(
                        pharmacyOwnerId,
                        NotificationType.MEDICINE_REJECTED,
                        "Medicine Listing Rejected",
                        "Your medicine listing '" + medicine.getName() + "' was rejected: " + medicine.getRejectionReason(),
                        "MEDICINE",
                        medicine.getId()
                );
            }
        }

        List<MedicineImage> images = medicineImageRepository
                .findByMedicineIdOrderByPrimaryImageDescDisplayOrderAscIdAsc(medicine.getId());
        return PharmacyMedicineResponse.from(medicine, images);
    }

    @Transactional
    public PharmacyMedicineResponse createCentralMedicine(Long adminUserId, MedicineUpsertRequest request) {
        Category category = requireActiveCategory(request.categoryId());
        validatePricing(request.mrpPrice(), request.sellingPrice());

        if (medicineRepository.existsByNameIgnoreCaseAndBrandIgnoreCaseAndPackSizeIgnoreCase(
                request.name().trim(), request.brand().trim(), request.packSize().trim())) {
            throw new BusinessRuleException("A medicine with this name, brand, and pack size already exists in the central catalog.");
        }

        MedicineClassificationRule rule = classificationService.resolveRule(
                request.classificationCode(),
                Boolean.TRUE.equals(request.prescriptionRequired())
        );
        boolean rxRequired = rule.isPrescriptionRequired() || Boolean.TRUE.equals(request.prescriptionRequired());
        String slug = SlugUtils.toUniqueSlug(request.name(), "medicine", medicineRepository::existsBySlug);

        Medicine medicine = Medicine.builder()
                .pharmacy(null)
                .category(category)
                .name(request.name().trim())
                .genericName(trimToNull(request.genericName()))
                .slug(slug)
                .brand(request.brand().trim())
                .strength(trimToNull(request.strength()))
                .manufacturer(request.manufacturer().trim())
                .composition(request.composition().trim())
                .dosageForm(request.dosageForm().trim())
                .packSize(request.packSize().trim())
                .description(request.description() != null ? request.description().trim() : null)
                .mrpPrice(request.mrpPrice())
                .sellingPrice(request.sellingPrice())
                .prescriptionRequired(rxRequired)
                .classificationCode(rule.getClassificationCode())
                .approvalStatus(MedicineApprovalStatus.APPROVED)
                .reviewedBy(adminUserId)
                .reviewedAt(Instant.now())
                .active(request.active() == null || request.active())
                .totalAvailableQuantity(0)
                .build();

        medicineRepository.save(medicine);
        return PharmacyMedicineResponse.from(medicine, List.of());
    }

    @Transactional
    public PharmacyMedicineResponse updateCentralMedicine(Long adminUserId, Long medicineId, MedicineUpsertRequest request) {
        Medicine medicine = medicineRepository.findById(medicineId)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine not found."));
        Category category = requireActiveCategory(request.categoryId());
        validatePricing(request.mrpPrice(), request.sellingPrice());

        medicine.setCategory(category);
        medicine.setName(request.name().trim());
        medicine.setGenericName(trimToNull(request.genericName()));
        medicine.setBrand(request.brand().trim());
        medicine.setStrength(trimToNull(request.strength()));
        medicine.setManufacturer(request.manufacturer().trim());
        medicine.setComposition(request.composition().trim());
        medicine.setDosageForm(request.dosageForm().trim());
        medicine.setPackSize(request.packSize().trim());
        medicine.setDescription(request.description() != null ? request.description().trim() : null);
        medicine.setMrpPrice(request.mrpPrice());
        medicine.setSellingPrice(request.sellingPrice());
        MedicineClassificationRule rule = classificationService.resolveRule(
                request.classificationCode(),
                Boolean.TRUE.equals(request.prescriptionRequired())
        );
        medicine.setPrescriptionRequired(rule.isPrescriptionRequired() || Boolean.TRUE.equals(request.prescriptionRequired()));
        medicine.setClassificationCode(rule.getClassificationCode());
        if (request.active() != null) {
            medicine.setActive(request.active());
        }
        medicine.setReviewedBy(adminUserId);
        medicine.setReviewedAt(Instant.now());
        medicineRepository.save(medicine);

        List<MedicineImage> images = medicineImageRepository
                .findByMedicineIdOrderByPrimaryImageDescDisplayOrderAscIdAsc(medicine.getId());
        return PharmacyMedicineResponse.from(medicine, images);
    }

    @Transactional
    public MedicineImageResponse uploadAdminImage(
            Long medicineId,
            MultipartFile file,
            boolean primary,
            String altText) {
        Medicine medicine = medicineRepository.findById(medicineId)
                .orElseThrow(() -> new ResourceNotFoundException("Medicine not found."));

        String imageUrl = fileStorageService.storeImage(FileStorageService.BUCKET_MEDICINES, file);
        List<MedicineImage> existingImages = medicineImageRepository
                .findByMedicineIdOrderByPrimaryImageDescDisplayOrderAscIdAsc(medicine.getId());

        boolean makePrimary = primary || existingImages.isEmpty();
        if (makePrimary) {
            for (MedicineImage existing : existingImages) {
                if (existing.isPrimaryImage()) {
                    existing.setPrimaryImage(false);
                    medicineImageRepository.save(existing);
                }
            }
        }

        MedicineImage image = MedicineImage.builder()
                .medicine(medicine)
                .imageUrl(imageUrl)
                .altText(altText != null && !altText.isBlank() ? altText.trim() : medicine.getName())
                .primaryImage(makePrimary)
                .displayOrder(existingImages.size())
                .build();
        medicineImageRepository.save(image);
        return MedicineImageResponse.from(image);
    }

    @Transactional
    public CsvImportResultResponse importMedicinesCsv(Long adminUserId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("CSV file is empty.");
        }
        int totalRows = 0;
        int imported = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null) {
                throw new BadRequestException("CSV file is missing a header row.");
            }
            String line;
            int lineNumber = 1;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                totalRows++;
                List<String> cols = parseCsvLine(line);
                if (cols.size() < 11) {
                    errors.add("Row " + lineNumber + ": Expected 11+ columns (name,genericName,brand,strength,categorySlug,manufacturer,composition,dosageForm,packSize,mrpPrice,sellingPrice,prescriptionRequired,description).");
                    continue;
                }
                try {
                    String name = cols.get(0).trim();
                    String genericName = trimToNull(cols.get(1));
                    String brand = cols.get(2).trim();
                    String strength = trimToNull(cols.get(3));
                    String categoryRef = cols.get(4).trim();
                    String manufacturer = cols.get(5).trim();
                    String composition = cols.get(6).trim();
                    String dosageForm = cols.get(7).trim();
                    String packSize = cols.get(8).trim();
                    BigDecimal mrp = new BigDecimal(cols.get(9).trim());
                    BigDecimal selling = new BigDecimal(cols.get(10).trim());
                    boolean rxRequired = cols.size() > 11 && Boolean.parseBoolean(cols.get(11).trim());
                    String description = cols.size() > 12 ? trimToNull(cols.get(12)) : null;

                    if (name.isBlank() || brand.isBlank() || manufacturer.isBlank() || composition.isBlank() || packSize.isBlank()) {
                        errors.add("Row " + lineNumber + ": Required text field is blank.");
                        continue;
                    }
                    if (selling.compareTo(BigDecimal.ZERO) <= 0 || selling.compareTo(mrp) > 0) {
                        errors.add("Row " + lineNumber + ": Invalid pricing (sellingPrice must be > 0 and <= mrpPrice).");
                        continue;
                    }
                    if (medicineRepository.existsByNameIgnoreCaseAndBrandIgnoreCaseAndPackSizeIgnoreCase(name, brand, packSize)) {
                        skipped++;
                        continue;
                    }

                    Category category = categoryRepository.findBySlug(categoryRef)
                            .or(() -> categoryRepository.findByNameIgnoreCase(categoryRef))
                            .orElse(null);
                    if (category == null || !category.isActive()) {
                        errors.add("Row " + lineNumber + ": Active category '" + categoryRef + "' not found.");
                        continue;
                    }

                    MedicineClassificationRule rule = classificationService.resolveRule(null, rxRequired);
                    String slug = SlugUtils.toUniqueSlug(name, "medicine", medicineRepository::existsBySlug);
                    medicineRepository.save(Medicine.builder()
                            .pharmacy(null)
                            .category(category)
                            .name(name)
                            .genericName(genericName)
                            .slug(slug)
                            .brand(brand)
                            .strength(strength)
                            .manufacturer(manufacturer)
                            .composition(composition)
                            .dosageForm(dosageForm.isBlank() ? "Tablet" : dosageForm)
                            .packSize(packSize)
                            .description(description)
                            .mrpPrice(mrp)
                            .sellingPrice(selling)
                            .prescriptionRequired(rxRequired || rule.isPrescriptionRequired())
                            .classificationCode(rule.getClassificationCode())
                            .approvalStatus(MedicineApprovalStatus.APPROVED)
                            .reviewedBy(adminUserId)
                            .reviewedAt(Instant.now())
                            .active(true)
                            .totalAvailableQuantity(0)
                            .build());
                    imported++;
                } catch (Exception rowEx) {
                    errors.add("Row " + lineNumber + ": " + rowEx.getMessage());
                }
            }
        } catch (BadRequestException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BadRequestException("Failed to read CSV file: " + ex.getMessage());
        }

        return new CsvImportResultResponse(totalRows, imported, skipped, errors.size(), errors);
    }

    private List<String> parseCsvLine(String line) {
        List<String> tokens = new ArrayList<>();
        StringBuilder sb = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    sb.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (c == ',' && !inQuotes) {
                tokens.add(sb.toString());
                sb.setLength(0);
            } else {
                sb.append(c);
            }
        }
        tokens.add(sb.toString());
        return tokens;
    }

    private String trimToNull(String val) {
        if (val == null || val.isBlank()) {
            return null;
        }
        return val.trim();
    }

    private Category requireActiveCategory(Long categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new ResourceNotFoundException("Selected category was not found."));
        if (!category.isActive()) {
            throw new BusinessRuleException("Selected category is inactive and cannot be used for listings.");
        }
        return category;
    }

    private void validatePricing(BigDecimal mrpPrice, BigDecimal sellingPrice) {
        if (sellingPrice.compareTo(mrpPrice) > 0) {
            throw new BadRequestException("Selling price cannot exceed MRP price.");
        }
    }

    private Map<Long, List<MedicineImage>> loadImagesMap(List<Medicine> medicines) {
        if (medicines.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = medicines.stream().map(Medicine::getId).toList();
        return medicineImageRepository.findByMedicineIdInOrderByPrimaryImageDescDisplayOrderAscIdAsc(ids)
                .stream()
                .collect(Collectors.groupingBy(img -> img.getMedicine().getId()));
    }
}
