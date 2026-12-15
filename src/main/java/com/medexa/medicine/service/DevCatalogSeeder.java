package com.medexa.medicine.service;

import com.medexa.address.CustomerAddress;
import com.medexa.address.CustomerAddressRepository;
import com.medexa.category.Category;
import com.medexa.category.CategoryRepository;
import com.medexa.checkout.CheckoutSession;
import com.medexa.checkout.CheckoutSessionRepository;
import com.medexa.checkout.CheckoutStatus;
import com.medexa.delivery.Delivery;
import com.medexa.delivery.DeliveryRepository;
import com.medexa.delivery.DeliveryStatus;
import com.medexa.delivery.ProofType;
import com.medexa.inventory.MedicineBatch;
import com.medexa.inventory.MedicineBatchRepository;
import com.medexa.inventory.PharmacyInventory;
import com.medexa.inventory.PharmacyInventoryRepository;
import com.medexa.medicine.Medicine;
import com.medexa.medicine.MedicineApprovalStatus;
import com.medexa.medicine.MedicineImage;
import com.medexa.medicine.MedicineImageRepository;
import com.medexa.medicine.MedicineRepository;
import com.medexa.order.DeliveryAssignmentStatus;
import com.medexa.order.Order;
import com.medexa.order.OrderItem;
import com.medexa.order.OrderItemRepository;
import com.medexa.order.OrderPaymentStatus;
import com.medexa.order.OrderRepository;
import com.medexa.order.OrderStatus;
import com.medexa.payment.Payment;
import com.medexa.payment.PaymentRepository;
import com.medexa.payment.PaymentStatus;
import com.medexa.pharmacy.Pharmacy;
import com.medexa.pharmacy.PharmacyDeliveryZone;
import com.medexa.pharmacy.PharmacyDeliveryZoneRepository;
import com.medexa.pharmacy.PharmacyLicense;
import com.medexa.pharmacy.PharmacyLicenseRepository;
import com.medexa.pharmacy.PharmacyRepository;
import com.medexa.pharmacy.VerificationStatus;
import com.medexa.rider.EarningStatus;
import com.medexa.rider.Rider;
import com.medexa.rider.RiderAvailabilityStatus;
import com.medexa.rider.RiderDeliveryZone;
import com.medexa.rider.RiderDeliveryZoneRepository;
import com.medexa.rider.RiderEarning;
import com.medexa.rider.RiderEarningRepository;
import com.medexa.rider.RiderRepository;
import com.medexa.rider.RiderSalaryConfig;
import com.medexa.rider.RiderSalaryConfigRepository;
import com.medexa.rider.VehicleType;
import com.medexa.user.AccountStatus;
import com.medexa.user.AuthProvider;
import com.medexa.user.User;
import com.medexa.user.UserRepository;
import com.medexa.user.UserRole;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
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
 * Sample catalog & demo data initializer.
 * Enabled by default in {@code dev} and opt-in in any environment via {@code CATALOG_SEED_ENABLED=true}.
 * Idempotent across restarts; never runs when {@code app.seed.catalog-enabled=false} (such as {@code test}).
 */
@Slf4j
@Component
@org.springframework.core.annotation.Order(2)
@ConditionalOnProperty(name = "app.seed.catalog-enabled", havingValue = "true")
@RequiredArgsConstructor
public class DevCatalogSeeder implements ApplicationRunner {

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
    private final RiderRepository riderRepository;
    private final RiderDeliveryZoneRepository riderZoneRepository;
    private final RiderEarningRepository riderEarningRepository;
    private final RiderSalaryConfigRepository riderSalaryConfigRepository;
    private final CustomerAddressRepository customerAddressRepository;
    private final CheckoutSessionRepository checkoutSessionRepository;
    private final PaymentRepository paymentRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final DeliveryRepository deliveryRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${DEV_PHARMACY_PASSWORD:}")
    private String devPharmacyPassword;

    @Value("${DEV_PARTNER_PHARMACY_PASSWORD:}")
    private String devPartnerPharmacyPassword;

