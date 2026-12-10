package com.medexa.delivery.service;

import com.medexa.common.exception.BusinessRuleException;
import com.medexa.common.exception.ResourceNotFoundException;
import com.medexa.delivery.AssignmentAttemptStatus;
import com.medexa.delivery.Delivery;
import com.medexa.delivery.DeliveryAssignmentAttempt;
import com.medexa.delivery.DeliveryAssignmentAttemptRepository;
import com.medexa.delivery.DeliveryEvent;
import com.medexa.delivery.DeliveryEventRepository;
import com.medexa.delivery.DeliveryRepository;
import com.medexa.delivery.DeliveryStatus;
import com.medexa.delivery.config.DeliveryProperties;
import com.medexa.notification.NotificationType;
import com.medexa.notification.service.NotificationService;
import com.medexa.order.DeliveryAssignmentStatus;
import com.medexa.order.Order;
import com.medexa.order.OrderRepository;
import com.medexa.order.OrderStatus;
import com.medexa.order.OrderStatusHistory;
import com.medexa.order.OrderStatusHistoryRepository;
import com.medexa.pharmacy.VerificationStatus;
import com.medexa.rider.Rider;
import com.medexa.rider.RiderAvailabilityStatus;
import com.medexa.rider.RiderDeliveryZone;
import com.medexa.rider.RiderDeliveryZoneRepository;
import com.medexa.rider.RiderRepository;
import com.medexa.rider.service.RiderService;
import com.medexa.user.AccountStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeliveryAssignmentService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    public static final int RECEIPT_CODE_VALID_HOURS = 72;
    public static final int MAX_ACTIVE_DELIVERIES_PER_RIDER = 1;

    private final DeliveryRepository deliveryRepository;
    private final DeliveryAssignmentAttemptRepository attemptRepository;
    private final DeliveryEventRepository eventRepository;
    private final RiderRepository riderRepository;
    private final RiderDeliveryZoneRepository zoneRepository;
    private final OrderRepository orderRepository;
    private final OrderStatusHistoryRepository orderStatusHistoryRepository;
    private final DistanceCalculator distanceCalculator;
    private final DeliveryProperties deliveryProperties;
    private final NotificationService notificationService;

    @Transactional
    public Delivery initializePaidOrderDeliveryWithOtp(Order order) {
        Instant now = Instant.now();
        Delivery delivery = deliveryRepository.findByOrderIdForUpdate(order.getId())
                .orElseGet(() -> createDeliveryRecord(order, "Delivery record created on payment"));

        if (delivery.getCustomerOtpCode() == null
                || delivery.getOtpHash() == null
                || delivery.getOtpExpiresAt() == null
                || delivery.getOtpExpiresAt().isBefore(now)) {
            issueDeliveryCode(delivery, now, RECEIPT_CODE_VALID_HOURS);
            delivery = deliveryRepository.save(delivery);
            recordDeliveryEvent(
                    delivery,
                    "DELIVERY_CODE_GENERATED",
                    delivery.getStatus(),
                    delivery.getStatus(),
                    order.getCustomer().getId(),
                    "SYSTEM",
                    "Medexa Checkout",
                    "6-digit delivery code generated for customer receipt"
            );
        }
        return delivery;
    }

    public void issueDeliveryCode(Delivery delivery, Instant now, int validHours) {
        int codeNum = 100000 + SECURE_RANDOM.nextInt(900000);
        String otp = String.valueOf(codeNum);
        delivery.setCustomerOtpCode(otp);
        delivery.setOtpHash(sha256(delivery.getDeliveryReference() + "|" + otp));
        delivery.setOtpExpiresAt(now.plus(validHours, ChronoUnit.HOURS));
        delivery.setOtpAttempts(0);
        delivery.setMaxOtpAttempts(deliveryProperties.getMaxOtpAttempts());
    }

    public static String sha256(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to hash delivery code.", ex);
        }
    }

    @Transactional
    public Delivery initiateOrRetryAssignment(Long orderId) {
        Order order = orderRepository.findById(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Order not found."));

        if (order.getStatus() == OrderStatus.CANCELLED
                || order.getStatus() == OrderStatus.PHARMACY_REJECTED
                || order.getStatus() == OrderStatus.FAILED
                || order.getStatus() == OrderStatus.DELIVERED) {
            return deliveryRepository.findByOrderId(orderId).orElse(null);
        }

        Delivery delivery = deliveryRepository.findByOrderIdForUpdate(orderId)
                .orElseGet(() -> createDeliveryRecord(order, "Delivery queue initialized when order marked READY_FOR_PICKUP"));

        if (delivery.getStatus() == DeliveryStatus.ACCEPTED
                || delivery.getStatus() == DeliveryStatus.PICKED_UP
                || delivery.getStatus() == DeliveryStatus.OUT_FOR_DELIVERY
                || delivery.getStatus() == DeliveryStatus.DELIVERED) {
            return delivery;
        }

        Instant now = Instant.now();
        if (delivery.getCustomerOtpCode() == null
                || delivery.getOtpHash() == null
                || delivery.getOtpExpiresAt() == null
                || delivery.getOtpExpiresAt().isBefore(now)) {
            issueDeliveryCode(delivery, now, RECEIPT_CODE_VALID_HOURS);
        }

        return broadcastAvailableDeliveryToRiders(delivery, order);
    }

    private Delivery broadcastAvailableDeliveryToRiders(Delivery delivery, Order order) {
        DeliveryStatus prev = delivery.getStatus();
        DeliveryStatus target = delivery.getAssignmentAttempts() > 0
                ? DeliveryStatus.REASSIGNMENT_REQUIRED
                : DeliveryStatus.WAITING_FOR_RIDER;

        delivery.setAssignedRider(null);
        delivery.setStatus(target);
        delivery.setAssignmentExpiresAt(null);
        delivery = deliveryRepository.save(delivery);

        if (order.getStatus() == OrderStatus.RIDER_ASSIGNED) {
            order.setStatus(OrderStatus.READY_FOR_PICKUP);
        }
        order.setDeliveryAssignmentStatus(DeliveryAssignmentStatus.AWAITING_PICKUP);
        orderRepository.save(order);

        recordDeliveryEvent(
                delivery,
                "OPEN_TO_RIDERS",
                prev,
                target,
                null,
                "SYSTEM",
                "Dispatch Queue",
                "Order " + order.getOrderNumber() + " is ready for pickup and visible to online riders."
        );

        Set<Long> excludedIds = new HashSet<>(attemptRepository.findDeclinedOrTimedOutRiderIds(delivery.getId()));
        List<Rider> onlineRiders = riderRepository.findAllEligibleOnlineRiders();
        if (!onlineRiders.isEmpty()) {
            List<Long> riderIds = onlineRiders.stream().map(Rider::getId).toList();
            Map<Long, List<RiderDeliveryZone>> zonesByRider = new HashMap<>();
            for (RiderDeliveryZone zone : zoneRepository.findByRiderIdInAndActiveTrue(riderIds)) {
                zonesByRider.computeIfAbsent(zone.getRider().getId(), k -> new java.util.ArrayList<>()).add(zone);
            }
            Map<Long, Long> workloadsByRider = new HashMap<>();
            for (Object[] row : deliveryRepository.countActiveWorkloadsByRiderIds(riderIds, RiderService.ACTIVE_WORKLOAD_STATUSES)) {
                workloadsByRider.put((Long) row[0], (Long) row[1]);
            }

            String pickupPostal = delivery.getPickupPostalCode();
            String dropPostal = delivery.getDropPostalCode();
            String pharmacyCity = delivery.getPharmacy().getCity();

            for (Rider candidate : onlineRiders) {
                if (excludedIds.contains(candidate.getId())) {
                    continue;
                }
                if (workloadsByRider.getOrDefault(candidate.getId(), 0L) >= MAX_ACTIVE_DELIVERIES_PER_RIDER) {
                    continue;
                }
                if (!isZoneEligible(candidate, zonesByRider.getOrDefault(candidate.getId(), List.of()), pickupPostal, dropPostal, pharmacyCity)) {
                    continue;
                }
                notificationService.sendAndEmail(
                        candidate.getUser().getId(),
                        NotificationType.DELIVERY_ASSIGNED,
                        "New Pickup Available",
                        "Order " + order.getOrderNumber() + " from " + delivery.getPharmacy().getPharmacyName() + " is ready for pickup.",
                        "DELIVERY",
                        delivery.getId()
                );
            }
        }
        return delivery;
    }

    @Transactional(readOnly = true)
    public List<Delivery> findAvailableOpenDeliveriesForRider(Rider rider) {
        if (rider.getVerificationStatus() != VerificationStatus.APPROVED
                || rider.getUser().getAccountStatus() != AccountStatus.ACTIVE) {
            return List.of();
        }
        Set<Long> declinedDeliveryIds = new HashSet<>(attemptRepository.findDeclinedDeliveryIdsByRider(rider.getId()));
        List<RiderDeliveryZone> activeZones = zoneRepository.findByRiderIdInAndActiveTrue(List.of(rider.getId()));
        return deliveryRepository.findUnassignedOpenDeliveriesWithRefs().stream()
                .filter(d -> !declinedDeliveryIds.contains(d.getId()))
                .filter(d -> isZoneEligible(
                        rider,
                        activeZones,
                        d.getPickupPostalCode(),
                        d.getDropPostalCode(),
                        d.getPharmacy().getCity()))
                .toList();
    }

    @Transactional
    public Delivery claimDeliveryByRider(Rider rider, Long deliveryId) {
        if (rider.getAvailabilityStatus() == RiderAvailabilityStatus.OFFLINE) {
            throw new BusinessRuleException("Switch your status to ONLINE before accepting an order.");
        }
        long activeWorkload = deliveryRepository.countByAssignedRiderIdAndStatusIn(
                rider.getId(), RiderService.ACTIVE_WORKLOAD_STATUSES
        );
        if (activeWorkload >= MAX_ACTIVE_DELIVERIES_PER_RIDER) {
            throw new BusinessRuleException("Complete your current delivery before accepting another order.");
        }

        Delivery delivery = deliveryRepository.findByIdForUpdate(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Delivery record not found."));

        if (delivery.getAssignedRider() != null
                || (delivery.getStatus() != DeliveryStatus.WAITING_FOR_RIDER
                && delivery.getStatus() != DeliveryStatus.REASSIGNMENT_REQUIRED)) {
            throw new BusinessRuleException("This order has already been accepted by another rider.");
        }
        if (delivery.getOrder().getStatus() != OrderStatus.READY_FOR_PICKUP) {
            throw new BusinessRuleException("Order is not ready for pickup yet.");
        }

        List<RiderDeliveryZone> activeZones = zoneRepository.findByRiderIdInAndActiveTrue(List.of(rider.getId()));
        if (!isZoneEligible(
                rider,
                activeZones,
                delivery.getPickupPostalCode(),
                delivery.getDropPostalCode(),
                delivery.getPharmacy().getCity())) {
            throw new BusinessRuleException("This pickup is outside your active delivery zones.");
        }

        Instant now = Instant.now();
        DeliveryStatus prev = delivery.getStatus();
        int nextAttemptNum = delivery.getAssignmentAttempts() + 1;
        BigDecimal distanceKm = distanceCalculator.estimateRiderToPharmacyKm(rider, delivery.getPharmacy());
        BigDecimal earningAmount = computeEarningAmount(rider, distanceKm);

        delivery.setAssignedRider(rider);
        delivery.setStatus(DeliveryStatus.ACCEPTED);
        delivery.setDistanceKm(distanceKm);
        delivery.setAssignmentAttempts(nextAttemptNum);
        delivery.setAssignedAt(now);
        delivery.setAcceptedAt(now);
        delivery.setAssignmentExpiresAt(null);
        delivery.setFailureReason(null);
        delivery.setRiderEarningAmount(earningAmount);
        delivery = deliveryRepository.save(delivery);

        rider.setAvailabilityStatus(RiderAvailabilityStatus.ON_DELIVERY);
        riderRepository.save(rider);

        attemptRepository.save(DeliveryAssignmentAttempt.builder()
                .delivery(delivery)
                .rider(rider)
                .attemptNumber(nextAttemptNum)
                .status(AssignmentAttemptStatus.ACCEPTED)
                .distanceKm(distanceKm)
                .offeredAt(now)
                .respondedAt(now)
                .build());

        Order order = delivery.getOrder();
        recordDeliveryEvent(
                delivery,
                "RIDER_CLAIMED",
                prev,
                DeliveryStatus.ACCEPTED,
                rider.getUser().getId(),
                "RIDER",
                rider.getUser().getFullName(),
                "Rider " + rider.getUser().getFullName() + " claimed open pickup for " + order.getOrderNumber()
        );

        markOrderRiderAssigned(
                order,
                rider,
                rider.getUser().getId(),
                "RIDER",
                rider.getUser().getFullName(),
                "Rider " + rider.getUser().getFullName() + " claimed pickup"
        );

        notificationService.sendAndEmail(
                order.getCustomer().getId(),
                NotificationType.DELIVERY_ASSIGNED,
                "Rider Assigned",
                "Rider " + rider.getUser().getFullName() + " accepted your order " + order.getOrderNumber() + ".",
                "DELIVERY",
                delivery.getId()
        );

        return delivery;
    }

    @Transactional
    public void declineOpenDeliveryByRider(Rider rider, Long deliveryId) {
        Delivery delivery = deliveryRepository.findByIdForUpdate(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Delivery record not found."));

        if (delivery.getAssignedRider() != null
                || (delivery.getStatus() != DeliveryStatus.WAITING_FOR_RIDER
                && delivery.getStatus() != DeliveryStatus.REASSIGNMENT_REQUIRED)) {
            throw new BusinessRuleException("This order is no longer available.");
        }

        if (attemptRepository.findFirstByDeliveryIdAndRiderIdAndStatusOrderByIdDesc(
                delivery.getId(), rider.getId(), AssignmentAttemptStatus.REJECTED).isEmpty()) {
            Instant now = Instant.now();
            BigDecimal distanceKm = distanceCalculator.estimateRiderToPharmacyKm(rider, delivery.getPharmacy());
            attemptRepository.save(DeliveryAssignmentAttempt.builder()
                    .delivery(delivery)
                    .rider(rider)
                    .attemptNumber(delivery.getAssignmentAttempts() + 1)
                    .status(AssignmentAttemptStatus.REJECTED)
                    .distanceKm(distanceKm)
                    .offeredAt(now)
                    .respondedAt(now)
                    .rejectionReason("Cancelled by rider")
                    .build());

            recordDeliveryEvent(
                    delivery,
                    "RIDER_DECLINED_OPEN_PICKUP",
                    delivery.getStatus(),
                    delivery.getStatus(),
                    rider.getUser().getId(),
                    "RIDER",
                    rider.getUser().getFullName(),
                    "Rider " + rider.getUser().getFullName() + " declined open pickup for " + delivery.getOrder().getOrderNumber()
            );
        }
    }

    @Transactional
    public Delivery assignSpecificRiderByAdmin(Long adminUserId, Long deliveryId, Long riderId, String notes) {
        Delivery delivery = deliveryRepository.findByIdForUpdate(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Delivery record not found."));
        if (delivery.getStatus() == DeliveryStatus.DELIVERED) {
            throw new BusinessRuleException("Completed deliveries cannot be reassigned.");
        }
        Rider rider = riderRepository.findById(riderId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider not found."));
        if (rider.getVerificationStatus() != VerificationStatus.APPROVED
                || rider.getUser().getAccountStatus() != AccountStatus.ACTIVE) {
            throw new BusinessRuleException("Target rider must be verified and active.");
        }

        Order order = delivery.getOrder();
        Rider previousRider = delivery.getAssignedRider();
        if (previousRider != null && !previousRider.getId().equals(rider.getId())) {
            for (AssignmentAttemptStatus activeStatus : List.of(AssignmentAttemptStatus.OFFERED, AssignmentAttemptStatus.ACCEPTED)) {
                attemptRepository.findFirstByDeliveryIdAndRiderIdAndStatusOrderByIdDesc(
                        delivery.getId(), previousRider.getId(), activeStatus
                ).ifPresent(prevAttempt -> {
                    prevAttempt.setStatus(AssignmentAttemptStatus.REASSIGNED);
                    prevAttempt.setRespondedAt(Instant.now());
                    prevAttempt.setRejectionReason("Reassigned by administrator");
                    attemptRepository.save(prevAttempt);
                });
            }
        }

        BigDecimal distanceKm = distanceCalculator.estimateRiderToPharmacyKm(rider, delivery.getPharmacy());
        Delivery updated = applyRiderAssignment(
                delivery,
                order,
                rider,
                distanceKm,
                BigDecimal.ZERO,
                adminUserId,
                "ADMIN",
                "Operations Admin",
                notes != null && !notes.isBlank() ? notes.trim() : "Manually assigned by administrator"
        );

        if (previousRider != null
                && !previousRider.getId().equals(rider.getId())
                && previousRider.getAvailabilityStatus() == RiderAvailabilityStatus.ON_DELIVERY) {
            long remaining = deliveryRepository.countByAssignedRiderIdAndStatusIn(
                    previousRider.getId(), RiderService.ACTIVE_WORKLOAD_STATUSES
            );
            if (remaining == 0) {
                previousRider.setAvailabilityStatus(RiderAvailabilityStatus.ONLINE);
                riderRepository.save(previousRider);
            }
        }
        return updated;
    }

    @Scheduled(fixedDelayString = "${app.delivery.timeout-sweep-interval-ms:30000}")
    @Transactional
    public int expireTimedOutAssignments() {
        Instant now = Instant.now();
        List<Delivery> expired = deliveryRepository.findExpiredAssignedDeliveries(now);
        int processed = 0;

        for (Delivery item : expired) {
            Delivery delivery = deliveryRepository.findByIdForUpdate(item.getId()).orElse(null);
            if (delivery == null || delivery.getStatus() != DeliveryStatus.ASSIGNED) {
                continue;
            }
            if (delivery.getAssignmentExpiresAt() == null || !delivery.getAssignmentExpiresAt().isBefore(now)) {
                continue;
            }

            Rider previousRider = delivery.getAssignedRider();
            if (previousRider != null) {
                attemptRepository.findFirstByDeliveryIdAndRiderIdAndStatusOrderByIdDesc(
                        delivery.getId(), previousRider.getId(), AssignmentAttemptStatus.OFFERED
                ).ifPresent(attempt -> {
                    attempt.setStatus(AssignmentAttemptStatus.TIMED_OUT);
                    attempt.setRespondedAt(now);
                    attempt.setRejectionReason("Acceptance timeout exceeded");
                    attemptRepository.save(attempt);
                });
            }

            DeliveryStatus prevStatus = delivery.getStatus();
            delivery.setAssignedRider(null);
            delivery.setStatus(DeliveryStatus.REASSIGNMENT_REQUIRED);
            delivery.setAssignmentExpiresAt(null);
            deliveryRepository.save(delivery);

            Order order = delivery.getOrder();
            if (order.getStatus() == OrderStatus.RIDER_ASSIGNED) {
                order.setStatus(OrderStatus.READY_FOR_PICKUP);
                order.setDeliveryAssignmentStatus(DeliveryAssignmentStatus.AWAITING_PICKUP);
                orderRepository.save(order);
            }

            recordDeliveryEvent(
                    delivery,
                    "ASSIGNMENT_TIMED_OUT",
                    prevStatus,
                    DeliveryStatus.REASSIGNMENT_REQUIRED,
                    null,
                    "SYSTEM",
                    "Auto Dispatcher",
                    previousRider != null
                            ? "Rider " + previousRider.getUser().getFullName() + " did not accept before timeout."
                            : "Rider assignment timed out."
            );

            assignBestAvailableRider(delivery, order, null);
            processed++;
        }

        return processed;
    }

    public Delivery assignBestAvailableRider(Delivery delivery, Order order, Long excludeRiderId) {
        Set<Long> excludedIds = new HashSet<>(attemptRepository.findDeclinedOrTimedOutRiderIds(delivery.getId()));
        if (excludeRiderId != null) {
            excludedIds.add(excludeRiderId);
        }

        List<Rider> onlineRiders = riderRepository.findAllEligibleOnlineRiders();
        if (onlineRiders.isEmpty()) {
            return markPendingNoRider(delivery, order);
        }

        List<Long> riderIds = onlineRiders.stream().map(Rider::getId).toList();
        Map<Long, List<RiderDeliveryZone>> zonesByRider = new HashMap<>();
        for (RiderDeliveryZone zone : zoneRepository.findByRiderIdInAndActiveTrue(riderIds)) {
            zonesByRider.computeIfAbsent(zone.getRider().getId(), k -> new java.util.ArrayList<>()).add(zone);
        }

        Map<Long, Long> workloadsByRider = new HashMap<>();
        for (Object[] row : deliveryRepository.countActiveWorkloadsByRiderIds(riderIds, RiderService.ACTIVE_WORKLOAD_STATUSES)) {
            workloadsByRider.put((Long) row[0], (Long) row[1]);
        }

        String pickupPostal = delivery.getPickupPostalCode();
        String dropPostal = delivery.getDropPostalCode();
        String pharmacyCity = delivery.getPharmacy().getCity();

        List<RankedCandidate> candidates = onlineRiders.stream()
                .filter(r -> !excludedIds.contains(r.getId()))
                .filter(r -> isZoneEligible(r, zonesByRider.getOrDefault(r.getId(), List.of()), pickupPostal, dropPostal, pharmacyCity))
                .map(r -> scoreCandidate(
                        r,
                        zonesByRider.getOrDefault(r.getId(), List.of()),
                        delivery,
                        pickupPostal,
                        workloadsByRider.getOrDefault(r.getId(), 0L)))
                .filter(c -> c != null)
                .sorted(Comparator.comparing(RankedCandidate::score)
                        .thenComparing(c -> c.distanceKm)
                        .thenComparing(c -> c.activeWorkload)
                        .thenComparing(c -> c.rider.getId()))
                .toList();

        if (candidates.isEmpty()) {
            return markPendingNoRider(delivery, order);
        }

        RankedCandidate chosen = candidates.get(0);
        return applyRiderAssignment(
                delivery,
                order,
                chosen.rider(),
                chosen.distanceKm(),
                chosen.score(),
                null,
                "SYSTEM",
                "Auto Dispatcher",
                "Auto-assigned best ranked rider (distance=" + chosen.distanceKm() + " km, active workload=" + chosen.activeWorkload() + ")"
        );
    }

    private Delivery createDeliveryRecord(Order order, String eventNotes) {
        String ref = "DLV-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        Delivery delivery = Delivery.builder()
                .deliveryReference(ref)
                .order(order)
                .pharmacy(order.getPharmacy())
                .customer(order.getCustomer())
                .status(DeliveryStatus.WAITING_FOR_RIDER)
                .pickupPostalCode(order.getPharmacy().getPostalCode())
                .dropPostalCode(order.getShippingPostalCode())
                .maxOtpAttempts(deliveryProperties.getMaxOtpAttempts())
                .build();
        delivery = deliveryRepository.save(delivery);
        recordDeliveryEvent(
                delivery,
                "DELIVERY_CREATED",
                null,
                DeliveryStatus.WAITING_FOR_RIDER,
                null,
                "SYSTEM",
                "Medexa Dispatch",
                eventNotes
        );
        return delivery;
    }

    private boolean isZoneEligible(
            Rider rider,
            List<RiderDeliveryZone> zones,
            String pickupPostal,
            String dropPostal,
            String pharmacyCity) {
        if (!zones.isEmpty()) {
            return zones.stream().anyMatch(z ->
                    z.getPostalCode().equalsIgnoreCase(pickupPostal)
                            || z.getPostalCode().equalsIgnoreCase(dropPostal)
            );
        }
        return rider.getServiceCity() != null && pharmacyCity != null
                && rider.getServiceCity().equalsIgnoreCase(pharmacyCity.trim());
    }

    private RankedCandidate scoreCandidate(
            Rider rider,
            List<RiderDeliveryZone> zones,
            Delivery delivery,
            String pickupPostal,
            long activeWorkload) {
        if (activeWorkload >= MAX_ACTIVE_DELIVERIES_PER_RIDER) {
            return null;
        }

        BigDecimal distanceKm = distanceCalculator.estimateRiderToPharmacyKm(rider, delivery.getPharmacy());
        if (distanceKm.doubleValue() > deliveryProperties.getMaxDistanceKm()) {
            return null;
        }

        int zonePriority = zones.stream()
                .filter(z -> z.getPostalCode().equalsIgnoreCase(pickupPostal))
                .mapToInt(RiderDeliveryZone::getPriorityOrder)
                .min()
                .orElse(3);

        double scoreValue = (distanceKm.doubleValue() * deliveryProperties.getDistanceWeight())
                + (activeWorkload * deliveryProperties.getWorkloadWeight())
                + (zonePriority * 0.5);

        return new RankedCandidate(
                rider,
                distanceKm,
                activeWorkload,
                BigDecimal.valueOf(scoreValue).setScale(4, RoundingMode.HALF_UP)
        );
    }

    private Delivery applyRiderAssignment(
            Delivery delivery,
            Order order,
            Rider rider,
            BigDecimal distanceKm,
            BigDecimal rankingScore,
            Long actorUserId,
            String actorRole,
            String actorName,
            String notes) {
        Instant now = Instant.now();
        Instant expiresAt = now.plus(deliveryProperties.getAcceptanceTimeoutSeconds(), ChronoUnit.SECONDS);

        DeliveryStatus prev = delivery.getStatus();
        int nextAttemptNum = delivery.getAssignmentAttempts() + 1;

        delivery.setAssignedRider(rider);
        delivery.setStatus(DeliveryStatus.ASSIGNED);
        delivery.setDistanceKm(distanceKm);
        delivery.setAssignmentAttempts(nextAttemptNum);
        delivery.setAssignedAt(now);
        delivery.setAssignmentExpiresAt(expiresAt);
        delivery.setAcceptedAt(null);
        delivery.setFailureReason(null);

        delivery.setRiderEarningAmount(computeEarningAmount(rider, distanceKm));

        delivery = deliveryRepository.save(delivery);

        attemptRepository.save(DeliveryAssignmentAttempt.builder()
                .delivery(delivery)
                .rider(rider)
                .attemptNumber(nextAttemptNum)
                .status(AssignmentAttemptStatus.OFFERED)
                .distanceKm(distanceKm)
                .rankingScore(rankingScore)
                .offeredAt(now)
                .expiresAt(expiresAt)
                .build());

        recordDeliveryEvent(
                delivery,
                "RIDER_ASSIGNED",
                prev,
                DeliveryStatus.ASSIGNED,
                actorUserId,
                actorRole,
                actorName,
                notes + " (Rider: " + rider.getUser().getFullName() + ", expires " + expiresAt + ")"
        );

        markOrderRiderAssigned(
                order,
                rider,
                actorUserId,
                actorRole,
                actorName,
                "Rider " + rider.getUser().getFullName() + " assigned for pickup"
        );

        notificationService.sendAndEmail(
                rider.getUser().getId(),
                NotificationType.DELIVERY_ASSIGNED,
                "New Delivery Assignment",
                "You have been assigned delivery " + delivery.getDeliveryReference() + " for order " + order.getOrderNumber() + ".",
                "DELIVERY",
                delivery.getId()
        );
        notificationService.sendAndEmail(
                order.getCustomer().getId(),
                NotificationType.DELIVERY_ASSIGNED,
                "Rider Assigned",
                "Rider " + rider.getUser().getFullName() + " has been assigned to deliver order " + order.getOrderNumber() + ".",
                "DELIVERY",
                delivery.getId()
        );

        return delivery;
    }

    private BigDecimal computeEarningAmount(Rider rider, BigDecimal distanceKm) {
        BigDecimal baseFee = rider.getBaseFeePerDelivery() != null
                ? rider.getBaseFeePerDelivery()
                : deliveryProperties.getDefaultBaseFee();
        BigDecimal distanceBonus = distanceKm.multiply(deliveryProperties.getPerKmFee()).setScale(2, RoundingMode.HALF_UP);
        return baseFee.add(distanceBonus);
    }

    private void markOrderRiderAssigned(
            Order order,
            Rider rider,
            Long actorUserId,
            String actorRole,
            String actorName,
            String notes) {
        OrderStatus prevOrderStatus = order.getStatus();
        if (prevOrderStatus == OrderStatus.READY_FOR_PICKUP) {
            order.setStatus(OrderStatus.RIDER_ASSIGNED);
            order.setDeliveryAssignmentStatus(DeliveryAssignmentStatus.AWAITING_PICKUP);
            orderRepository.save(order);
            orderStatusHistoryRepository.save(OrderStatusHistory.builder()
                    .order(order)
                    .previousStatus(prevOrderStatus)
                    .newStatus(OrderStatus.RIDER_ASSIGNED)
                    .actorUserId(actorUserId)
                    .actorRole(actorRole)
                    .actorName(actorName)
                    .notes(notes)
                    .build());
        }
    }

    private Delivery markPendingNoRider(Delivery delivery, Order order) {
        DeliveryStatus prev = delivery.getStatus();
        DeliveryStatus target = delivery.getAssignmentAttempts() > 0
                ? DeliveryStatus.REASSIGNMENT_REQUIRED
                : DeliveryStatus.WAITING_FOR_RIDER;
        delivery.setAssignedRider(null);
        delivery.setStatus(target);
        delivery.setAssignmentExpiresAt(null);
        deliveryRepository.save(delivery);

        if (order.getStatus() == OrderStatus.RIDER_ASSIGNED) {
            order.setStatus(OrderStatus.READY_FOR_PICKUP);
            order.setDeliveryAssignmentStatus(DeliveryAssignmentStatus.AWAITING_PICKUP);
            orderRepository.save(order);
        }

        if (prev != target) {
            recordDeliveryEvent(
                    delivery,
                    "AWAITING_AVAILABLE_RIDER",
                    prev,
                    target,
                    null,
                    "SYSTEM",
                    "Auto Dispatcher",
                    "No eligible verified online rider available in zone; keeping order ready in pending dispatch queue."
            );
        }
        return delivery;
    }

    public void recordDeliveryEvent(
            Delivery delivery,
            String eventType,
            DeliveryStatus prev,
            DeliveryStatus next,
            Long actorUserId,
            String actorRole,
            String actorName,
            String notes) {
        eventRepository.save(DeliveryEvent.builder()
                .delivery(delivery)
                .eventType(eventType)
                .previousStatus(prev)
                .newStatus(next)
                .actorUserId(actorUserId)
                .actorRole(actorRole)
                .actorName(actorName)
                .notes(notes)
                .latitude(delivery.getRiderLat())
                .longitude(delivery.getRiderLng())
                .createdAt(Instant.now())
                .build());
    }

    private record RankedCandidate(
            Rider rider,
            BigDecimal distanceKm,
            long activeWorkload,
            BigDecimal score
    ) {
    }
}
