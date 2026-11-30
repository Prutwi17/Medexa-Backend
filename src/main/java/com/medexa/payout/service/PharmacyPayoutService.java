package com.medexa.payout.service;

import com.medexa.common.audit.AuditService;
import com.medexa.common.exception.BusinessRuleException;
import com.medexa.common.exception.ConflictException;
import com.medexa.common.exception.ResourceNotFoundException;
import com.medexa.notification.NotificationType;
import com.medexa.notification.service.NotificationService;
import com.medexa.order.Order;
import com.medexa.order.OrderPaymentStatus;
import com.medexa.order.OrderRepository;
import com.medexa.order.OrderStatus;
import com.medexa.payout.PayoutStatus;
import com.medexa.payout.PharmacyPayout;
import com.medexa.payout.PharmacyPayoutRepository;
import com.medexa.payout.dto.PayoutDtos.ApprovePayoutRequest;
import com.medexa.payout.dto.PayoutDtos.GeneratePayoutRequest;
import com.medexa.payout.dto.PayoutDtos.MarkPayoutPaidRequest;
import com.medexa.payout.dto.PayoutDtos.PayoutResponse;
import com.medexa.pharmacy.Pharmacy;
import com.medexa.pharmacy.PharmacyRepository;
import com.medexa.refund.RefundRecordRepository;
import com.medexa.refund.RefundRecordStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PharmacyPayoutService {

    private final PharmacyPayoutRepository payoutRepository;
    private final PharmacyRepository pharmacyRepository;
    private final OrderRepository orderRepository;
    private final RefundRecordRepository refundRecordRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;

    @Value("${app.payout.default-commission-percent:10.00}")
    private BigDecimal defaultCommissionPercent;

    @Transactional
    public PayoutResponse generatePayout(Long adminUserId, GeneratePayoutRequest request) {
        if (request.periodEnd().isBefore(request.periodStart())) {
            throw new BusinessRuleException("Payout period end date cannot be before period start date.");
        }

        Pharmacy pharmacy = pharmacyRepository.findById(request.pharmacyId())
                .orElseThrow(() -> new ResourceNotFoundException("Pharmacy not found."));

        if (payoutRepository.existsOverlappingActivePayout(
                pharmacy.getId(), request.periodStart(), request.periodEnd())) {
            throw new ConflictException(
                    "An active payout already covers all or part of this period for the pharmacy.");
        }

        Instant startInstant = request.periodStart().atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant endExclusiveInstant = request.periodEnd().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        List<Order> orders = orderRepository.findForPayoutCalculation(
                pharmacy.getId(),
                OrderStatus.DELIVERED,
                OrderPaymentStatus.PAID,
                startInstant,
                endExclusiveInstant
        );

        BigDecimal totalSales = BigDecimal.ZERO;
        BigDecimal totalCommission = BigDecimal.ZERO;
        BigDecimal totalOrderPayout = BigDecimal.ZERO;

        for (Order order : orders) {
            BigDecimal grandTotal = zeroIfNull(order.getGrandTotal());
            totalSales = totalSales.add(grandTotal);

            BigDecimal orderCommission = zeroIfNull(order.getPlatformCommissionAmount());
            BigDecimal orderPayout = zeroIfNull(order.getPharmacyPayoutAmount());

            if (orderCommission.compareTo(BigDecimal.ZERO) == 0
                    && orderPayout.compareTo(BigDecimal.ZERO) == 0
                    && grandTotal.compareTo(BigDecimal.ZERO) > 0) {
                orderCommission = grandTotal
                        .multiply(defaultCommissionPercent)
                        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
                orderPayout = grandTotal.subtract(orderCommission).setScale(2, RoundingMode.HALF_UP);
            }

            totalCommission = totalCommission.add(orderCommission);
            totalOrderPayout = totalOrderPayout.add(orderPayout);
        }

        BigDecimal refundAdjustments = zeroIfNull(refundRecordRepository.sumRefundsForPharmacyInPeriod(
                pharmacy.getId(),
                RefundRecordStatus.PROCESSED,
                startInstant,
                endExclusiveInstant
        ));

        BigDecimal netPayable = totalOrderPayout.subtract(refundAdjustments)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        PharmacyPayout payout = PharmacyPayout.builder()
                .payoutReference(generateReference())
                .pharmacy(pharmacy)
                .periodStart(request.periodStart())
                .periodEnd(request.periodEnd())
                .totalSales(totalSales.setScale(2, RoundingMode.HALF_UP))
                .platformCommission(totalCommission.setScale(2, RoundingMode.HALF_UP))
                .refundAdjustments(refundAdjustments.setScale(2, RoundingMode.HALF_UP))
                .netPayable(netPayable)
                .status(PayoutStatus.PENDING)
                .notes(request.notes())
                .build();

        PharmacyPayout saved = payoutRepository.save(payout);

        notificationService.send(
                pharmacy.getUser().getId(),
                NotificationType.GENERAL,
                "Pharmacy Payout Generated",
                "Payout " + saved.getPayoutReference() + " for " + request.periodStart() + " to "
                        + request.periodEnd() + " (net payable: ₹" + netPayable + ") is pending approval.",
                "PHARMACY_PAYOUT",
                saved.getId()
        );

        auditService.log(
                adminUserId,
                "ADMIN",
                null,
                "PHARMACY_PAYOUT_GENERATED",
                "PHARMACY_PAYOUT",
                saved.getId(),
                "Generated payout " + saved.getPayoutReference() + " for pharmacy " + pharmacy.getId()
                        + " net=" + netPayable,
                null
        );

        return PayoutResponse.from(saved);
    }

    @Transactional
    public PayoutResponse approvePayout(Long adminUserId, Long payoutId, ApprovePayoutRequest request) {
        PharmacyPayout payout = payoutRepository.findById(payoutId)
                .orElseThrow(() -> new ResourceNotFoundException("Pharmacy payout not found."));

        if (payout.getStatus() != PayoutStatus.PENDING) {
            throw new BusinessRuleException("Only pending payouts can be approved or rejected.");
        }

        boolean approved = Boolean.TRUE.equals(request.approved());
        payout.setStatus(approved ? PayoutStatus.APPROVED : PayoutStatus.REJECTED);
        payout.setApprovedBy(adminUserId);
        payout.setApprovedAt(Instant.now());
        if (request.notes() != null && !request.notes().isBlank()) {
            payout.setNotes(request.notes().trim());
        }

        PharmacyPayout saved = payoutRepository.save(payout);

        notificationService.send(
                saved.getPharmacy().getUser().getId(),
                NotificationType.GENERAL,
                approved ? "Pharmacy Payout Approved" : "Pharmacy Payout Rejected",
                "Payout " + saved.getPayoutReference() + " was "
                        + (approved ? "approved." : "rejected."),
                "PHARMACY_PAYOUT",
                saved.getId()
        );

        auditService.log(
                adminUserId,
                "ADMIN",
                null,
                approved ? "PHARMACY_PAYOUT_APPROVED" : "PHARMACY_PAYOUT_REJECTED",
                "PHARMACY_PAYOUT",
                saved.getId(),
                "Payout " + saved.getPayoutReference() + " -> " + saved.getStatus().name(),
                null
        );

        return PayoutResponse.from(saved);
    }

    @Transactional
    public PayoutResponse markPaid(Long adminUserId, Long payoutId, MarkPayoutPaidRequest request) {
        PharmacyPayout payout = payoutRepository.findById(payoutId)
                .orElseThrow(() -> new ResourceNotFoundException("Pharmacy payout not found."));

        if (payout.getStatus() != PayoutStatus.APPROVED) {
            throw new BusinessRuleException("Only approved payouts can be marked as paid.");
        }
        if (request.paymentReference() == null || request.paymentReference().isBlank()) {
            throw new BusinessRuleException("Payment reference is required to mark a payout as paid.");
        }

        payout.setStatus(PayoutStatus.PAID);
        payout.setPaymentReference(request.paymentReference().trim());
        payout.setPaymentMethod(
                request.paymentMethod() != null && !request.paymentMethod().isBlank()
                        ? request.paymentMethod().trim()
                        : "BANK_TRANSFER"
        );
        payout.setPaidAt(Instant.now());
        if (request.notes() != null && !request.notes().isBlank()) {
            payout.setNotes(request.notes().trim());
        }

        PharmacyPayout saved = payoutRepository.save(payout);

        notificationService.send(
                saved.getPharmacy().getUser().getId(),
                NotificationType.GENERAL,
                "Pharmacy Payout Settled",
                "Payout " + saved.getPayoutReference() + " (₹" + saved.getNetPayable()
                        + ") has been marked PAID. Reference: " + saved.getPaymentReference(),
                "PHARMACY_PAYOUT",
                saved.getId()
        );

        auditService.log(
                adminUserId,
                "ADMIN",
                null,
                "PHARMACY_PAYOUT_PAID",
                "PHARMACY_PAYOUT",
                saved.getId(),
                "Marked payout " + saved.getPayoutReference() + " PAID ref=" + saved.getPaymentReference(),
                null
        );

        return PayoutResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public Page<PayoutResponse> listForPharmacy(Long pharmacyUserId, PayoutStatus status, Pageable pageable) {
        Pharmacy pharmacy = pharmacyRepository.findByUserId(pharmacyUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Pharmacy profile not found."));
        Page<PharmacyPayout> page = status != null
                ? payoutRepository.findByPharmacyIdAndStatusOrderByCreatedAtDesc(pharmacy.getId(), status, pageable)
                : payoutRepository.findByPharmacyIdOrderByCreatedAtDesc(pharmacy.getId(), pageable);
        return page.map(PayoutResponse::from);
    }

    @Transactional(readOnly = true)
    public PayoutResponse getForPharmacy(Long pharmacyUserId, Long payoutId) {
        Pharmacy pharmacy = pharmacyRepository.findByUserId(pharmacyUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Pharmacy profile not found."));
        PharmacyPayout payout = payoutRepository.findByIdAndPharmacyId(payoutId, pharmacy.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Pharmacy payout not found."));
        return PayoutResponse.from(payout);
    }

    @Transactional(readOnly = true)
    public Page<PayoutResponse> listForAdmin(Long pharmacyId, PayoutStatus status, Pageable pageable) {
        return payoutRepository.findForAdmin(pharmacyId, status, pageable)
                .map(PayoutResponse::from);
    }

    @Transactional(readOnly = true)
    public PayoutResponse getForAdmin(Long payoutId) {
        PharmacyPayout payout = payoutRepository.findById(payoutId)
                .orElseThrow(() -> new ResourceNotFoundException("Pharmacy payout not found."));
        return PayoutResponse.from(payout);
    }

    private BigDecimal zeroIfNull(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private String generateReference() {
        return "POUT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12)
                .toUpperCase(Locale.ROOT);
    }
}
