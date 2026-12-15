package com.medexa.medicine.service;

import com.medexa.category.Category;
import com.medexa.category.CategoryRepository;
import com.medexa.inventory.MedicineBatch;
import com.medexa.inventory.MedicineBatchRepository;
import com.medexa.inventory.PharmacyInventory;
import com.medexa.inventory.PharmacyInventoryRepository;
import com.medexa.medicine.Medicine;
import com.medexa.medicine.MedicineApprovalStatus;
import com.medexa.medicine.MedicineImage;
import com.medexa.medicine.MedicineImageRepository;
import com.medexa.medicine.MedicineRepository;
import com.medexa.pharmacy.Pharmacy;
import com.medexa.pharmacy.PharmacyDeliveryZone;
import com.medexa.pharmacy.PharmacyDeliveryZoneRepository;
import com.medexa.pharmacy.PharmacyLicense;
import com.medexa.pharmacy.PharmacyLicenseRepository;
import com.medexa.pharmacy.PharmacyRepository;
import com.medexa.pharmacy.VerificationStatus;
import com.medexa.user.AccountStatus;
import com.medexa.user.AuthProvider;
import com.medexa.user.User;
import com.medexa.user.UserRepository;
import com.medexa.user.UserRole;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Storefront catalog & primary dispensing pharmacy initializer.
 * Enabled by default in {@code dev} and opt-in via {@code CATALOG_SEED_ENABLED=true}.
 * Seeds categories, the 80-medicine catalog, and primary pharmacy inventory without demo/test orders or riders.
 */
@Slf4j
@Component
@org.springframework.core.annotation.Order(2)
@ConditionalOnProperty(name = "app.seed.catalog-enabled", havingValue = "true")
@RequiredArgsConstructor
public class DevCatalogSeeder implements ApplicationRunner {

    private static final String PRIMARY_PHARMACY_EMAIL = "pruthibiraj568@gmail.com";

