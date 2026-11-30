package com.medexa.admin.service;

import com.medexa.admin.dto.AdminDtos.DashboardStatsResponse;
import com.medexa.delivery.DeliveryRepository;
import com.medexa.delivery.DeliveryStatus;
import com.medexa.medicine.MedicineApprovalStatus;
import com.medexa.medicine.MedicineRepository;
import com.medexa.order.OrderRepository;
import com.medexa.order.OrderStatus;
import com.medexa.payment.PaymentRepository;
import com.medexa.payment.PaymentStatus;
import com.medexa.payout.PayoutStatus;
import com.medexa.payout.PharmacyPayoutRepository;
import com.medexa.pharmacy.PharmacyRepository;
import com.medexa.pharmacy.VerificationStatus;
import com.medexa.prescription.PrescriptionRepository;
import com.medexa.prescription.PrescriptionStatus;
import com.medexa.refund.RefundRecordRepository;
import com.medexa.refund.RefundRecordStatus;
import com.medexa.rider.RiderMonthlyStatementRepository;
import com.medexa.rider.RiderRepository;
import com.medexa.rider.RiderStatementStatus;
import com.medexa.user.UserRepository;
import com.medexa.user.UserRole;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminDashboardService {

    private static final int LOW_STOCK_THRESHOLD = 10;

    private static final List<OrderStatus> ACTIVE_ORDER_STATUSES = List.of(
            OrderStatus.PLACED,
            OrderStatus.PHARMACY_ACCEPTED,
            OrderStatus.PREPARING,
            OrderStatus.READY_FOR_PICKUP,
            OrderStatus.RIDER_ASSIGNED,
            OrderStatus.OUT_FOR_DELIVERY
    );

    private static final List<DeliveryStatus> ACTIVE_DELIVERY_STATUSES = List.of(
            DeliveryStatus.WAITING_FOR_RIDER,
            DeliveryStatus.ASSIGNED,
            DeliveryStatus.ACCEPTED,
            DeliveryStatus.PICKED_UP,
            DeliveryStatus.OUT_FOR_DELIVERY,
            DeliveryStatus.REASSIGNMENT_REQUIRED
    );

    private final UserRepository userRepository;
    private final PharmacyRepository pharmacyRepository;
    private final RiderRepository riderRepository;
    private final MedicineRepository medicineRepository;
    private final PrescriptionRepository prescriptionRepository;
    private final OrderRepository orderRepository;
    private final DeliveryRepository deliveryRepository;
    private final PaymentRepository paymentRepository;
    private final RefundRecordRepository refundRecordRepository;
    private final PharmacyPayoutRepository pharmacyPayoutRepository;
    private final RiderMonthlyStatementRepository riderMonthlyStatementRepository;

    @Transactional(readOnly = true)
    public DashboardStatsResponse getStats() {
        return new DashboardStatsResponse(
                userRepository.count(),
                userRepository.countByRole(UserRole.CUSTOMER),
                pharmacyRepository.count(),
                pharmacyRepository.countByVerificationStatus(VerificationStatus.APPROVED),
                pharmacyRepository.countByVerificationStatus(VerificationStatus.PENDING_VERIFICATION),
                pharmacyRepository.countByVerificationStatus(VerificationStatus.SUSPENDED),
                riderRepository.count(),
                riderRepository.countByVerificationStatus(VerificationStatus.APPROVED),
                riderRepository.countByVerificationStatus(VerificationStatus.PENDING_VERIFICATION),
                medicineRepository.count(),
                medicineRepository.countByApprovalStatus(MedicineApprovalStatus.APPROVED),
                medicineRepository.countByApprovalStatus(MedicineApprovalStatus.PENDING_APPROVAL),
                medicineRepository.countByActiveTrueAndTotalAvailableQuantityLessThanEqual(LOW_STOCK_THRESHOLD),
                prescriptionRepository.count(),
                prescriptionRepository.countByStatus(PrescriptionStatus.PENDING_REVIEW),
                orderRepository.count(),
                orderRepository.countByStatus(OrderStatus.PLACED),
                orderRepository.countByStatusIn(ACTIVE_ORDER_STATUSES),
                orderRepository.countByStatus(OrderStatus.DELIVERED),
                orderRepository.countByStatus(OrderStatus.CANCELLED),
                scaleAmount(orderRepository.sumPaidGrandTotal()),
                scaleAmount(orderRepository.sumDeliveredPlatformCommission()),
                deliveryRepository.countByStatusIn(ACTIVE_DELIVERY_STATUSES),
                deliveryRepository.countByStatus(DeliveryStatus.DELIVERED),
                deliveryRepository.countByStatus(DeliveryStatus.FAILED),
                paymentRepository.countByStatus(PaymentStatus.CAPTURED),
                scaleAmount(paymentRepository.sumCapturedPaymentAmount()),
                refundRecordRepository.countByStatus(RefundRecordStatus.REQUESTED),
                refundRecordRepository.countByStatus(RefundRecordStatus.PROCESSED),
                pharmacyPayoutRepository.countByStatus(PayoutStatus.PENDING),
                pharmacyPayoutRepository.countByStatus(PayoutStatus.APPROVED),
                scaleAmount(pharmacyPayoutRepository.sumNetPayableByStatus(PayoutStatus.PENDING)),
                scaleAmount(pharmacyPayoutRepository.sumNetPayableByStatus(PayoutStatus.PAID)),
                riderMonthlyStatementRepository.countByStatus(RiderStatementStatus.PENDING_APPROVAL),
                riderMonthlyStatementRepository.countByStatus(RiderStatementStatus.APPROVED)
        );
    }

    private BigDecimal scaleAmount(BigDecimal value) {
        return (value != null ? value : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }
}
