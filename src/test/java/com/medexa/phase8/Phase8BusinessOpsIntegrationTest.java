package com.medexa.phase8;

import com.medexa.address.CustomerAddressRepository;
import com.medexa.cart.CartItemRepository;
import com.medexa.category.CategoryRepository;
import com.medexa.checkout.CheckoutSessionRepository;
import com.medexa.checkout.CouponRepository;
import com.medexa.checkout.CouponUsageRepository;
import com.medexa.checkout.service.RazorpaySignatureUtils;
import com.medexa.common.audit.AuditLogRepository;
import com.medexa.customer.CustomerProfileRepository;
import com.medexa.customer.RecentlyViewedMedicineRepository;
import com.medexa.delivery.Delivery;
import com.medexa.delivery.DeliveryAssignmentAttemptRepository;
import com.medexa.delivery.DeliveryEventRepository;
import com.medexa.delivery.DeliveryRepository;
import com.medexa.inventory.PharmacyInventoryRepository;
import com.medexa.invoice.InvoiceRepository;
import com.medexa.medicine.MedicineRepository;
import com.medexa.notification.NotificationRepository;
import com.medexa.order.OrderItemRepository;
import com.medexa.order.OrderRepository;
import com.medexa.order.OrderStatus;
import com.medexa.order.OrderStatusHistoryRepository;
import com.medexa.payment.PaymentEventRepository;
import com.medexa.payment.PaymentRepository;
import com.medexa.payment.RazorpayWebhookEventRepository;
import com.medexa.payout.PharmacyPayoutRepository;
import com.medexa.pharmacy.Pharmacy;
import com.medexa.pharmacy.PharmacyRepository;
import com.medexa.prescription.PrescriptionOrderLinkRepository;
import com.medexa.prescription.PrescriptionRepository;
import com.medexa.refund.RefundRecordRepository;
import com.medexa.review.ReviewRepository;
import com.medexa.rider.EarningStatus;
import com.medexa.rider.RiderDeliveryZoneRepository;
import com.medexa.rider.RiderEarning;
import com.medexa.rider.RiderEarningRepository;
import com.medexa.rider.RiderMonthlyStatementRepository;
import com.medexa.rider.RiderRepository;
import com.medexa.rider.RiderSalaryConfigRepository;
import com.medexa.user.AccountStatus;
import com.medexa.user.User;
import com.medexa.user.UserRepository;
import com.medexa.user.UserRole;
import com.medexa.wishlist.WishlistItemRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class Phase8BusinessOpsIntegrationTest {

    private static final Set<String> SEEDED_COUPONS = Set.of("WELCOME10", "MEDEXA50");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AuditLogRepository auditLogRepository;

    @Autowired
    private NotificationRepository notificationRepository;

    @Autowired
    private ReviewRepository reviewRepository;

    @Autowired
    private PharmacyPayoutRepository pharmacyPayoutRepository;

    @Autowired
    private RiderMonthlyStatementRepository riderMonthlyStatementRepository;

    @Autowired
    private RiderSalaryConfigRepository riderSalaryConfigRepository;

    @Autowired
    private CouponUsageRepository couponUsageRepository;

    @Autowired
    private CouponRepository couponRepository;

    @Autowired
    private RiderEarningRepository riderEarningRepository;

    @Autowired
    private DeliveryEventRepository deliveryEventRepository;

    @Autowired
    private DeliveryAssignmentAttemptRepository attemptRepository;

    @Autowired
    private DeliveryRepository deliveryRepository;

    @Autowired
    private InvoiceRepository invoiceRepository;

    @Autowired
    private RefundRecordRepository refundRecordRepository;

    @Autowired
    private RazorpayWebhookEventRepository webhookEventRepository;

    @Autowired
    private PaymentEventRepository paymentEventRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private OrderStatusHistoryRepository orderStatusHistoryRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private CheckoutSessionRepository checkoutSessionRepository;

    @Autowired
    private CartItemRepository cartItemRepository;

    @Autowired
    private WishlistItemRepository wishlistItemRepository;

    @Autowired
    private RecentlyViewedMedicineRepository recentlyViewedRepository;

    @Autowired
    private PrescriptionOrderLinkRepository prescriptionOrderLinkRepository;

    @Autowired
    private PrescriptionRepository prescriptionRepository;

    @Autowired
    private CustomerAddressRepository addressRepository;

    @Autowired
    private CustomerProfileRepository customerProfileRepository;

    @Autowired
    private MedicineRepository medicineRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private PharmacyRepository pharmacyRepository;

    @Autowired
    private RiderDeliveryZoneRepository riderZoneRepository;

    @Autowired
    private RiderRepository riderRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PharmacyInventoryRepository pharmacyInventoryRepository;

    @Value("${app.razorpay.key-secret}")
    private String razorpayKeySecret;

    @BeforeEach
    @AfterEach
    void cleanup() {
        auditLogRepository.deleteAll();
        notificationRepository.deleteAll();
        reviewRepository.deleteAll();
        pharmacyPayoutRepository.deleteAll();
        riderMonthlyStatementRepository.deleteAll();
        riderSalaryConfigRepository.deleteAll();
        couponUsageRepository.deleteAll();
        couponRepository.findAll().stream()
                .filter(c -> !SEEDED_COUPONS.contains(c.getCode()))
                .forEach(c -> couponRepository.deleteById(c.getId()));
        riderEarningRepository.deleteAll();
        deliveryEventRepository.deleteAll();
        attemptRepository.deleteAll();
        deliveryRepository.deleteAll();
        invoiceRepository.deleteAll();
        refundRecordRepository.deleteAll();
        webhookEventRepository.deleteAll();
        paymentEventRepository.deleteAll();
        paymentRepository.deleteAll();
        orderStatusHistoryRepository.deleteAll();
        orderItemRepository.deleteAll();
        orderRepository.deleteAll();
        checkoutSessionRepository.deleteAll();
        cartItemRepository.deleteAll();
        wishlistItemRepository.deleteAll();
        recentlyViewedRepository.deleteAll();
        prescriptionOrderLinkRepository.deleteAll();
        prescriptionRepository.deleteAll();
        addressRepository.deleteAll();
        customerProfileRepository.deleteAll();
        pharmacyInventoryRepository.deleteAll();
        medicineRepository.deleteAll();
        categoryRepository.deleteAll();
        pharmacyRepository.deleteAll();
        riderZoneRepository.deleteAll();
        riderRepository.deleteAll();
        userRepository.findAll().stream()
                .filter(u -> u.getRole() != UserRole.ADMIN)
                .forEach(u -> userRepository.deleteById(u.getId()));
    }

    @Test
    void fullPhase8BusinessOperationsWorkflowAndSecurityChecks() throws Exception {
        String adminToken = signInAdmin();

        // 0. Unauthenticated notifications blocked (401)
        mockMvc.perform(get("/api/v1/notifications"))
                .andExpect(status().isUnauthorized());

        // Setup catalog, pharmacy, rider, and customers
        MvcResult catRes = mockMvc.perform(post("/api/v1/admin/categories")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Phase8 Wellness\",\"description\":\"General wellness care\",\"displayOrder\":1}"))
                .andExpect(status().isCreated())
                .andReturn();
        Long categoryId = extractLong(catRes.getResponse().getContentAsString(), "\"id\":");

        Long pharmacyId = registerAndApprovePharmacy(adminToken, "p8pharma@medexa-test.in", "Medexa Prime Pharmacy", "LIC-P8-101");
        Pharmacy pharmacy = pharmacyRepository.findById(pharmacyId).orElseThrow();
        pharmacy.setLatitude(new BigDecimal("12.971600"));
        pharmacy.setLongitude(new BigDecimal("77.594600"));
        pharmacyRepository.save(pharmacy);
        String pharmaToken = signInUser("p8pharma@medexa-test.in", "StrongPass#123");
        addDeliveryZone(pharmaToken, "MG Road Hub", "560001", "30.00");

        Long medId = createAndApproveMedicine(
                adminToken, pharmaToken, categoryId, "P8 Vitamin D3", "OTC", false, "300.00", "BATCH-P8-EXP", 20
        );

        Long riderId = registerAndApproveRider(
                adminToken, "p8rider@medexa-test.in", "Karthik Rider", "KA01P8001", "DL-P8-001",
                "12.974000", "77.596000", "560001"
        );
        String riderToken = signInUser("p8rider@medexa-test.in", "StrongPass#123");
        mockMvc.perform(patch("/api/v1/rider/availability")
                        .header("Authorization", "Bearer " + riderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"availabilityStatus\":\"ONLINE\",\"currentLatitude\":12.974000,\"currentLongitude\":77.596000}"))
                .andExpect(status().isOk());

        registerAndActivateCustomer("p8buyer1@medexa-test.in", "Ananya Rao");
        registerAndActivateCustomer("p8buyer2@medexa-test.in", "Vikram Desai");
        String buyer1Token = signInUser("p8buyer1@medexa-test.in", "StrongPass#123");
        String buyer2Token = signInUser("p8buyer2@medexa-test.in", "StrongPass#123");
        Long buyer1AddressId = addCustomerAddress(buyer1Token, "560001");
        Long buyer2AddressId = addCustomerAddress(buyer2Token, "560001");

        // Role-based access guards for new endpoints
        mockMvc.perform(get("/api/v1/admin/dashboard/stats")
                        .header("Authorization", "Bearer " + buyer1Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/payouts")
                        .header("Authorization", "Bearer " + pharmaToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/pharmacy/payouts")
                        .header("Authorization", "Bearer " + buyer1Token))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/rider/salary/config")
                        .header("Authorization", "Bearer " + pharmaToken))
                .andExpect(status().isForbidden());

        // 1. Admin Coupon CRUD + Per-Customer Usage Limit Enforcement
        Instant validFrom = Instant.now().minusSeconds(3600);
        Instant validUntil = Instant.now().plusSeconds(86400 * 30L);

        MvcResult createCouponRes = mockMvc.perform(post("/api/v1/admin/coupons")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "P8ONCE",
                                  "description": "Flat 40 off once per customer",
                                  "discountType": "FLAT",
                                  "discountValue": 40.00,
                                  "minOrderAmount": 200.00,
                                  "maxDiscountAmount": 40.00,
                                  "validFrom": "%s",
                                  "validUntil": "%s",
                                  "usageLimit": 10,
                                  "maxUsesPerCustomer": 1,
                                  "active": true
                                }
                                """.formatted(validFrom, validUntil)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value("P8ONCE"))
                .andExpect(jsonPath("$.data.maxUsesPerCustomer").value(1))
                .andReturn();
        Long couponId = extractLong(createCouponRes.getResponse().getContentAsString(), "\"id\":");

        mockMvc.perform(get("/api/v1/admin/coupons")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(put("/api/v1/admin/coupons/" + couponId)
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"Flat 40 off updated\",\"maxUsesPerCustomer\":1}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.description").value("Flat 40 off updated"));

        // Temporary coupon delete check
        MvcResult tempCouponRes = mockMvc.perform(post("/api/v1/admin/coupons")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "P8TEMP",
                                  "description": "Temporary coupon",
                                  "discountType": "FLAT",
                                  "discountValue": 10.00,
                                  "minOrderAmount": 50.00,
                                  "validFrom": "%s",
                                  "validUntil": "%s",
                                  "active": true
                                }
                                """.formatted(validFrom, validUntil)))
                .andExpect(status().isCreated())
                .andReturn();
        Long tempCouponId = extractLong(tempCouponRes.getResponse().getContentAsString(), "\"id\":");
        mockMvc.perform(delete("/api/v1/admin/coupons/" + tempCouponId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/admin/coupons/" + tempCouponId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNotFound());

        // Buyer 1 first checkout uses P8ONCE
        mockMvc.perform(post("/api/v1/customer/cart/items")
                        .header("Authorization", "Bearer " + buyer1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"medicineId\":" + medId + ",\"quantity\":2}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/customer/checkout/preview")
                        .header("Authorization", "Bearer " + buyer1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + buyer1AddressId + ",\"couponCode\":\"P8ONCE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.couponApplied").value(true))
                .andExpect(jsonPath("$.data.discountAmount").value(40.0));

        MvcResult sessRes = mockMvc.perform(post("/api/v1/customer/checkout/sessions")
                        .header("Authorization", "Bearer " + buyer1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + buyer1AddressId + ",\"couponCode\":\"P8ONCE\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String sessJson = sessRes.getResponse().getContentAsString();
        String checkoutRef = extractString(sessJson, "\"checkoutReference\":\"", "\"");
        String rzpOrderId = extractString(sessJson, "\"razorpayOrderId\":\"", "\"");
        Long orderId = extractLong(sessJson.substring(sessJson.indexOf("\"orders\":")), "\"id\":");

        String sig = RazorpaySignatureUtils.signPayload(rzpOrderId + "|pay_p8_001", razorpayKeySecret);
        mockMvc.perform(post("/api/v1/customer/checkout/sessions/" + checkoutRef + "/confirm-payment")
                        .header("Authorization", "Bearer " + buyer1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"razorpayOrderId":"%s","razorpayPaymentId":"pay_p8_001","razorpaySignature":"%s"}
                                """.formatted(rzpOrderId, sig)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"));

        User buyer1User = userRepository.findByEmailIgnoreCase("p8buyer1@medexa-test.in").orElseThrow();
        assertThat(couponUsageRepository.countByCouponIdAndCustomerId(couponId, buyer1User.getId())).isEqualTo(1L);

        // Buyer 1 second checkout attempt with P8ONCE blocked by per-customer limit
        mockMvc.perform(post("/api/v1/customer/cart/items")
                        .header("Authorization", "Bearer " + buyer1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"medicineId\":" + medId + ",\"quantity\":1}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/customer/checkout/preview")
                        .header("Authorization", "Bearer " + buyer1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + buyer1AddressId + ",\"couponCode\":\"P8ONCE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.couponApplied").value(false));

        mockMvc.perform(post("/api/v1/customer/checkout/sessions")
                        .header("Authorization", "Bearer " + buyer1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + buyer1AddressId + ",\"couponCode\":\"P8ONCE\"}"))
                .andExpect(status().isUnprocessableEntity());

        // Buyer 2 can still apply P8ONCE (limit is per customer)
        mockMvc.perform(post("/api/v1/customer/cart/items")
                        .header("Authorization", "Bearer " + buyer2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"medicineId\":" + medId + ",\"quantity\":1}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/customer/checkout/preview")
                        .header("Authorization", "Bearer " + buyer2Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"addressId\":" + buyer2AddressId + ",\"couponCode\":\"P8ONCE\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.couponApplied").value(true))
                .andExpect(jsonPath("$.data.discountAmount").value(40.0));

        // 2. Review before delivery rejected (422), then complete delivery and submit review
        mockMvc.perform(post("/api/v1/customer/reviews")
                        .header("Authorization", "Bearer " + buyer1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":%d,"rating":5,"title":"Fast prep","comment":"Trying early"}
                                """.formatted(orderId)))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(post("/api/v1/pharmacy/orders/" + orderId + "/decision")
                        .header("Authorization", "Bearer " + pharmaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accepted\":true}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/pharmacy/orders/" + orderId + "/status")
                        .header("Authorization", "Bearer " + pharmaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"READY_FOR_PICKUP\",\"notes\":\"Packed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("RIDER_ASSIGNED"));

        Delivery delivery = deliveryRepository.findByOrderId(orderId).orElseThrow();

        mockMvc.perform(post("/api/v1/rider/deliveries/" + delivery.getId() + "/decision")
                        .header("Authorization", "Bearer " + riderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accepted\":true}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/rider/deliveries/" + delivery.getId() + "/pickup")
                        .header("Authorization", "Bearer " + riderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"Picked up\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/rider/deliveries/" + delivery.getId() + "/out-for-delivery")
                        .header("Authorization", "Bearer " + riderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"latitude\":12.974000,\"longitude\":77.596000}"))
                .andExpect(status().isOk());

        MvcResult trackRes = mockMvc.perform(get("/api/v1/customer/orders/" + orderId + "/tracking")
                        .header("Authorization", "Bearer " + buyer1Token))
                .andExpect(status().isOk())
                .andReturn();
        String otp = extractString(trackRes.getResponse().getContentAsString(), "\"deliveryOtp\":\"", "\"");

        MockMultipartFile proofImg = new MockMultipartFile(
                "file", "handover.jpg", "image/jpeg", new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00}
        );
        mockMvc.perform(multipart("/api/v1/rider/deliveries/" + delivery.getId() + "/proof")
                        .file(proofImg)
                        .header("Authorization", "Bearer " + riderToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/rider/deliveries/" + delivery.getId() + "/complete")
                        .header("Authorization", "Bearer " + riderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"otp\":\"" + otp + "\",\"recipientName\":\"Ananya Rao\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DELIVERED"));

        assertThat(orderRepository.findById(orderId).orElseThrow().getStatus()).isEqualTo(OrderStatus.DELIVERED);

        // 3. Reviews + Public Rating Summary + Admin Moderation
        MvcResult reviewRes = mockMvc.perform(post("/api/v1/customer/reviews")
                        .header("Authorization", "Bearer " + buyer1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":%d,"rating":5,"title":"Genuine medicines","comment":"Delivered quickly and sealed properly"}
                                """.formatted(orderId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.verifiedPurchase").value(true))
                .andExpect(jsonPath("$.data.approved").value(true))
                .andReturn();
        Long reviewId = extractLong(reviewRes.getResponse().getContentAsString(), "\"id\":");

        // Duplicate review for same order -> 409
        mockMvc.perform(post("/api/v1/customer/reviews")
                        .header("Authorization", "Bearer " + buyer1Token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderId":%d,"rating":4,"title":"Again"}
                                """.formatted(orderId)))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/v1/customer/reviews")
                        .header("Authorization", "Bearer " + buyer1Token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        // Public endpoints require no auth
        mockMvc.perform(get("/api/v1/public/pharmacies/" + pharmacyId + "/reviews"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].rating").value(5));

        mockMvc.perform(get("/api/v1/public/pharmacies/" + pharmacyId + "/reviews/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.averageRating").value(5.0))
                .andExpect(jsonPath("$.data.totalReviews").value(1));

        // Admin hides review -> disappears from public list/summary, then restores
        mockMvc.perform(get("/api/v1/admin/reviews")
                        .param("pharmacyId", String.valueOf(pharmacyId))
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(put("/api/v1/admin/reviews/" + reviewId + "/moderate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approved").value(false));

        mockMvc.perform(get("/api/v1/public/pharmacies/" + pharmacyId + "/reviews/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalReviews").value(0));

        mockMvc.perform(put("/api/v1/admin/reviews/" + reviewId + "/moderate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approved").value(true));

        // 4. Pharmacy Payout Lifecycle
        LocalDate todayUtc = LocalDate.now(ZoneOffset.UTC);
        LocalDate payoutStart = todayUtc.minusDays(1);
        LocalDate payoutEnd = todayUtc.plusDays(1);

        // Invalid reversed dates -> 422
        mockMvc.perform(post("/api/v1/admin/payouts/generate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pharmacyId":%d,"periodStart":"%s","periodEnd":"%s"}
                                """.formatted(pharmacyId, payoutEnd, payoutStart)))
                .andExpect(status().isUnprocessableEntity());

        MvcResult payoutRes = mockMvc.perform(post("/api/v1/admin/payouts/generate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pharmacyId":%d,"periodStart":"%s","periodEnd":"%s","notes":"Cycle settlement"}
                                """.formatted(pharmacyId, payoutStart, payoutEnd)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.pharmacyId").value(pharmacyId))
                .andReturn();
        Long payoutId = extractLong(payoutRes.getResponse().getContentAsString(), "\"id\":");

        // Overlapping active payout period -> 409
        mockMvc.perform(post("/api/v1/admin/payouts/generate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"pharmacyId":%d,"periodStart":"%s","periodEnd":"%s"}
                                """.formatted(pharmacyId, payoutStart, payoutEnd)))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/v1/pharmacy/payouts")
                        .header("Authorization", "Bearer " + pharmaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(get("/api/v1/pharmacy/payouts/" + payoutId)
                        .header("Authorization", "Bearer " + pharmaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(post("/api/v1/admin/payouts/" + payoutId + "/approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true,\"notes\":\"Verified orders\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(post("/api/v1/admin/payouts/" + payoutId + "/mark-paid")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentReference\":\"UTR-P8-998877\",\"paymentMethod\":\"NEFT\",\"notes\":\"Settled via NEFT\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.paymentReference").value("UTR-P8-998877"));

        // 5. Rider Salary Config & Monthly Statement Lifecycle
        mockMvc.perform(post("/api/v1/admin/riders/salary/configs")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "riderId": %d,
                                  "baseMonthlySalary": 12000.00,
                                  "perDeliveryIncentive": 15.00,
                                  "effectiveFrom": "%s"
                                }
                                """.formatted(riderId, todayUtc.withDayOfMonth(1))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.baseMonthlySalary").value(12000.0))
                .andExpect(jsonPath("$.data.perDeliveryIncentive").value(15.0));

        mockMvc.perform(get("/api/v1/rider/salary/config")
                        .header("Authorization", "Bearer " + riderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.baseMonthlySalary").value(12000.0))
                .andExpect(jsonPath("$.data.perDeliveryIncentive").value(15.0));

        mockMvc.perform(get("/api/v1/admin/riders/salary/configs/" + riderId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        YearMonth ym = YearMonth.now(ZoneOffset.UTC);
        MvcResult stmtRes = mockMvc.perform(post("/api/v1/admin/riders/salary/statements/generate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "riderId": %d,
                                  "year": %d,
                                  "month": %d,
                                  "bonusAmount": 500.00,
                                  "deductionsAmount": 100.00,
                                  "submitForApproval": true,
                                  "notes": "Monthly payroll run"
                                }
                                """.formatted(riderId, ym.getYear(), ym.getMonthValue())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING_APPROVAL"))
                .andExpect(jsonPath("$.data.totalDeliveries").value(1))
                .andExpect(jsonPath("$.data.baseSalary").value(12000.0))
                .andExpect(jsonPath("$.data.deliveryEarnings").value(49.0))
                .andExpect(jsonPath("$.data.incentiveTotal").value(15.0))
                .andExpect(jsonPath("$.data.netPayable").value(12464.0))
                .andReturn();
        Long statementId = extractLong(stmtRes.getResponse().getContentAsString(), "\"id\":");

        // Duplicate monthly statement for same rider + year/month -> 409
        mockMvc.perform(post("/api/v1/admin/riders/salary/statements/generate")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"riderId":%d,"year":%d,"month":%d}
                                """.formatted(riderId, ym.getYear(), ym.getMonthValue())))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/v1/rider/salary/statements")
                        .header("Authorization", "Bearer " + riderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(get("/api/v1/rider/salary/statements/" + statementId)
                        .header("Authorization", "Bearer " + riderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.netPayable").value(12464.0));

        mockMvc.perform(post("/api/v1/admin/riders/salary/statements/" + statementId + "/approve")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"notes\":\"Payroll approved\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        List<RiderEarning> afterApprove = riderEarningRepository.findAll();
        assertThat(afterApprove).hasSize(1);
        assertThat(afterApprove.get(0).getStatus()).isEqualTo(EarningStatus.PAYOUT_PENDING);

        mockMvc.perform(post("/api/v1/admin/riders/salary/statements/" + statementId + "/mark-paid")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paymentReference\":\"SAL-UTR-P8-001\",\"notes\":\"Disbursed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PAID"))
                .andExpect(jsonPath("$.data.paymentReference").value("SAL-UTR-P8-001"));

        List<RiderEarning> afterPay = riderEarningRepository.findAll();
        assertThat(afterPay).hasSize(1);
        assertThat(afterPay.get(0).getStatus()).isEqualTo(EarningStatus.PAID);

        // 6. Notifications Inbox & Read Lifecycle (accessible across roles)
        mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + buyer1Token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + riderToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(4)));

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + pharmaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(5));

        MvcResult pharmaNotifsRes = mockMvc.perform(get("/api/v1/notifications")
                        .header("Authorization", "Bearer " + pharmaToken))
                .andExpect(status().isOk())
                .andReturn();
        Long firstNotifId = extractLong(pharmaNotifsRes.getResponse().getContentAsString(), "\"id\":");

        mockMvc.perform(put("/api/v1/notifications/" + firstNotifId + "/read")
                        .header("Authorization", "Bearer " + pharmaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.read").value(true));

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + pharmaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(4));

        mockMvc.perform(put("/api/v1/notifications/read-all")
                        .header("Authorization", "Bearer " + pharmaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updatedCount").value(4));

        mockMvc.perform(get("/api/v1/notifications/unread-count")
                        .header("Authorization", "Bearer " + pharmaToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.unreadCount").value(0));

        // 7. Audit Logs Search & Detail
        MvcResult auditListRes = mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .param("action", "PHARMACY_PAYOUT_PAID")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].entityType").value("PHARMACY_PAYOUT"))
                .andReturn();
        Long auditId = extractLong(auditListRes.getResponse().getContentAsString(), "\"id\":");

        mockMvc.perform(get("/api/v1/admin/audit-logs/" + auditId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.action").value("PHARMACY_PAYOUT_PAID"));

        mockMvc.perform(get("/api/v1/admin/audit-logs")
                        .param("entityType", "COUPON")
                        .param("q", "P8ONCE")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(greaterThanOrEqualTo(1)));

        // 8. Admin Dashboard Stats
        mockMvc.perform(get("/api/v1/admin/dashboard/stats")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalUsers").value(greaterThanOrEqualTo(5)))
                .andExpect(jsonPath("$.data.approvedPharmacies").value(1))
                .andExpect(jsonPath("$.data.approvedRiders").value(1))
                .andExpect(jsonPath("$.data.deliveredOrders").value(1))
                .andExpect(jsonPath("$.data.completedDeliveries").value(1))
                .andExpect(jsonPath("$.data.capturedPaymentsCount").value(1))
                .andExpect(jsonPath("$.data.paidPayoutsAmount").value(greaterThanOrEqualTo(1.0)));

        // Add a near-expiry batch so expired-batches report contains an actual data row
        mockMvc.perform(post("/api/v1/pharmacy/inventory/batches")
                        .header("Authorization", "Bearer " + pharmaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "medicineId": %d,
                                  "batchNumber": "BATCH-P8-SOON",
                                  "manufacturingDate": "%s",
                                  "expiryDate": "%s",
                                  "quantity": 2,
                                  "purchasePrice": 120.00,
                                  "sellingPrice": 300.00
                                }
                                """.formatted(medId, LocalDate.now().minusMonths(2), LocalDate.now().plusDays(10))))
                .andExpect(status().isCreated());

        // 9. Admin Reports (JSON + CSV across all 8 report endpoints)
        verifyReportJsonAndCsv(adminToken, "/api/v1/admin/reports/orders", "orderId,orderNumber,pharmacyId", "Medexa Prime Pharmacy");
        verifyReportJsonAndCsv(adminToken, "/api/v1/admin/reports/sales", "pharmacyId,pharmacyName,deliveredOrders", "Medexa Prime Pharmacy");
        verifyReportJsonAndCsv(adminToken, "/api/v1/admin/reports/inventory", "medicineId,pharmacyId,pharmacyName", "P8 Vitamin D3");
        verifyReportJsonAndCsv(adminToken, "/api/v1/admin/reports/expired-batches", "batchId,medicineId,medicineName", "BATCH-P8-SOON");
        verifyReportJsonAndCsv(adminToken, "/api/v1/admin/reports/payouts", "payoutId,payoutReference,pharmacyId", "UTR-P8-998877");
        verifyReportJsonAndCsv(adminToken, "/api/v1/admin/reports/earnings", "earningId,earningReference,riderId", "Karthik Rider");
        verifyReportJsonAndCsv(adminToken, "/api/v1/admin/reports/payments", "paymentId,paymentReference,checkoutReference", "p8buyer1@medexa-test.in");
        verifyReportJsonAndCsv(adminToken, "/api/v1/admin/reports/delivery-performance", "riderId,riderName,totalAssigned", "Karthik Rider");

        // Verify Accept: text/csv content negotiation as well
        mockMvc.perform(get("/api/v1/admin/reports/orders")
                        .header("Authorization", "Bearer " + adminToken)
                        .header("Accept", "text/csv"))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString("orders-report.csv")))
                .andExpect(content().string(containsString("orderId,orderNumber,pharmacyId")));
    }

    private void verifyReportJsonAndCsv(
            String adminToken,
            String path,
            String expectedCsvHeaderPrefix,
            String expectedCsvBodyToken) throws Exception {
        mockMvc.perform(get(path)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get(path)
                        .param("format", "csv")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("Content-Disposition", containsString(".csv")))
                .andExpect(content().string(containsString(expectedCsvHeaderPrefix)))
                .andExpect(content().string(containsString(expectedCsvBodyToken)));
    }

    private Long registerAndApproveRider(
            String adminToken,
            String email,
            String name,
            String vehicleReg,
            String dlNo,
            String lat,
            String lng,
            String postalCode) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register/rider")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "%s",
                                  "email": "%s",
                                  "phoneNumber": "+919811223344",
                                  "password": "StrongPass#123",
                                  "vehicleType": "MOTORCYCLE",
                                  "vehicleRegistrationNumber": "%s",
                                  "drivingLicenseNumber": "%s",
                                  "serviceCity": "Bengaluru"
                                }
                                """.formatted(name, email, vehicleReg, dlNo)))
                .andExpect(status().isCreated());

        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        user.setEmailVerified(true);
        userRepository.save(user);
        Long riderId = riderRepository.findByUserId(user.getId()).orElseThrow().getId();

        mockMvc.perform(post("/api/v1/admin/riders/" + riderId + "/verify")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true,\"notes\":\"KYC verified\",\"baseFeePerDelivery\":45.00,\"maxConcurrentDeliveries\":2}"))
                .andExpect(status().isOk());

        String riderToken = signInUser(email, "StrongPass#123");

        mockMvc.perform(put("/api/v1/rider/profile")
                        .header("Authorization", "Bearer " + riderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "phoneNumber": "+919811223344",
                                  "vehicleType": "MOTORCYCLE",
                                  "vehicleRegistrationNumber": "%s",
                                  "vehicleModel": "Honda Activa 6G",
                                  "serviceCity": "Bengaluru",
                                  "identityDocumentType": "AADHAAR",
                                  "identityDocumentNumber": "XXXX-XXXX-9911",
                                  "drivingLicenseNumber": "%s",
                                  "drivingLicenseExpiry": "%s",
                                  "currentLatitude": %s,
                                  "currentLongitude": %s
                                }
                                """.formatted(vehicleReg, dlNo, LocalDate.now().plusYears(3), lat, lng)))
                .andExpect(status().isOk());

        MockMultipartFile dlDoc = new MockMultipartFile(
                "file", "dl.pdf", "application/pdf", "%PDF-1.4 DL".getBytes()
        );
        mockMvc.perform(multipart("/api/v1/rider/profile/documents")
                        .file(dlDoc)
                        .param("docType", "DRIVING_LICENSE")
                        .header("Authorization", "Bearer " + riderToken))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/rider/delivery-zones")
                        .header("Authorization", "Bearer " + riderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "zoneName": "Central Hub",
                                  "city": "Bengaluru",
                                  "postalCode": "%s",
                                  "priorityOrder": 1,
                                  "active": true
                                }
                                """.formatted(postalCode)))
                .andExpect(status().isCreated());

        return riderId;
    }

    private void addDeliveryZone(String pharmaToken, String name, String postal, String fee) throws Exception {
        mockMvc.perform(post("/api/v1/pharmacy/delivery-zones")
                        .header("Authorization", "Bearer " + pharmaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "zoneName": "%s",
                                  "postalCode": "%s",
                                  "city": "Bengaluru",
                                  "deliveryFee": %s,
                                  "minOrderAmount": 10.00,
                                  "estimatedDeliveryMinutes": 30,
                                  "active": true
                                }
                                """.formatted(name, postal, fee)))
                .andExpect(status().isCreated());
    }

    private Long createAndApproveMedicine(
            String adminToken,
            String pharmaToken,
            Long categoryId,
            String name,
            String classCode,
            boolean rxRequired,
            String price,
            String batchNum,
            int qty) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/pharmacy/medicines")
                        .header("Authorization", "Bearer " + pharmaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "categoryId": %d,
                                  "name": "%s",
                                  "brand": "MedBrand",
                                  "manufacturer": "MedMfg",
                                  "composition": "Cholecalciferol 60000 IU",
                                  "dosageForm": "Capsule",
                                  "packSize": "4 Caps",
                                  "mrpPrice": %s,
                                  "sellingPrice": %s,
                                  "prescriptionRequired": %s,
                                  "classificationCode": "%s"
                                }
                                """.formatted(categoryId, name, price, price, rxRequired, classCode)))
                .andExpect(status().isCreated())
                .andReturn();
        Long medId = extractLong(res.getResponse().getContentAsString(), "\"id\":");

        mockMvc.perform(post("/api/v1/admin/medicines/" + medId + "/review")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/pharmacy/inventory/batches")
                        .header("Authorization", "Bearer " + pharmaToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "medicineId": %d,
                                  "batchNumber": "%s",
                                  "manufacturingDate": "%s",
                                  "expiryDate": "%s",
                                  "quantity": %d,
                                  "purchasePrice": 120.00,
                                  "sellingPrice": %s
                                }
                                """.formatted(
                                medId,
                                batchNum,
                                LocalDate.now().minusMonths(1),
                                LocalDate.now().plusMonths(12),
                                qty,
                                price)))
                .andExpect(status().isCreated());
        return medId;
    }

    private Long addCustomerAddress(String token, String postal) throws Exception {
        MvcResult res = mockMvc.perform(post("/api/v1/customer/addresses")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "label": "Home",
                                  "recipientName": "Customer Recipient",
                                  "recipientPhone": "+919876543210",
                                  "addressLine1": "10 Residency Road",
                                  "city": "Bengaluru",
                                  "state": "Karnataka",
                                  "postalCode": "%s"
                                }
                                """.formatted(postal)))
                .andExpect(status().isCreated())
                .andReturn();
        return extractLong(res.getResponse().getContentAsString(), "\"id\":");
    }

    private void registerAndActivateCustomer(String email, String name) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register/customer")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "%s",
                                  "email": "%s",
                                  "phoneNumber": "+919900112233",
                                  "password": "StrongPass#123"
                                }
                                """.formatted(name, email)))
                .andExpect(status().isCreated());
        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        user.setEmailVerified(true);
        user.setAccountStatus(AccountStatus.ACTIVE);
        userRepository.save(user);
    }

    private Long registerAndApprovePharmacy(
            String adminToken,
            String email,
            String name,
            String license) throws Exception {
        mockMvc.perform(post("/api/v1/auth/register/pharmacy")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Owner %s",
                                  "email": "%s",
                                  "phoneNumber": "+919800112233",
                                  "password": "StrongPass#123",
                                  "pharmacyName": "%s",
                                  "addressLine": "15 MG Road",
                                  "city": "Bengaluru",
                                  "state": "Karnataka",
                                  "postalCode": "560001",
                                  "licenseNumber": "%s",
                                  "issuingAuthority": "State Drug Authority",
                                  "pharmacistName": "Dr. Pharmacist",
                                  "pharmacistRegistrationNumber": "REG-%s",
                                  "licenseExpiryDate": "%s"
                                }
                                """.formatted(name, email, name, license, license, LocalDate.now().plusYears(2))))
                .andExpect(status().isCreated());
        User user = userRepository.findByEmailIgnoreCase(email).orElseThrow();
        user.setEmailVerified(true);
        userRepository.save(user);
        Long pharmacyId = pharmacyRepository.findByUserId(user.getId()).orElseThrow().getId();

        mockMvc.perform(post("/api/v1/admin/pharmacies/" + pharmacyId + "/verify")
                        .header("Authorization", "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"approved\":true,\"notes\":\"Approved\"}"))
                .andExpect(status().isOk());
        return pharmacyId;
    }

    private String signInAdmin() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/admin/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"omp27614@gmail.com\",\"password\":\"TestAdminPassword#2026\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return extractString(result.getResponse().getContentAsString(), "\"accessToken\":\"", "\"");
    }

    private String signInUser(String email, String password) throws Exception {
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