    private final CategoryRepository categoryRepository;
    private final MedicineRepository medicineRepository;
    private final MedicineImageRepository medicineImageRepository;
    private final ObjectMapper objectMapper;
    private final UserRepository userRepository;
    private final PharmacyRepository pharmacyRepository;
    private final PharmacyLicenseRepository pharmacyLicenseRepository;
    private final PharmacyDeliveryZoneRepository zoneRepository;
    private final PharmacyInventoryRepository inventoryRepository;
    private final MedicineBatchRepository batchRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${DEV_PARTNER_PHARMACY_PASSWORD:}")
    private String primaryPharmacyPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Pharmacy primaryPharmacy = ensurePrimaryPharmacy();
        Map<String, Category> categories = ensureCategories();
        seedCatalogFromJson(categories, primaryPharmacy);
    }

    private Pharmacy ensurePrimaryPharmacy() {
        String initialPwd = (primaryPharmacyPassword != null && !primaryPharmacyPassword.isBlank())
                ? primaryPharmacyPassword
                : UUID.randomUUID().toString();

        User owner = userRepository.findByEmailIgnoreCase(PRIMARY_PHARMACY_EMAIL)
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Dr. Kavitha Nair")
                        .email(PRIMARY_PHARMACY_EMAIL)
                        .phoneNumber("+919845056800")
                        .passwordHash(passwordEncoder.encode(initialPwd))
                        .role(UserRole.PHARMACY)
                        .accountStatus(AccountStatus.ACTIVE)
                        .authProvider(AuthProvider.LOCAL)
                        .emailVerified(true)
                        .build()));

        if (primaryPharmacyPassword != null && !primaryPharmacyPassword.isBlank()
                && !passwordEncoder.matches(primaryPharmacyPassword, owner.getPasswordHash())) {
            owner.setPasswordHash(passwordEncoder.encode(primaryPharmacyPassword));
            userRepository.save(owner);
        }

        Pharmacy pharmacy = pharmacyRepository.findByUserId(owner.getId())
                .orElseGet(() -> pharmacyRepository.save(Pharmacy.builder()
                        .user(owner)
                        .pharmacyName("VitalMed Bengaluru Pharmacy")
                        .slug("vitalmed-bengaluru-pharmacy")
                        .contactPhone("+919845056800")
                        .addressLine("18th Main Road, BTM 2nd Stage")
                        .city("Bengaluru")
                        .state("Karnataka")
                        .postalCode("560029")
                        .latitude(new BigDecimal("12.916600"))
                        .longitude(new BigDecimal("77.610100"))
                        .verificationStatus(VerificationStatus.APPROVED)
                        .acceptingOrders(true)
                        .verifiedAt(Instant.now())
                        .build()));

        if (!pharmacyLicenseRepository.existsByLicenseNumberIgnoreCase("KA-BLR-DL-2026-0089")
                && pharmacyLicenseRepository.findFirstByPharmacyIdOrderByCreatedAtDesc(pharmacy.getId()).isEmpty()) {
            pharmacyLicenseRepository.save(PharmacyLicense.builder()
                    .pharmacy(pharmacy)
                    .licenseNumber("KA-BLR-DL-2026-0089")
                    .issuingAuthority("Karnataka State Drug Control Department")
                    .pharmacistName("Dr. Kavitha Nair")
                    .pharmacistRegistrationNumber("KSPC-44182")
                    .expiryDate(LocalDate.now().plusYears(3))
                    .documentUrl("/api/v1/files/licenses/vitalmed-license.png")
                    .verificationStatus(VerificationStatus.APPROVED)
                    .reviewedAt(Instant.now())
                    .reviewNotes("Verified Bengaluru retail pharmacy license")
                    .build());
        } else {
            pharmacyLicenseRepository.findFirstByPharmacyIdOrderByCreatedAtDesc(pharmacy.getId()).ifPresent(lic -> {
                if (lic.getDocumentUrl() == null || lic.getDocumentUrl().isBlank()) {
                    lic.setDocumentUrl("/api/v1/files/licenses/vitalmed-license.png");
                    pharmacyLicenseRepository.save(lic);
                }
            });
        }

        seedZonesForAllBengaluruRegions(pharmacy);
        return pharmacy;
    }

    private Map<String, Category> ensureCategories() {
        Map<String, Category> map = new LinkedHashMap<>();
        map.put("pain-fever", saveCat("Pain & Fever", "pain-fever", "Fever, headache, and pain relief therapies", 1));
        map.put("antibiotics-rx", saveCat("Antibiotics & Rx", "antibiotics-rx", "Prescription anti-infective therapies", 2));
        map.put("diabetes-care", saveCat("Diabetes Care", "diabetes-care", "Blood glucose management", 3));
        map.put("cardiac-bp", saveCat("Cardiac & BP", "cardiac-bp", "Cardiovascular and blood pressure support", 4));
        map.put("vitamins-nutrition", saveCat("Vitamins & Nutrition", "vitamins-nutrition", "Daily supplements and immunity", 5));
        map.put("respiratory-allergy", saveCat("Respiratory & Allergy", "respiratory-allergy", "Antihistamines, cough syrups, and allergy relief", 6));
        map.put("digestive-care", saveCat("Digestive Care", "digestive-care", "Acidity, gut health, and digestive relief", 7));
        map.put("skin-dermatology", saveCat("Skin & Dermatology", "skin-dermatology", "Topical creams, antiseptics, and skin care", 8));
        return map;
    }

    private void seedCatalogFromJson(Map<String, Category> categories, Pharmacy primaryPharmacy) {
        try (InputStream is = new ClassPathResource("seed/catalog-80.json").getInputStream()) {
            JsonNode items = objectMapper.readTree(is);
            for (JsonNode node : items) {
                Category category = categories.get(node.path("catSlug").asText());
                if (category == null) {
                    continue;
                }
                Medicine med = upsertCatalogMedicine(category, node);
                ensurePrimaryImage(med);
                ensurePharmacyStockAndBatch(primaryPharmacy, med, node.path("qty").asInt(), node.path("batch").asText());
                Integer total = batchRepository.sumSellableQuantity(med.getId(), LocalDate.now());
                med.setTotalAvailableQuantity(total != null ? total : 0);
                medicineRepository.save(med);
            }
            log.info("[SEED] Synchronized {} catalog medicines across 8 categories for {}.",
                    items.size(), primaryPharmacy.getPharmacyName());
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to seed medicine catalog from seed/catalog-80.json", ex);
        }
    }

    private Medicine upsertCatalogMedicine(Category category, JsonNode node) {
        String slug = node.path("slug").asText();
        BigDecimal mrpPrice = new BigDecimal(node.path("mrp").asText());
        BigDecimal sellingPrice = new BigDecimal(node.path("selling").asText());

        Medicine med = medicineRepository.findBySlug(slug).orElseGet(() -> Medicine.builder().slug(slug).build());
        med.setPharmacy(null);
        med.setCategory(category);
        med.setName(node.path("name").asText());
        med.setGenericName(node.path("generic").asText());
        med.setBrand(node.path("brand").asText());
        med.setStrength(node.path("strength").asText());
        med.setManufacturer(node.path("manufacturer").asText());
        med.setComposition(node.path("composition").asText());
        med.setDosageForm(node.path("dosageForm").asText());
        med.setPackSize(node.path("packSize").asText());
        med.setDescription(node.path("desc").asText());
        med.setMrpPrice(mrpPrice);
        med.setSellingPrice(sellingPrice);
        med.setPrescriptionRequired(node.path("rx").asBoolean());
        med.setClassificationCode(node.path("classCode").asText("OTC"));
        med.setApprovalStatus(MedicineApprovalStatus.APPROVED);
        if (med.getReviewedAt() == null) {
            med.setReviewedAt(Instant.now());
        }
        med.setActive(true);
        return medicineRepository.save(med);
    }

    private void ensurePrimaryImage(Medicine med) {
        List<MedicineImage> existing = medicineImageRepository
                .findByMedicineIdOrderByPrimaryImageDescDisplayOrderAscIdAsc(med.getId());
        String expectedUrl = "/api/v1/files/medicines/" + med.getSlug() + ".jpg?v=20261210";
        if (existing.isEmpty()) {
            medicineImageRepository.save(MedicineImage.builder()
                    .medicine(med)
                    .imageUrl(expectedUrl)
                    .altText(med.getName())
                    .primaryImage(true)
                    .displayOrder(0)
                    .build());
        } else {
            MedicineImage primary = existing.get(0);
            boolean dirty = false;
            if (!expectedUrl.equals(primary.getImageUrl())) {
                primary.setImageUrl(expectedUrl);
                dirty = true;
            }
            if (!med.getName().equals(primary.getAltText())) {
                primary.setAltText(med.getName());
                dirty = true;
            }
            if (dirty) {
                medicineImageRepository.save(primary);
            }
        }
    }

    private void ensurePharmacyStockAndBatch(Pharmacy pharmacy, Medicine med, int qty, String batchNumber) {
        if (pharmacy == null) {
            return;
        }
        Optional<PharmacyInventory> existingInv = inventoryRepository
                .findByPharmacyIdAndMedicineId(pharmacy.getId(), med.getId());
        PharmacyInventory inv = existingInv.orElseGet(() -> inventoryRepository.save(PharmacyInventory.builder()
                .pharmacy(pharmacy)
                .medicine(med)
                .mrpPrice(med.getMrpPrice())
                .sellingPrice(med.getSellingPrice())
                .availableQuantity(qty)
                .minimumStock(10)
                .active(true)
                .build()));

        if (existingInv.isEmpty() && !batchRepository.existsByMedicineIdAndBatchNumberIgnoreCase(med.getId(), batchNumber)) {
            batchRepository.save(MedicineBatch.builder()
                    .medicine(med)
                    .pharmacy(pharmacy)
                    .inventory(inv)
                    .batchNumber(batchNumber)
                    .manufacturingDate(LocalDate.now().minusMonths(2))
                    .expiryDate(LocalDate.now().plusMonths(18))
                    .initialQuantity(qty)
                    .availableQuantity(qty)
                    .reservedQuantity(0)
                    .purchasePrice(med.getSellingPrice().multiply(new BigDecimal("0.75")))
                    .sellingPrice(med.getSellingPrice())
                    .active(true)
                    .build());
        }
    }

    private void seedZonesForAllBengaluruRegions(Pharmacy pharmacy) {
        seedZonesForRegion(pharmacy, "Central Bengaluru", List.of("560001", "560002", "560008", "560025"),
                new BigDecimal("25.00"), new BigDecimal("100.00"), 30);
        seedZonesForRegion(pharmacy, "South Bengaluru", List.of("560029", "560034", "560041", "560076", "560078"),
                new BigDecimal("35.00"), new BigDecimal("150.00"), 40);
        seedZonesForRegion(pharmacy, "East Bengaluru", List.of("560037", "560038", "560048", "560066"),
                new BigDecimal("25.00"), new BigDecimal("100.00"), 30);
        seedZonesForRegion(pharmacy, "Outer East", List.of("560035", "560093", "560102", "560103"),
                new BigDecimal("40.00"), new BigDecimal("150.00"), 45);
        seedZonesForRegion(pharmacy, "North Bengaluru", List.of("560024", "560043", "560063", "560064"),
                new BigDecimal("35.00"), new BigDecimal("150.00"), 40);
        seedZonesForRegion(pharmacy, "West Bengaluru", List.of("560003", "560010", "560022", "560040"),
                new BigDecimal("30.00"), new BigDecimal("120.00"), 35);
    }

    private void seedZonesForRegion(
            Pharmacy pharmacy,
            String zoneName,
            List<String> postalCodes,
            BigDecimal deliveryFee,
            BigDecimal minOrderAmount,
            int estimatedMinutes) {
        for (String postalCode : postalCodes) {
            if (zoneRepository.existsByPharmacyIdAndPostalCodeIgnoreCase(pharmacy.getId(), postalCode)) {
                continue;
            }
            zoneRepository.save(PharmacyDeliveryZone.builder()
                    .pharmacy(pharmacy)
                    .zoneName(zoneName)
                    .postalCode(postalCode)
                    .city("Bengaluru")
                    .deliveryFee(deliveryFee)
                    .minOrderAmount(minOrderAmount)
                    .estimatedDeliveryMinutes(estimatedMinutes)
                    .active(true)
                    .build());
        }
    }

    private Category saveCat(String name, String slug, String desc, int order) {
        return categoryRepository.findBySlug(slug).orElseGet(() -> categoryRepository.save(Category.builder()
                .name(name)
                .slug(slug)
                .description(desc)
                .displayOrder(order)
                .active(true)
                .build()));
    }
}
