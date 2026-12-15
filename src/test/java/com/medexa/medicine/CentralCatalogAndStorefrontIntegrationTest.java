package com.medexa.medicine;

import com.medexa.cart.CartItemRepository;
import com.medexa.category.CategoryRepository;
import com.medexa.inventory.PharmacyInventoryRepository;
import com.medexa.pharmacy.PharmacyRepository;
import com.medexa.user.User;
import com.medexa.user.UserRepository;
import com.medexa.user.UserRole;
import com.medexa.wishlist.WishlistItemRepository;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CentralCatalogAndStorefrontIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PharmacyRepository pharmacyRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private MedicineRepository medicineRepository;

    @Autowired
    private PharmacyInventoryRepository pharmacyInventoryRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private WishlistItemRepository wishlistItemRepository;

    @BeforeEach
    @AfterEach
    void cleanup() {
        wishlistItemRepository.deleteAll();
        cartItemRepository.deleteAll();
        pharmacyInventoryRepository.deleteAll();
        medicineRepository.deleteAll();
        categoryRepository.deleteAll();
        pharmacyRepository.deleteAll();
        userRepository.findAll().stream()
                .filter(u -> u.getRole() != UserRole.ADMIN)
                .forEach(u -> userRepository.deleteById(u.getId()));
    }

    @Test
    void centralCatalogAdminCsvImportPharmacyInventoryAndPublicStorefrontCartFlow() throws Exception {
        String adminToken = signInAdmin();

        // 1. Admin creates category
        MvcResult catRes = mockMvc.perform(post("/api/v1/admin/categories")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Fever & Pain Relief",
                                  "description": "Analgesics and antipyretics"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        Long categoryId = extractLong(catRes.getResponse().getContentAsString(), "\"id\":");

        // 2. Admin creates central catalog medicine (pharmacy = null)
        MvcResult medRes = mockMvc.perform(post("/api/v1/admin/medicines")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "name": "Dolo 650 Tablet",
                                  "genericName": "Paracetamol",
                                  "strength": "650 mg",
                                  "brand": "Micro Labs",
                                  "manufacturer": "Micro Labs Ltd",
                                  "composition": "Paracetamol IP 650 mg",
                                  "dosageForm": "Tablet",
                                  "packSize": "15 tablets",
                                  "prescriptionRequired": false,
                                  "scheduleClass": "OTC",
                                  "mrpPrice": 34.00,
                                  "sellingPrice": 30.00,
                                  "lowStockThreshold": 10,
                                  "description": "Relief from fever and mild pain"
                                }
                                """.formatted(categoryId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.genericName").value("Paracetamol"))
                .andExpect(jsonPath("$.data.strength").value("650 mg"))
                .andExpect(jsonPath("$.data.approvalStatus").value("APPROVED"))
                .andReturn();
        Long medicineId = extractLong(medRes.getResponse().getContentAsString(), "\"id\":");

        // 3. Admin updates central catalog medicine
        mockMvc.perform(put("/api/v1/admin/medicines/" + medicineId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "name": "Dolo 650 Tablet",
                                  "genericName": "Paracetamol",
                                  "strength": "650 mg",
                                  "brand": "Micro Labs",
                                  "manufacturer": "Micro Labs Ltd",
                                  "composition": "Paracetamol IP 650 mg",
                                  "dosageForm": "Tablet",
                                  "packSize": "15 tablets",
                                  "prescriptionRequired": false,
                                  "scheduleClass": "OTC",
                                  "mrpPrice": 35.00,
                                  "sellingPrice": 31.00,
                                  "lowStockThreshold": 15,
                                  "description": "Updated fever and pain relief"
                                }
                                """.formatted(categoryId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.mrpPrice").value(35.00));

        // 4. Admin CSV bulk import (1 valid new row + 1 duplicate row)
        String csv = """
                name,genericName,brand,strength,categorySlug,manufacturer,composition,dosageForm,packSize,mrpPrice,sellingPrice,prescriptionRequired,description
                Pan-D Capsule,Pantoprazole + Domperidone,Alkem,40 mg + 30 mg,Fever & Pain Relief,Alkem Laboratories,Pantoprazole 40mg + Domperidone 30mg,Capsule,15 capsules,210.00,189.00,true,Acidity relief
                Dolo 650 Tablet,Paracetamol,Micro Labs,650 mg,Fever & Pain Relief,Micro Labs Ltd,Paracetamol IP 650 mg,Tablet,15 tablets,35.00,31.00,false,Duplicate row
                """;
        MockMultipartFile csvFile = new MockMultipartFile(
                "file", "medicines.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/v1/admin/medicines/import")
                        .file(csvFile)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRows").value(2))
                .andExpect(jsonPath("$.data.importedCount").value(1))
                .andExpect(jsonPath("$.data.skippedDuplicatesCount").value(1));

        // 5. Register & approve pharmacy
        Long pharmacyId = registerPharmacy("central-pharm@medexa-test.in", "Central Wellness Pharmacy", "KA-CENTRAL-01");
        activateEmail("central-pharm@medexa-test.in");
        approvePharmacy(adminToken, pharmacyId);
        String pharmacyToken = signIn("central-pharm@medexa-test.in", "StrongPass#123");

        // 6. Pharmacy searches central catalog
        mockMvc.perform(get("/api/v1/pharmacy/medicines/catalog")
                        .param("q", "Dolo")
                        .header("Authorization", "Bearer " + pharmacyToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("Dolo 650 Tablet"));

        // 7. Pharmacy adds central medicine inventory + initial batch
        MvcResult invRes = mockMvc.perform(post("/api/v1/pharmacy/inventory")
                        .header("Authorization", "Bearer " + pharmacyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "medicineId": %d,
                                  "sellingPrice": 29.50,
                                  "mrpPrice": 35.00,
                                  "minimumStock": 10,
                                  "active": true,
                                  "batchNumber": "DOLO-B101",
                                  "manufacturingDate": "%s",
                                  "expiryDate": "%s",
                                  "initialQuantity": 60,
                                  "purchasePrice": 18.00
                                }
                                """.formatted(medicineId, LocalDate.now().minusMonths(1), LocalDate.now().plusMonths(18))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.availableQuantity").value(60))
                .andExpect(jsonPath("$.data.sellingPrice").value(29.50))
                .andReturn();
        Long inventoryId = extractLong(invRes.getResponse().getContentAsString(), "\"id\":");

        // 8. Pharmacy updates inventory price/minimumStock
        mockMvc.perform(put("/api/v1/pharmacy/inventory/" + inventoryId)
                        .header("Authorization", "Bearer " + pharmacyToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sellingPrice": 28.50,
                                  "mrpPrice": 35.00,
                                  "minimumStock": 12,
                                  "active": true
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sellingPrice").value(28.50));

        // 9. Admin inspects pharmacy inventory
        mockMvc.perform(get("/api/v1/admin/medicines/inventory")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].pharmacyName").value("Central Wellness Pharmacy"));

        // 10. Public storefront lists central medicine with brand filter & pharmacyOffers
        mockMvc.perform(get("/api/v1/public/medicines")
                        .param("brand", "Micro Labs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("Dolo 650 Tablet"))
                .andExpect(jsonPath("$.data[0].availableQuantity").value(60));

        mockMvc.perform(get("/api/v1/public/medicines/brands"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0]").value("Micro Labs"));

        MvcResult listRes = mockMvc.perform(get("/api/v1/public/medicines"))
                .andExpect(status().isOk())
                .andReturn();
        String slug = extractString(listRes.getResponse().getContentAsString(), "\"slug\":\"", "\"");

        mockMvc.perform(get("/api/v1/public/medicines/" + slug))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pharmacyOffers[0].pharmacyName").value("Central Wellness Pharmacy"))
                .andExpect(jsonPath("$.data.pharmacyOffers[0].sellingPrice").value(28.50));

        // 11. Customer adds central medicine to cart (CartService resolves dispensing pharmacy)
        String customerToken = registerAndSignInCustomer("central-buyer@medexa-test.in");
        mockMvc.perform(post("/api/v1/customer/cart/items")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "medicineId": %d,
                                  "quantity": 2
                                }
                                """.formatted(medicineId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pharmacyGroups[0].items[0].medicineName").value("Dolo 650 Tablet"))
                .andExpect(jsonPath("$.data.pharmacyGroups[0].items[0].quantity").value(2));

        // 12. Customer wishlists central medicine & Admin fetches inventory report (null pharmacy safe)
        mockMvc.perform(post("/api/v1/customer/wishlist/" + medicineId)
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.medicine.name").value("Dolo 650 Tablet"));

        mockMvc.perform(get("/api/v1/customer/wishlist")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].medicine.id").value(medicineId));

        mockMvc.perform(get("/api/v1/admin/reports/inventory")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].pharmacyName").value("Central Catalog"));
    }

    private String signInAdmin() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "omp27614@gmail.com",
                                  "password": "TestAdminPassword#2026"
                                }
                                """))
                .andExpect(status().isOk())
                .andReturn();
        return extractString(result.getResponse().getContentAsString(), "\"accessToken\":\"", "\"");
    }

    private String signIn(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "%s",
                                  "password": "%s"
                                }
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return extractString(result.getResponse().getContentAsString(), "\"accessToken\":\"", "\"");
    }

    private String registerAndSignInCustomer(String email) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register/customer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Central Buyer",
                                  "email": "%s",
                                  "phoneNumber": "+919811223344",
                                  "password": "StrongPass#123"
                                }
                                """.formatted(email)))
                .andExpect(status().isCreated());
        activateEmail(email);
        return signIn(email, "StrongPass#123");
    }

    private Long registerPharmacy(String email, String pharmacyName, String licenseNumber) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register/pharmacy")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Owner %s",
                                  "email": "%s",
                                  "phoneNumber": "+919800112233",
                                  "password": "StrongPass#123",
                                  "pharmacyName": "%s",
                                  "addressLine": "100 Main Street",
                                  "city": "Bengaluru",
                                  "state": "Karnataka",
                                  "postalCode": "560038",
                                  "licenseNumber": "%s",
                                  "issuingAuthority": "State Drug Authority",
                                  "pharmacistName": "Dr. Pharmacist",
                                  "pharmacistRegistrationNumber": "REG-%s",
                                  "licenseExpiryDate": "%s"
                                }
                                """.formatted(pharmacyName, email, pharmacyName, licenseNumber, licenseNumber,
                                LocalDate.now().plusYears(2))))
                .andExpect(status().isCreated());
        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        return pharmacyRepository.findByUserId(user.getId()).orElseThrow().getId();
    }

    private void activateEmail(String email) {
        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        user.setEmailVerified(true);
        userRepository.save(user);
    }

    private void approvePharmacy(String adminToken, Long pharmacyId) throws Exception {
        mockMvc.perform(post("/api/v1/admin/pharmacies/" + pharmacyId + "/verify")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "approved": true,
                                  "notes": "Verified drug license"
                                }
                                """))
                .andExpect(status().isOk());
    }

    private String extractString(String json, String prefix, String suffix) {
        int start = json.indexOf(prefix);
        assertThat(start).isGreaterThanOrEqualTo(0);
        start += prefix.length();
        int end = json.indexOf(suffix, start);
        return json.substring(start, end);
    }

    private Long extractLong(String json, String prefix) {
        int start = json.indexOf(prefix);
        assertThat(start).isGreaterThanOrEqualTo(0);
        start += prefix.length();
        int end = start;
        while (end < json.length() && Character.isDigit(json.charAt(end))) {
            end++;
        }
        return Long.parseLong(json.substring(start, end));
    }
}
