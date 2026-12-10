package com.medexa.delivery.service;

import com.medexa.common.exception.BusinessRuleException;
import com.medexa.common.storage.FileStorageService;
import com.medexa.delivery.AssignmentAttemptStatus;
import com.medexa.delivery.Delivery;
import com.medexa.delivery.DeliveryAssignmentAttempt;
import com.medexa.delivery.DeliveryAssignmentAttemptRepository;
import com.medexa.delivery.DeliveryEventRepository;
import com.medexa.delivery.DeliveryRepository;
import com.medexa.delivery.DeliveryStatus;
import com.medexa.delivery.config.DeliveryProperties;
import com.medexa.delivery.dto.DeliveryDtos.CustomerTrackingResponse;
import com.medexa.delivery.dto.DeliveryDtos.RiderDeliveryResponse;
import com.medexa.notification.NotificationType;
import com.medexa.notification.service.NotificationService;
import com.medexa.order.DeliveryAssignmentStatus;
import com.medexa.order.Order;
import com.medexa.order.OrderItemRepository;
import com.medexa.order.OrderRepository;
import com.medexa.order.OrderStatus;
import com.medexa.order.OrderStatusHistoryRepository;
import com.medexa.pharmacy.Pharmacy;
import com.medexa.pharmacy.VerificationStatus;
import com.medexa.prescription.service.PrescriptionService;
import com.medexa.rider.Rider;
import com.medexa.rider.RiderAvailabilityStatus;
import com.medexa.rider.RiderDeliveryZone;
import com.medexa.rider.RiderDeliveryZoneRepository;
import com.medexa.rider.RiderEarningRepository;
import com.medexa.rider.RiderRepository;
import com.medexa.rider.VehicleType;
import com.medexa.rider.service.RiderService;
import com.medexa.user.AccountStatus;
import com.medexa.user.User;
import com.medexa.user.UserRole;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeliveryOptionAFlowTest {

    @Mock
    private DeliveryRepository deliveryRepository;
    @Mock
    private DeliveryAssignmentAttemptRepository attemptRepository;
    @Mock
    private DeliveryEventRepository eventRepository;
    @Mock
    private RiderRepository riderRepository;
    @Mock
    private RiderDeliveryZoneRepository zoneRepository;
    @Mock
    private OrderRepository orderRepository;
    @Mock
    private OrderStatusHistoryRepository orderStatusHistoryRepository;
    @Mock
    private NotificationService notificationService;
    @Mock
    private OrderItemRepository orderItemRepository;
    @Mock
    private RiderEarningRepository earningRepository;
    @Mock
    private RiderService riderService;
    @Mock
    private PrescriptionService prescriptionService;
    @Mock
    private FileStorageService fileStorageService;

    private DeliveryProperties deliveryProperties;
    private DeliveryAssignmentService assignmentService;
    private DeliveryLifecycleService lifecycleService;

    private User customerUser;
    private Pharmacy pharmacy;
    private Order order;
    private Rider rider1;
    private Rider rider2;

    @BeforeEach
    void setUp() {
        deliveryProperties = new DeliveryProperties();
        DistanceCalculator distanceCalculator = new DistanceCalculator();
        assignmentService = new DeliveryAssignmentService(
                deliveryRepository,
                attemptRepository,
                eventRepository,
                riderRepository,
                zoneRepository,
                orderRepository,
                orderStatusHistoryRepository,
                distanceCalculator,
                deliveryProperties,
                notificationService
        );
        lifecycleService = new DeliveryLifecycleService(
                deliveryRepository,
                attemptRepository,
                eventRepository,
                orderRepository,
                orderItemRepository,
                orderStatusHistoryRepository,
                riderRepository,
                earningRepository,
                riderService,
                assignmentService,
                prescriptionService,
                fileStorageService,
                deliveryProperties,
                notificationService
        );

        customerUser = new User();
        customerUser.setId(10L);
        customerUser.setFullName("Aarav Customer");
        customerUser.setRole(UserRole.CUSTOMER);
        customerUser.setAccountStatus(AccountStatus.ACTIVE);

        pharmacy = new Pharmacy();
        pharmacy.setId(20L);
        pharmacy.setPharmacyName("VitalMed Bengaluru Pharmacy");
        pharmacy.setCity("Bengaluru");
        pharmacy.setPostalCode("560001");

        order = new Order();
        order.setId(30L);
        order.setOrderNumber("ORD-OPTA-1001");
        order.setCustomer(customerUser);
        order.setPharmacy(pharmacy);
        order.setShippingPostalCode("560029");
        order.setStatus(OrderStatus.PLACED);

        rider1 = makeRider(101L, 201L, "White Fang");
        rider2 = makeRider(102L, 202L, "Yellow Flash");

        lenient().when(deliveryRepository.save(any(Delivery.class))).thenAnswer(inv -> {
            Delivery d = inv.getArgument(0);
            if (d.getId() == null) {
                d.setId(500L);
            }
            return d;
        });
        lenient().when(orderRepository.save(any(Order.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(riderRepository.save(any(Rider.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private Rider makeRider(Long riderId, Long userId, String name) {
        User u = new User();
        u.setId(userId);
        u.setFullName(name);
        u.setRole(UserRole.RIDER);
        u.setAccountStatus(AccountStatus.ACTIVE);

        Rider r = new Rider();
        r.setId(riderId);
        r.setUser(u);
        r.setPhoneNumber("+919800000" + riderId);
        r.setVehicleType(VehicleType.MOTORCYCLE);
        r.setVehicleRegistrationNumber("KA01AB" + riderId);
        r.setServiceCity("Bengaluru");
        r.setVerificationStatus(VerificationStatus.APPROVED);
        r.setAvailabilityStatus(RiderAvailabilityStatus.ONLINE);
        r.setMaxConcurrentDeliveries(1);
        return r;
    }

    @Test
    void paymentGeneratesSixDigitCodeOnceAndPreservesItThroughDelivery() {
        AtomicReference<Delivery> stored = new AtomicReference<>();
        when(deliveryRepository.findByOrderIdForUpdate(order.getId())).thenAnswer(i -> Optional.ofNullable(stored.get()));
        when(deliveryRepository.save(any(Delivery.class))).thenAnswer(inv -> {
            Delivery d = inv.getArgument(0);
            if (d.getId() == null) d.setId(500L);
            stored.set(d);
            return d;
        });

        Delivery initialized = assignmentService.initializePaidOrderDeliveryWithOtp(order);
        assertThat(initialized.getStatus()).isEqualTo(DeliveryStatus.WAITING_FOR_RIDER);
        assertThat(initialized.getAssignedRider()).isNull();
        assertThat(initialized.getCustomerOtpCode()).matches("\\d{6}");
        assertThat(initialized.getOtpHash()).isEqualTo(
                DeliveryAssignmentService.sha256(initialized.getDeliveryReference() + "|" + initialized.getCustomerOtpCode())
        );

        String receiptCode = initialized.getCustomerOtpCode();

        // Customer tracking exposes the 6-digit receipt code right away while WAITING_FOR_RIDER
        when(orderRepository.findByIdAndCustomerId(order.getId(), customerUser.getId())).thenReturn(Optional.of(order));
        when(deliveryRepository.findByOrderId(order.getId())).thenReturn(Optional.of(initialized));
        when(orderStatusHistoryRepository.findByOrderIdOrderByCreatedAtAscIdAsc(order.getId())).thenReturn(List.of());
        when(eventRepository.findByDeliveryIdOrderByCreatedAtAscIdAsc(initialized.getId())).thenReturn(List.of());

        CustomerTrackingResponse tracking = lifecycleService.getCustomerTracking(customerUser.getId(), order.getId());
        assertThat(tracking.deliveryOtp()).isEqualTo(receiptCode);

        // When rider transitions PICKED_UP -> OUT_FOR_DELIVERY, the exact receipt code stays unchanged
        initialized.setAssignedRider(rider1);
        initialized.setStatus(DeliveryStatus.PICKED_UP);
        when(riderService.requireApprovedActiveRider(rider1.getUser().getId())).thenReturn(rider1);
        when(deliveryRepository.findByIdForUpdate(initialized.getId())).thenReturn(Optional.of(initialized));
        when(orderItemRepository.findByOrderIdWithRefs(order.getId())).thenReturn(List.of());

        RiderDeliveryResponse out = lifecycleService.markOutForDelivery(rider1.getUser().getId(), initialized.getId(), null);
        assertThat(out.status()).isEqualTo(DeliveryStatus.OUT_FOR_DELIVERY);
        assertThat(initialized.getCustomerOtpCode()).isEqualTo(receiptCode);
        assertThat(initialized.getOtpHash()).isEqualTo(
                DeliveryAssignmentService.sha256(initialized.getDeliveryReference() + "|" + receiptCode)
        );
    }

    @Test
    void pharmacyReadyBroadcastsToAllEligibleOnlineRidersWithoutAutoLocking() {
        order.setStatus(OrderStatus.READY_FOR_PICKUP);
        Delivery delivery = Delivery.builder()
                .deliveryReference("DLV-OPTA0001")
                .order(order)
                .pharmacy(pharmacy)
                .customer(customerUser)
                .status(DeliveryStatus.WAITING_FOR_RIDER)
                .pickupPostalCode("560001")
                .dropPostalCode("560029")
                .maxOtpAttempts(3)
                .build();
        delivery.setId(500L);

        when(orderRepository.findById(order.getId())).thenReturn(Optional.of(order));
        when(deliveryRepository.findByOrderIdForUpdate(order.getId())).thenReturn(Optional.of(delivery));
        when(attemptRepository.findDeclinedOrTimedOutRiderIds(delivery.getId())).thenReturn(List.of());
        when(riderRepository.findAllEligibleOnlineRiders()).thenReturn(List.of(rider1, rider2));
        when(zoneRepository.findByRiderIdInAndActiveTrue(anyList())).thenReturn(List.of(
                RiderDeliveryZone.builder().rider(rider1).postalCode("560001").active(true).build(),
                RiderDeliveryZone.builder().rider(rider2).postalCode("560029").active(true).build()
        ));
        when(deliveryRepository.countActiveWorkloadsByRiderIds(anyList(), any())).thenReturn(List.of());

        Delivery result = assignmentService.initiateOrRetryAssignment(order.getId());

        assertThat(result.getAssignedRider()).isNull();
        assertThat(result.getStatus()).isEqualTo(DeliveryStatus.WAITING_FOR_RIDER);
        assertThat(result.getCustomerOtpCode()).matches("\\d{6}");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.READY_FOR_PICKUP);
        assertThat(order.getDeliveryAssignmentStatus()).isEqualTo(DeliveryAssignmentStatus.AWAITING_PICKUP);

        verify(notificationService).sendAndEmail(eq(rider1.getUser().getId()), eq(NotificationType.DELIVERY_ASSIGNED), any(), any(), any(), eq(500L));
        verify(notificationService).sendAndEmail(eq(rider2.getUser().getId()), eq(NotificationType.DELIVERY_ASSIGNED), any(), any(), any(), eq(500L));
    }

    @Test
    void claimEnforcesSingleActiveDeliveryAndSingleWinnerLock() {
        order.setStatus(OrderStatus.READY_FOR_PICKUP);
        Delivery delivery = Delivery.builder()
                .deliveryReference("DLV-OPTA0002")
                .order(order)
                .pharmacy(pharmacy)
                .customer(customerUser)
                .status(DeliveryStatus.WAITING_FOR_RIDER)
                .pickupPostalCode("560001")
                .dropPostalCode("560029")
                .maxOtpAttempts(3)
                .build();
        delivery.setId(501L);

        // Rider already has 1 active delivery -> blocked from claiming a 2nd
        when(deliveryRepository.countByAssignedRiderIdAndStatusIn(eq(rider1.getId()), any())).thenReturn(1L);
        assertThatThrownBy(() -> assignmentService.claimDeliveryByRider(rider1, 501L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Complete your current delivery");

        // Rider 1 has 0 active deliveries -> succeeds and locks delivery
        when(deliveryRepository.countByAssignedRiderIdAndStatusIn(eq(rider1.getId()), any())).thenReturn(0L);
        when(deliveryRepository.findByIdForUpdate(501L)).thenReturn(Optional.of(delivery));
        when(zoneRepository.findByRiderIdInAndActiveTrue(List.of(rider1.getId()))).thenReturn(List.of(
                RiderDeliveryZone.builder().rider(rider1).postalCode("560001").active(true).build()
        ));

        Delivery claimed = assignmentService.claimDeliveryByRider(rider1, 501L);
        assertThat(claimed.getAssignedRider()).isEqualTo(rider1);
        assertThat(claimed.getStatus()).isEqualTo(DeliveryStatus.ACCEPTED);
        assertThat(order.getStatus()).isEqualTo(OrderStatus.RIDER_ASSIGNED);
        assertThat(rider1.getAvailabilityStatus()).isEqualTo(RiderAvailabilityStatus.ON_DELIVERY);

        // Rider 2 tries to accept the same already-claimed delivery -> blocked!
        when(deliveryRepository.countByAssignedRiderIdAndStatusIn(eq(rider2.getId()), any())).thenReturn(0L);
        assertThatThrownBy(() -> assignmentService.claimDeliveryByRider(rider2, 501L))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("already been accepted");
    }

    @Test
    void declineHidesOrderOnlyForDecliningRider() {
        order.setStatus(OrderStatus.READY_FOR_PICKUP);
        Delivery delivery = Delivery.builder()
                .deliveryReference("DLV-OPTA0003")
                .order(order)
                .pharmacy(pharmacy)
                .customer(customerUser)
                .status(DeliveryStatus.WAITING_FOR_RIDER)
                .pickupPostalCode("560001")
                .dropPostalCode("560029")
                .maxOtpAttempts(3)
                .build();
        delivery.setId(502L);

        when(deliveryRepository.findByIdForUpdate(502L)).thenReturn(Optional.of(delivery));
        when(attemptRepository.findFirstByDeliveryIdAndRiderIdAndStatusOrderByIdDesc(502L, rider2.getId(), AssignmentAttemptStatus.REJECTED))
                .thenReturn(Optional.empty());

        assignmentService.declineOpenDeliveryByRider(rider2, 502L);

        ArgumentCaptor<DeliveryAssignmentAttempt> attemptCaptor = ArgumentCaptor.forClass(DeliveryAssignmentAttempt.class);
        verify(attemptRepository).save(attemptCaptor.capture());
        assertThat(attemptCaptor.getValue().getStatus()).isEqualTo(AssignmentAttemptStatus.REJECTED);
        assertThat(attemptCaptor.getValue().getRider()).isEqualTo(rider2);

        when(deliveryRepository.findUnassignedOpenDeliveriesWithRefs()).thenReturn(List.of(delivery));
        when(zoneRepository.findByRiderIdInAndActiveTrue(List.of(rider2.getId()))).thenReturn(List.of(
                RiderDeliveryZone.builder().rider(rider2).postalCode("560001").active(true).build()
        ));
        when(zoneRepository.findByRiderIdInAndActiveTrue(List.of(rider1.getId()))).thenReturn(List.of(
                RiderDeliveryZone.builder().rider(rider1).postalCode("560001").active(true).build()
        ));
        when(attemptRepository.findDeclinedDeliveryIdsByRider(rider2.getId())).thenReturn(List.of(502L));
        when(attemptRepository.findDeclinedDeliveryIdsByRider(rider1.getId())).thenReturn(List.of());

        assertThat(assignmentService.findAvailableOpenDeliveriesForRider(rider2)).isEmpty();
        assertThat(assignmentService.findAvailableOpenDeliveriesForRider(rider1)).containsExactly(delivery);
        verify(orderRepository, never()).save(any());
    }
}