    @Value("${DEV_RIDER_PASSWORD:}")
    private String devRiderPassword;

    @Value("${DEV_CUSTOMER_PASSWORD:}")
    private String devCustomerPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (devPharmacyPassword != null && !devPharmacyPassword.isBlank()) {
            userRepository.findByEmailIgnoreCase("dev-pharmacy@medexa.local").ifPresent(existing -> {
                if (!passwordEncoder.matches(devPharmacyPassword, existing.getPasswordHash())) {
                    existing.setPasswordHash(passwordEncoder.encode(devPharmacyPassword));
                    userRepository.save(existing);
                }
            });
        }

        Pharmacy centralCare = ensureCentralPharmacy();
        Map<String, Category> categories = ensureCategories();

        ensurePartnerPharmacyAndRiders(centralCare, categories);
    }

    private Pharmacy ensureCentralPharmacy() {
        String initialPharmaPassword = (devPharmacyPassword != null && !devPharmacyPassword.isBlank())
                ? devPharmacyPassword
                : UUID.randomUUID().toString();

        User pharmaOwner = userRepository.findByEmailIgnoreCase("dev-pharmacy@medexa.local")
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Medexa Sample Pharmacy")
                        .email("dev-pharmacy@medexa.local")
                        .phoneNumber("9000000001")
                        .passwordHash(passwordEncoder.encode(initialPharmaPassword))
                        .role(UserRole.PHARMACY)
                        .accountStatus(AccountStatus.ACTIVE)
                        .authProvider(AuthProvider.LOCAL)
                        .emailVerified(true)
                        .build()));

        Pharmacy pharmacy = pharmacyRepository.findByUserId(pharmaOwner.getId())
                .orElseGet(() -> pharmacyRepository.save(Pharmacy.builder()
                        .user(pharmaOwner)
                        .pharmacyName("Medexa Central Care Pharmacy (Sample)")
                        .slug("medexa-central-care-sample")
                        .contactPhone("9000000001")
                        .addressLine("12 Health Avenue, Indiranagar")
                        .city("Bengaluru")
                        .state("Karnataka")
                        .postalCode("560038")
                        .verificationStatus(VerificationStatus.APPROVED)
                        .acceptingOrders(true)
                        .verifiedAt(Instant.now())
                        .build()));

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

    private void seedCatalogFromJson(
            Map<String, Category> categories,
            Pharmacy centralCare,
            Pharmacy vitalMed) {
        try (InputStream is = new ClassPathResource("seed/catalog-80.json").getInputStream()) {
            JsonNode items = objectMapper.readTree(is);
            for (JsonNode node : items) {
                Category category = categories.get(node.path("catSlug").asText());
                if (category == null) {
                    continue;
                }
                Medicine med = upsertCatalogMedicine(category, node);
                ensurePrimaryImage(med);
                ensurePharmacyStockAndBatch(centralCare, med, node.path("qty").asInt(), node.path("batch").asText());
                ensurePharmacyStockAndBatch(vitalMed, med, Math.max(25, node.path("qty").asInt() / 2), "VM-" + node.path("batch").asText());
                Integer total = batchRepository.sumSellableQuantity(med.getId(), LocalDate.now());
                med.setTotalAvailableQuantity(total != null ? total : 0);
                medicineRepository.save(med);
            }
            log.info("[DEV-SEED] Synchronized {} medicines across 8 categories with images and dual-pharmacy inventory.", items.size());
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

    private void ensurePartnerPharmacyAndRiders(Pharmacy centralCare, Map<String, Category> categories) {
        String partnerPwd = (devPartnerPharmacyPassword != null && !devPartnerPharmacyPassword.isBlank())
                ? devPartnerPharmacyPassword
                : UUID.randomUUID().toString();

        User partnerUser = userRepository.findByEmailIgnoreCase("pruthibiraj568@gmail.com")
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Dr. Kavitha Nair")
                        .email("pruthibiraj568@gmail.com")
                        .phoneNumber("+919845056800")
                        .passwordHash(passwordEncoder.encode(partnerPwd))
                        .role(UserRole.PHARMACY)
                        .accountStatus(AccountStatus.ACTIVE)
                        .authProvider(AuthProvider.LOCAL)
                        .emailVerified(true)
                        .build()));

        if (devPartnerPharmacyPassword != null && !devPartnerPharmacyPassword.isBlank()
                && !passwordEncoder.matches(devPartnerPharmacyPassword, partnerUser.getPasswordHash())) {
            partnerUser.setPasswordHash(passwordEncoder.encode(devPartnerPharmacyPassword));
            userRepository.save(partnerUser);
        }

        Pharmacy vitalMed = pharmacyRepository.findByUserId(partnerUser.getId())
                .orElseGet(() -> pharmacyRepository.save(Pharmacy.builder()
                        .user(partnerUser)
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
                && pharmacyLicenseRepository.findFirstByPharmacyIdOrderByCreatedAtDesc(vitalMed.getId()).isEmpty()) {
            pharmacyLicenseRepository.save(PharmacyLicense.builder()
                    .pharmacy(vitalMed)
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
            pharmacyLicenseRepository.findFirstByPharmacyIdOrderByCreatedAtDesc(vitalMed.getId()).ifPresent(lic -> {
                if (lic.getDocumentUrl() == null || lic.getDocumentUrl().isBlank()) {
                    lic.setDocumentUrl("/api/v1/files/licenses/vitalmed-license.png");
                    pharmacyLicenseRepository.save(lic);
                }
            });
        }

        if (centralCare != null) {
            if (!pharmacyLicenseRepository.existsByLicenseNumberIgnoreCase("KA-BLR-DL-2025-0014")
                    && pharmacyLicenseRepository.findFirstByPharmacyIdOrderByCreatedAtDesc(centralCare.getId()).isEmpty()) {
                pharmacyLicenseRepository.save(PharmacyLicense.builder()
                        .pharmacy(centralCare)
                        .licenseNumber("KA-BLR-DL-2025-0014")
                        .issuingAuthority("Karnataka State Drug Control Department")
                        .pharmacistName("Dr. Ramesh Kulkarni")
                        .pharmacistRegistrationNumber("KSPC-39210")
                        .expiryDate(LocalDate.now().plusYears(3))
                        .documentUrl("/api/v1/files/licenses/central-care-license.png")
                        .verificationStatus(VerificationStatus.APPROVED)
                        .reviewedAt(Instant.now())
                        .reviewNotes("Verified Bengaluru central retail pharmacy license")
                        .build());
            } else {
                pharmacyLicenseRepository.findFirstByPharmacyIdOrderByCreatedAtDesc(centralCare.getId()).ifPresent(lic -> {
                    if (lic.getDocumentUrl() == null || lic.getDocumentUrl().isBlank()) {
                        lic.setDocumentUrl("/api/v1/files/licenses/central-care-license.png");
                        pharmacyLicenseRepository.save(lic);
                    }
                });
            }
        }

        seedZonesForAllBengaluruRegions(vitalMed);
        seedCatalogFromJson(categories, centralCare, vitalMed);

        Rider whiteFang = seedRider(
                "whitefang0568@gmail.com",
                "White Fang",
                "+919845100568",
                VehicleType.MOTORCYCLE,
                "KA-01-MX-4821",
                "Bajaj Pulsar 150",
                "KA01-20210045821",
                "XXXX-XXXX-4821",
                "/api/v1/files/rider-docs/white-fang-dl.png",
                "/api/v1/files/rider-docs/white-fang-rc.png",
                new BigDecimal("12.935200"),
                new BigDecimal("77.624500")
        );

        Rider yellowFlash = seedRider(
                "cerebro0568@gmail.com",
                "Yellow Flash",
                "+919845200568",
                VehicleType.SCOOTER,
                "KA-03-EL-7734",
                "TVS Jupiter 125",
                "KA03-20220089142",
                "XXXX-XXXX-7734",
                "/api/v1/files/rider-docs/yellow-flash-dl.png",
                "/api/v1/files/rider-docs/yellow-flash-rc.png",
                new BigDecimal("12.978400"),
                new BigDecimal("77.640800")
        );

        if (centralCare != null) {
            seedSampleOrdersAndDeliveries(centralCare, vitalMed, whiteFang, yellowFlash);
        }
    }

    private Rider seedRider(
            String email,
            String fullName,
            String phone,
            VehicleType vehicleType,
            String plateNumber,
            String vehicleModel,
            String dlNumber,
            String idDocNumber,
            String dlUrl,
            String idUrl,
            BigDecimal lat,
            BigDecimal lng) {
        String riderPwd = (devRiderPassword != null && !devRiderPassword.isBlank())
                ? devRiderPassword
                : UUID.randomUUID().toString();

        User riderUser = userRepository.findByEmailIgnoreCase(email)
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName(fullName)
                        .email(email)
                        .phoneNumber(phone)
                        .passwordHash(passwordEncoder.encode(riderPwd))
                        .role(UserRole.RIDER)
                        .accountStatus(AccountStatus.ACTIVE)
                        .authProvider(AuthProvider.LOCAL)
                        .emailVerified(true)
                        .build()));

        if (devRiderPassword != null && !devRiderPassword.isBlank()
                && !passwordEncoder.matches(devRiderPassword, riderUser.getPasswordHash())) {
            riderUser.setPasswordHash(passwordEncoder.encode(devRiderPassword));
            userRepository.save(riderUser);
        }

        Rider rider = riderRepository.findByUserId(riderUser.getId())
                .orElseGet(() -> riderRepository.save(Rider.builder()
                        .user(riderUser)
                        .phoneNumber(phone)
                        .vehicleType(vehicleType)
                        .vehicleRegistrationNumber(plateNumber)
                        .vehicleModel(vehicleModel)
                        .drivingLicenseNumber(dlNumber)
                        .identityDocumentType("VEHICLE_RC_AND_ID")
                        .identityDocumentNumber(idDocNumber)
                        .identityDocumentUrl(idUrl)
                        .drivingLicenseExpiry(LocalDate.now().plusYears(5))
                        .drivingLicenseUrl(dlUrl)
                        .serviceCity("Bengaluru")
                        .verificationStatus(VerificationStatus.APPROVED)
                        .availabilityStatus(RiderAvailabilityStatus.ONLINE)
                        .currentLatitude(lat)
                        .currentLongitude(lng)
                        .locationUpdatedAt(Instant.now())
                        .maxConcurrentDeliveries(3)
                        .baseFeePerDelivery(new BigDecimal("40.00"))
                        .build()));

        boolean riderChanged = false;
        if (rider.getDrivingLicenseUrl() == null || rider.getDrivingLicenseUrl().isBlank()) {
            rider.setDrivingLicenseUrl(dlUrl);
            riderChanged = true;
        }
        if (rider.getIdentityDocumentUrl() == null || rider.getIdentityDocumentUrl().isBlank()) {
            rider.setIdentityDocumentUrl(idUrl);
            riderChanged = true;
        }
        if (riderChanged) {
            riderRepository.save(rider);
        }

        if (riderSalaryConfigRepository.findByRiderIdOrderByEffectiveFromDescIdDesc(rider.getId()).isEmpty()) {
            riderSalaryConfigRepository.save(RiderSalaryConfig.builder()
                    .rider(rider)
                    .baseMonthlySalary(new BigDecimal("12000.00"))
                    .perDeliveryIncentive(new BigDecimal("35.00"))
                    .effectiveFrom(LocalDate.now().withDayOfMonth(1))
                    .createdAt(Instant.now())
                    .build());
        }

        seedRiderZones(rider, "Central Bengaluru", List.of("560001", "560002", "560008", "560025"), 1);
        seedRiderZones(rider, "South Bengaluru", List.of("560029", "560034", "560041", "560076", "560078"), 2);
        seedRiderZones(rider, "East Bengaluru", List.of("560037", "560038", "560048", "560066"), 3);
        seedRiderZones(rider, "Outer East", List.of("560035", "560093", "560102", "560103"), 4);
        seedRiderZones(rider, "North Bengaluru", List.of("560024", "560043", "560063", "560064"), 5);
        seedRiderZones(rider, "West Bengaluru", List.of("560003", "560010", "560022", "560040"), 6);
        return rider;
    }

    private void seedSampleOrdersAndDeliveries(
            Pharmacy centralCare,
            Pharmacy vitalMed,
            Rider whiteFang,
            Rider yellowFlash) {
        String customerPwd = (devCustomerPassword != null && !devCustomerPassword.isBlank())
                ? devCustomerPassword
                : UUID.randomUUID().toString();

        User customer = userRepository.findAll().stream()
                .filter(u -> u.getRole() == UserRole.CUSTOMER
                        && u.getEmail() != null
                        && !u.getEmail().startsWith("smoke-"))
                .findFirst()
                .orElseGet(() -> userRepository.save(User.builder()
                        .fullName("Arjun Mehta")
                        .email("arjun.mehta@medexa.local")
                        .phoneNumber("+919845099881")
                        .passwordHash(passwordEncoder.encode(customerPwd))
                        .role(UserRole.CUSTOMER)
                        .accountStatus(AccountStatus.ACTIVE)
                        .authProvider(AuthProvider.LOCAL)
                        .emailVerified(true)
                        .build()));

        CustomerAddress address = customerAddressRepository.findByCustomerIdAndDefaultAddressTrue(customer.getId())
                .orElseGet(() -> customerAddressRepository.save(CustomerAddress.builder()
                        .customer(customer)
                        .label("Home")
                        .recipientName(customer.getFullName())
                        .recipientPhone(customer.getPhoneNumber() != null ? customer.getPhoneNumber() : "+919845099881")
                        .addressLine1("42, 12th Cross, BTM 2nd Stage")
                        .landmark("Near Udupi Garden Park")
                        .city("Bengaluru")
                        .state("Karnataka")
                        .postalCode("560029")
                        .defaultAddress(true)
                        .latitude(new BigDecimal("12.915400"))
                        .longitude(new BigDecimal("77.611200"))
                        .build()));

        // Ensure any earlier dev-seeded orders are linked to this real customer
        for (int seq = 1001; seq <= 1006; seq++) {
            checkoutSessionRepository.findByCheckoutReference("DEV-CHK-" + seq).ifPresent(cs -> {
                if (!cs.getCustomer().getId().equals(customer.getId())) {
                    cs.setCustomer(customer);
                    cs.setAddress(address);
                    cs.setDeliveryRecipientName(customer.getFullName());
                    checkoutSessionRepository.save(cs);
                    for (Order ord : orderRepository.findByCheckoutSessionIdOrderByIdAsc(cs.getId())) {
                        ord.setCustomer(customer);
                        ord.setAddress(address);
                        ord.setShippingRecipientName(customer.getFullName());
                        orderRepository.save(ord);
                        deliveryRepository.findByOrderId(ord.getId()).ifPresent(del -> {
                            del.setCustomer(customer);
                            del.setRecipientConfirmedName(customer.getFullName());
                            deliveryRepository.save(del);
                        });
                    }
                }
            });
            paymentRepository.findByPaymentReference("DEV-PAY-" + seq).ifPresent(pay -> {
                if (!pay.getCustomer().getId().equals(customer.getId())) {
                    pay.setCustomer(customer);
                    paymentRepository.save(pay);
                }
            });
        }

        if (checkoutSessionRepository.findByCheckoutReference("DEV-CHK-1001").isPresent()) {
            return;
        }

        createPaidDeliveredOrder(1001, customer, address, centralCare, whiteFang, "dolo-650-sample", 3, "560029", 6);
        createPaidDeliveredOrder(1002, customer, address, centralCare, whiteFang, "crocin-advance-500-sample", 4, "560034", 5);
        createPaidDeliveredOrder(1003, customer, address, centralCare, yellowFlash, "shelcal-500-sample", 2, "560038", 4);

        createPaidDeliveredOrder(1004, customer, address, vitalMed, whiteFang, "allegra-120-sample", 2, "560029", 3);
        createPaidDeliveredOrder(1005, customer, address, vitalMed, yellowFlash, "digene-gel-sample", 2, "560001", 2);
        createPaidDeliveredOrder(1006, customer, address, vitalMed, yellowFlash, "betadine-ointment-sample", 3, "560076", 1);

        log.info("[DEV-SEED] Seeded 6 paid orders (3 per pharmacy) and 6 completed deliveries (3 per rider) for customer {}",
                customer.getEmail());
    }

    private void createPaidDeliveredOrder(
            int seq,
            User customer,
            CustomerAddress address,
            Pharmacy pharmacy,
            Rider rider,
            String medicineSlug,
            int quantity,
            String dropPin,
            int daysAgo) {
        String chkRef = "DEV-CHK-" + seq;
        if (checkoutSessionRepository.findByCheckoutReference(chkRef).isPresent()) {
            return;
        }
        Medicine med = medicineRepository.findBySlug(medicineSlug).orElse(null);
        if (med == null) {
            return;
        }

        Instant orderedAt = Instant.now().minus(daysAgo, ChronoUnit.DAYS);
        BigDecimal unitPrice = med.getSellingPrice();
        BigDecimal subtotal = unitPrice.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal deliveryFee = new BigDecimal("35.00");
        BigDecimal tax = subtotal.multiply(new BigDecimal("0.05")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal grandTotal = subtotal.add(deliveryFee).add(tax).setScale(2, RoundingMode.HALF_UP);
        BigDecimal commission = grandTotal.multiply(new BigDecimal("0.10")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal payoutAmt = grandTotal.subtract(commission).setScale(2, RoundingMode.HALF_UP);

        CheckoutSession session = checkoutSessionRepository.save(CheckoutSession.builder()
                .checkoutReference(chkRef)
                .customer(customer)
                .address(address)
                .deliveryRecipientName(address.getRecipientName())
                .deliveryPhone(address.getRecipientPhone())
                .deliveryAddressLine1(address.getAddressLine1())
                .deliveryCity(address.getCity())
                .deliveryState(address.getState())
                .deliveryPostalCode(dropPin)
                .status(CheckoutStatus.PAID)
                .itemsSubtotal(subtotal)
                .deliveryFeeTotal(deliveryFee)
                .taxAmount(tax)
                .grandTotal(grandTotal)
                .razorpayOrderId("order_dev_" + seq)
                .paymentReference("DEV-PAY-" + seq)
                .idempotencyKey("dev-idem-" + seq)
                .expiresAt(orderedAt.plus(15, ChronoUnit.MINUTES))
                .paidAt(orderedAt.plus(1, ChronoUnit.MINUTES))
                .build());

        paymentRepository.save(Payment.builder()
                .paymentReference("DEV-PAY-" + seq)
                .checkoutSession(session)
                .customer(customer)
                .gatewayOrderId("order_dev_" + seq)
                .gatewayPaymentId("pay_dev_" + seq)
                .gatewaySignature("dev_verified_sig_" + seq)
                .amount(grandTotal)
                .status(PaymentStatus.CAPTURED)
                .verificationMethod("SIGNATURE")
                .lastGatewayStatus("captured")
                .idempotencyKey("dev-pay-idem-" + seq)
                .authorizedAt(orderedAt.plus(45, ChronoUnit.SECONDS))
                .capturedAt(orderedAt.plus(1, ChronoUnit.MINUTES))
                .build());

        Order order = orderRepository.save(Order.builder()
                .orderNumber("ORD-DEV-" + seq)
                .checkoutSession(session)
                .customer(customer)
                .pharmacy(pharmacy)
                .address(address)
                .shippingRecipientName(address.getRecipientName())
                .shippingPhone(address.getRecipientPhone())
                .shippingAddress(address.getAddressLine1() + ", " + address.getCity())
                .shippingCity(address.getCity())
                .shippingState(address.getState())
                .shippingPostalCode(dropPin)
                .status(OrderStatus.DELIVERED)
                .paymentStatus(OrderPaymentStatus.PAID)
                .itemsSubtotal(subtotal)
                .deliveryFee(deliveryFee)
                .taxAmount(tax)
                .grandTotal(grandTotal)
                .platformCommissionAmount(commission)
                .pharmacyPayoutAmount(payoutAmt)
                .deliveryAssignmentStatus(DeliveryAssignmentStatus.DELIVERED)
                .deliveryEtaMinutes(35)
                .requiresPrescription(false)
                .allPrescriptionsVerified(true)
                .placedAt(orderedAt)
                .acceptedAt(orderedAt.plus(5, ChronoUnit.MINUTES))
                .preparedAt(orderedAt.plus(12, ChronoUnit.MINUTES))
                .readyAt(orderedAt.plus(15, ChronoUnit.MINUTES))
                .build());

        orderItemRepository.save(OrderItem.builder()
                .order(order)
                .medicine(med)
                .medicineName(med.getName())
                .medicineSlug(med.getSlug())
                .brand(med.getBrand())
                .packSize(med.getPackSize())
                .classificationCode(med.getClassificationCode() != null ? med.getClassificationCode() : "OTC")
                .prescriptionRequired(false)
                .quantity(quantity)
                .mrpPrice(med.getMrpPrice())
                .unitPrice(unitPrice)
                .lineSubtotal(subtotal)
                .taxAmount(tax)
                .build());

        Instant deliveredAt = orderedAt.plus(42, ChronoUnit.MINUTES);
        BigDecimal baseFee = new BigDecimal("40.00");
        BigDecimal distanceBonus = new BigDecimal("10.00");
        BigDecimal totalRiderEarn = baseFee.add(distanceBonus);

        Delivery delivery = deliveryRepository.save(Delivery.builder()
                .deliveryReference("DEL-DEV-" + seq)
                .order(order)
                .pharmacy(pharmacy)
                .customer(customer)
                .assignedRider(rider)
                .status(DeliveryStatus.DELIVERED)
                .pickupPostalCode(pharmacy.getPostalCode())
                .dropPostalCode(dropPin)
                .distanceKm(new BigDecimal("4.20"))
                .assignmentAttempts(1)
                .assignedAt(orderedAt.plus(16, ChronoUnit.MINUTES))
                .acceptedAt(orderedAt.plus(18, ChronoUnit.MINUTES))
                .pickedUpAt(orderedAt.plus(26, ChronoUnit.MINUTES))
                .outForDeliveryAt(orderedAt.plus(28, ChronoUnit.MINUTES))
                .deliveredAt(deliveredAt)
                .otpVerifiedAt(deliveredAt)
                .proofType(ProofType.OTP_VERIFIED)
                .recipientConfirmedName(address.getRecipientName())
                .riderEarningAmount(totalRiderEarn)
                .build());

        riderEarningRepository.save(RiderEarning.builder()
                .earningReference("ERN-DEV-" + seq)
                .rider(rider)
                .delivery(delivery)
                .order(order)
                .baseFee(baseFee)
                .distanceBonus(distanceBonus)
                .incentiveAmount(new BigDecimal("35.00"))
                .totalEarning(totalRiderEarn.add(new BigDecimal("35.00")))
                .status(EarningStatus.ACCRUED)
                .earnedAt(deliveredAt)
                .createdAt(deliveredAt)
                .build());
    }

    private void seedRiderZones(Rider rider, String zoneName, List<String> postalCodes, int priority) {
        for (String pin : postalCodes) {
            if (riderZoneRepository.existsByRiderIdAndPostalCodeIgnoreCase(rider.getId(), pin)) {
                continue;
            }
            riderZoneRepository.save(RiderDeliveryZone.builder()
                    .rider(rider)
                    .zoneName(zoneName)
                    .city("Bengaluru")
                    .postalCode(pin)
                    .priorityOrder(priority)
                    .active(true)
                    .build());
        }
    }
}
