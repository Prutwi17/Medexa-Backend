package com.medexa.admin.service;

import com.medexa.delivery.Delivery;
import com.medexa.delivery.DeliveryRepository;
import com.medexa.delivery.DeliveryStatus;
import com.medexa.inventory.MedicineBatch;
import com.medexa.inventory.MedicineBatchRepository;
import com.medexa.medicine.Medicine;
import com.medexa.medicine.MedicineApprovalStatus;
import com.medexa.medicine.MedicineRepository;
import com.medexa.order.Order;
import com.medexa.order.OrderPaymentStatus;
import com.medexa.order.OrderRepository;
import com.medexa.order.OrderStatus;
import com.medexa.payment.Payment;
import com.medexa.payment.PaymentRepository;
import com.medexa.payment.PaymentStatus;
import com.medexa.payout.PayoutStatus;
import com.medexa.payout.PharmacyPayout;
import com.medexa.payout.PharmacyPayoutRepository;
import com.medexa.rider.EarningStatus;
import com.medexa.rider.RiderEarning;
import com.medexa.rider.RiderEarningRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ReportService {

    private static final int LOW_STOCK_THRESHOLD = 10;

    private final OrderRepository orderRepository;
    private final MedicineRepository medicineRepository;
    private final MedicineBatchRepository medicineBatchRepository;
    private final PharmacyPayoutRepository pharmacyPayoutRepository;
    private final RiderEarningRepository riderEarningRepository;
    private final PaymentRepository paymentRepository;
    private final DeliveryRepository deliveryRepository;

    public record OrderReportRow(
            Long orderId,
            String orderNumber,
            Long pharmacyId,
            String pharmacyName,
            String customerName,
            OrderStatus status,
            OrderPaymentStatus paymentStatus,
            BigDecimal itemsSubtotal,
            BigDecimal discountAmount,
            BigDecimal deliveryFee,
            BigDecimal taxAmount,
            BigDecimal grandTotal,
            BigDecimal platformCommission,
            BigDecimal pharmacyPayout,
            Instant placedAt,
            Instant createdAt
    ) {
    }

    public record PharmacySalesRow(
            Long pharmacyId,
            String pharmacyName,
            long deliveredOrders,
            BigDecimal grossSales,
            BigDecimal platformCommission,
            BigDecimal netPharmacyShare
    ) {
    }

    public record SalesReportResponse(
            long totalDeliveredOrders,
            BigDecimal totalGrossSales,
            BigDecimal totalPlatformCommission,
            BigDecimal totalNetPharmacyShare,
            List<PharmacySalesRow> pharmacies
    ) {
    }

    public record InventoryReportRow(
            Long medicineId,
            Long pharmacyId,
            String pharmacyName,
            String categoryName,
            String medicineName,
            String brand,
            BigDecimal mrpPrice,
            BigDecimal sellingPrice,
            Integer availableQuantity,
            MedicineApprovalStatus approvalStatus,
            boolean active,
            boolean lowStock
    ) {
    }

    public record BatchExpiryReportRow(
            Long batchId,
            Long medicineId,
            String medicineName,
            Long pharmacyId,
            String pharmacyName,
            String batchNumber,
            LocalDate expiryDate,
            Integer availableQuantity,
            Integer reservedQuantity,
            boolean expired,
            boolean active
    ) {
    }

    public record PayoutReportRow(
            Long payoutId,
            String payoutReference,
            Long pharmacyId,
            String pharmacyName,
            LocalDate periodStart,
            LocalDate periodEnd,
            BigDecimal totalSales,
            BigDecimal platformCommission,
            BigDecimal refundAdjustments,
            BigDecimal netPayable,
            PayoutStatus status,
            String paymentReference,
            Instant paidAt,
            Instant createdAt
    ) {
    }

    public record RiderEarningReportRow(
            Long earningId,
            String earningReference,
            Long riderId,
            String riderName,
            String orderNumber,
            String deliveryReference,
            BigDecimal baseFee,
            BigDecimal distanceBonus,
            BigDecimal incentiveAmount,
            BigDecimal totalEarning,
            EarningStatus status,
            Instant earnedAt
    ) {
    }

    public record PaymentReportRow(
            Long paymentId,
            String paymentReference,
            String checkoutReference,
            String customerEmail,
            String gatewayProvider,
            String gatewayOrderId,
            String gatewayPaymentId,
            BigDecimal amount,
            BigDecimal refundedAmount,
            String currency,
            PaymentStatus status,
            Instant capturedAt,
            Instant createdAt
    ) {
    }

    public record RiderPerformanceRow(
            Long riderId,
            String riderName,
            long totalAssigned,
            long deliveredCount,
            long failedCount,
            double averageDeliveryMinutes,
            BigDecimal totalEarning
    ) {
    }

    public record DeliveryPerformanceReportResponse(
            long totalDeliveries,
            long deliveredCount,
            long failedCount,
            double completionRatePercent,
            double averageDeliveryMinutes,
            List<RiderPerformanceRow> riders
    ) {
    }

    @Transactional(readOnly = true)
    public List<OrderReportRow> getOrdersReport(
            Instant from,
            Instant to,
            OrderStatus status,
            Long pharmacyId) {
        return orderRepository.findOrdersForReport(from, to, status, pharmacyId).stream()
                .map(o -> new OrderReportRow(
                        o.getId(),
                        o.getOrderNumber(),
                        o.getPharmacy().getId(),
                        o.getPharmacy().getPharmacyName(),
                        o.getCustomer().getFullName(),
                        o.getStatus(),
                        o.getPaymentStatus(),
                        scale(o.getItemsSubtotal()),
                        scale(o.getDiscountAmount()),
                        scale(o.getDeliveryFee()),
                        scale(o.getTaxAmount()),
                        scale(o.getGrandTotal()),
                        scale(o.getPlatformCommissionAmount()),
                        scale(o.getPharmacyPayoutAmount()),
                        o.getPlacedAt(),
                        o.getCreatedAt()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public String exportOrdersCsv(Instant from, Instant to, OrderStatus status, Long pharmacyId) {
        List<OrderReportRow> rows = getOrdersReport(from, to, status, pharmacyId);
        StringBuilder sb = new StringBuilder();
        appendCsvRow(sb,
                "orderId", "orderNumber", "pharmacyId", "pharmacyName", "customerName",
                "status", "paymentStatus", "itemsSubtotal", "discountAmount", "deliveryFee",
                "taxAmount", "grandTotal", "platformCommission", "pharmacyPayout",
                "placedAt", "createdAt");
        for (OrderReportRow r : rows) {
            appendCsvRow(sb,
                    r.orderId(), r.orderNumber(), r.pharmacyId(), r.pharmacyName(), r.customerName(),
                    r.status(), r.paymentStatus(), r.itemsSubtotal(), r.discountAmount(), r.deliveryFee(),
                    r.taxAmount(), r.grandTotal(), r.platformCommission(), r.pharmacyPayout(),
                    r.placedAt(), r.createdAt());
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public SalesReportResponse getSalesReport(Instant from, Instant to) {
        List<Order> orders = orderRepository.findDeliveredPaidForSalesReport(from, to);
        Map<Long, SalesAccumulator> grouped = new LinkedHashMap<>();

        long totalOrders = 0;
        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalCommission = BigDecimal.ZERO;
        BigDecimal totalPayout = BigDecimal.ZERO;

        for (Order o : orders) {
            totalOrders++;
            BigDecimal gross = scale(o.getGrandTotal());
            BigDecimal commission = scale(o.getPlatformCommissionAmount());
            BigDecimal payout = scale(o.getPharmacyPayoutAmount());

            totalGross = totalGross.add(gross);
            totalCommission = totalCommission.add(commission);
            totalPayout = totalPayout.add(payout);

            SalesAccumulator acc = grouped.computeIfAbsent(
                    o.getPharmacy().getId(),
                    id -> new SalesAccumulator(id, o.getPharmacy().getPharmacyName())
            );
            acc.add(gross, commission, payout);
        }

        List<PharmacySalesRow> rows = grouped.values().stream()
                .map(SalesAccumulator::toRow)
                .toList();

        return new SalesReportResponse(
                totalOrders,
                scale(totalGross),
                scale(totalCommission),
                scale(totalPayout),
                rows
        );
    }

    @Transactional(readOnly = true)
    public String exportSalesCsv(Instant from, Instant to) {
        SalesReportResponse report = getSalesReport(from, to);
        StringBuilder sb = new StringBuilder();
        appendCsvRow(sb,
                "pharmacyId", "pharmacyName", "deliveredOrders",
                "grossSales", "platformCommission", "netPharmacyShare");
        for (PharmacySalesRow r : report.pharmacies()) {
            appendCsvRow(sb,
                    r.pharmacyId(), r.pharmacyName(), r.deliveredOrders(),
                    r.grossSales(), r.platformCommission(), r.netPharmacyShare());
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public List<InventoryReportRow> getInventoryReport() {
        return medicineRepository.findAllWithRefsForReport().stream()
                .map(m -> buildInventoryRow(m))
                .toList();
    }

    @Transactional(readOnly = true)
    public String exportInventoryCsv() {
        List<InventoryReportRow> rows = getInventoryReport();
        StringBuilder sb = new StringBuilder();
        appendCsvRow(sb,
                "medicineId", "pharmacyId", "pharmacyName", "categoryName", "medicineName",
                "brand", "mrpPrice", "sellingPrice", "availableQuantity",
                "approvalStatus", "active", "lowStock");
        for (InventoryReportRow r : rows) {
            appendCsvRow(sb,
                    r.medicineId(), r.pharmacyId(), r.pharmacyName(), r.categoryName(), r.medicineName(),
                    r.brand(), r.mrpPrice(), r.sellingPrice(), r.availableQuantity(),
                    r.approvalStatus(), r.active(), r.lowStock());
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public List<BatchExpiryReportRow> getExpiredBatchesReport(int withinDays) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate threshold = today.plusDays(Math.max(withinDays, 0));
        return medicineBatchRepository.findAllExpiringOrExpiredForReport(threshold).stream()
                .map(b -> buildBatchRow(b, today))
                .toList();
    }

    @Transactional(readOnly = true)
    public String exportExpiredBatchesCsv(int withinDays) {
        List<BatchExpiryReportRow> rows = getExpiredBatchesReport(withinDays);
        StringBuilder sb = new StringBuilder();
        appendCsvRow(sb,
                "batchId", "medicineId", "medicineName", "pharmacyId", "pharmacyName",
                "batchNumber", "expiryDate", "availableQuantity", "reservedQuantity",
                "expired", "active");
        for (BatchExpiryReportRow r : rows) {
            appendCsvRow(sb,
                    r.batchId(), r.medicineId(), r.medicineName(), r.pharmacyId(), r.pharmacyName(),
                    r.batchNumber(), r.expiryDate(), r.availableQuantity(), r.reservedQuantity(),
                    r.expired(), r.active());
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public List<PayoutReportRow> getPayoutsReport(Instant from, Instant to, PayoutStatus status) {
        return pharmacyPayoutRepository.findAllForReport(from, to, status).stream()
                .map(p -> buildPayoutRow(p))
                .toList();
    }

    @Transactional(readOnly = true)
    public String exportPayoutsCsv(Instant from, Instant to, PayoutStatus status) {
        List<PayoutReportRow> rows = getPayoutsReport(from, to, status);
        StringBuilder sb = new StringBuilder();
        appendCsvRow(sb,
                "payoutId", "payoutReference", "pharmacyId", "pharmacyName",
                "periodStart", "periodEnd", "totalSales", "platformCommission",
                "refundAdjustments", "netPayable", "status", "paymentReference",
                "paidAt", "createdAt");
        for (PayoutReportRow r : rows) {
            appendCsvRow(sb,
                    r.payoutId(), r.payoutReference(), r.pharmacyId(), r.pharmacyName(),
                    r.periodStart(), r.periodEnd(), r.totalSales(), r.platformCommission(),
                    r.refundAdjustments(), r.netPayable(), r.status(), r.paymentReference(),
                    r.paidAt(), r.createdAt());
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public List<RiderEarningReportRow> getEarningsReport(Instant from, Instant to) {
        return riderEarningRepository.findAllForReport(from, to).stream()
                .map(e -> buildEarningRow(e))
                .toList();
    }

    @Transactional(readOnly = true)
    public String exportEarningsCsv(Instant from, Instant to) {
        List<RiderEarningReportRow> rows = getEarningsReport(from, to);
        StringBuilder sb = new StringBuilder();
        appendCsvRow(sb,
                "earningId", "earningReference", "riderId", "riderName",
                "orderNumber", "deliveryReference", "baseFee", "distanceBonus",
                "incentiveAmount", "totalEarning", "status", "earnedAt");
        for (RiderEarningReportRow r : rows) {
            appendCsvRow(sb,
                    r.earningId(), r.earningReference(), r.riderId(), r.riderName(),
                    r.orderNumber(), r.deliveryReference(), r.baseFee(), r.distanceBonus(),
                    r.incentiveAmount(), r.totalEarning(), r.status(), r.earnedAt());
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public List<PaymentReportRow> getPaymentsReport(Instant from, Instant to, PaymentStatus status) {
        return paymentRepository.findAllForReport(from, to, status).stream()
                .map(p -> buildPaymentRow(p))
                .toList();
    }

    @Transactional(readOnly = true)
    public String exportPaymentsCsv(Instant from, Instant to, PaymentStatus status) {
        List<PaymentReportRow> rows = getPaymentsReport(from, to, status);
        StringBuilder sb = new StringBuilder();
        appendCsvRow(sb,
                "paymentId", "paymentReference", "checkoutReference", "customerEmail",
                "gatewayProvider", "gatewayOrderId", "gatewayPaymentId",
                "amount", "refundedAmount", "currency", "status", "capturedAt", "createdAt");
        for (PaymentReportRow r : rows) {
            appendCsvRow(sb,
                    r.paymentId(), r.paymentReference(), r.checkoutReference(), r.customerEmail(),
                    r.gatewayProvider(), r.gatewayOrderId(), r.gatewayPaymentId(),
                    r.amount(), r.refundedAmount(), r.currency(), r.status(), r.capturedAt(), r.createdAt());
        }
        return sb.toString();
    }

    @Transactional(readOnly = true)
    public DeliveryPerformanceReportResponse getDeliveryPerformanceReport(Instant from, Instant to) {
        List<Delivery> deliveries = deliveryRepository.findAllForReport(from, to);
        Map<Long, RiderPerfAccumulator> riderMap = new LinkedHashMap<>();

        long total = deliveries.size();
        long deliveredCount = 0;
        long failedCount = 0;
        long totalDurationMinutes = 0;
        long durationSampleCount = 0;

        for (Delivery d : deliveries) {
            if (d.getStatus() == DeliveryStatus.DELIVERED) {
                deliveredCount++;
            } else if (d.getStatus() == DeliveryStatus.FAILED) {
                failedCount++;
            }

            Long durationMins = computeDurationMinutes(d);
            if (durationMins != null) {
                totalDurationMinutes += durationMins;
                durationSampleCount++;
            }

            if (d.getAssignedRider() != null) {
                RiderPerfAccumulator acc = riderMap.computeIfAbsent(
                        d.getAssignedRider().getId(),
                        id -> new RiderPerfAccumulator(id, d.getAssignedRider().getUser().getFullName())
                );
                acc.add(d, durationMins);
            }
        }

        double completionRate = total > 0
                ? round2((deliveredCount * 100.0) / total)
                : 0.0;
        double avgMinutes = durationSampleCount > 0
                ? round2((double) totalDurationMinutes / durationSampleCount)
                : 0.0;

        List<RiderPerformanceRow> riderRows = riderMap.values().stream()
                .map(RiderPerfAccumulator::toRow)
                .toList();

        return new DeliveryPerformanceReportResponse(
                total,
                deliveredCount,
                failedCount,
                completionRate,
                avgMinutes,
                riderRows
        );
    }

    @Transactional(readOnly = true)
    public String exportDeliveryPerformanceCsv(Instant from, Instant to) {
        DeliveryPerformanceReportResponse report = getDeliveryPerformanceReport(from, to);
        StringBuilder sb = new StringBuilder();
        appendCsvRow(sb,
                "riderId", "riderName", "totalAssigned", "deliveredCount",
                "failedCount", "averageDeliveryMinutes", "totalEarning");
        for (RiderPerformanceRow r : report.riders()) {
            appendCsvRow(sb,
                    r.riderId(), r.riderName(), r.totalAssigned(), r.deliveredCount(),
                    r.failedCount(), r.averageDeliveryMinutes(), r.totalEarning());
        }
        return sb.toString();
    }

    private InventoryReportRow buildInventoryRow(Medicine m) {
        int qty = m.getTotalAvailableQuantity() != null ? m.getTotalAvailableQuantity() : 0;
        return new InventoryReportRow(
                m.getId(),
                m.getPharmacy() != null ? m.getPharmacy().getId() : null,
                m.getPharmacy() != null ? m.getPharmacy().getPharmacyName() : "Central Catalog",
                m.getCategory().getName(),
                m.getName(),
                m.getBrand(),
                scale(m.getMrpPrice()),
                scale(m.getSellingPrice()),
                qty,
                m.getApprovalStatus(),
                m.isActive(),
                m.isActive() && qty <= LOW_STOCK_THRESHOLD
        );
    }

    private BatchExpiryReportRow buildBatchRow(MedicineBatch b, LocalDate today) {
        return new BatchExpiryReportRow(
                b.getId(),
                b.getMedicine().getId(),
                b.getMedicine().getName(),
                b.getPharmacy().getId(),
                b.getPharmacy().getPharmacyName(),
                b.getBatchNumber(),
                b.getExpiryDate(),
                b.getAvailableQuantity(),
                b.getReservedQuantity(),
                !b.getExpiryDate().isAfter(today),
                b.isActive()
        );
    }

    private PayoutReportRow buildPayoutRow(PharmacyPayout p) {
        return new PayoutReportRow(
                p.getId(),
                p.getPayoutReference(),
                p.getPharmacy().getId(),
                p.getPharmacy().getPharmacyName(),
                p.getPeriodStart(),
                p.getPeriodEnd(),
                scale(p.getTotalSales()),
                scale(p.getPlatformCommission()),
                scale(p.getRefundAdjustments()),
                scale(p.getNetPayable()),
                p.getStatus(),
                p.getPaymentReference(),
                p.getPaidAt(),
                p.getCreatedAt()
        );
    }

    private RiderEarningReportRow buildEarningRow(RiderEarning e) {
        return new RiderEarningReportRow(
                e.getId(),
                e.getEarningReference(),
                e.getRider().getId(),
                e.getRider().getUser().getFullName(),
                e.getOrder().getOrderNumber(),
                e.getDelivery().getDeliveryReference(),
                scale(e.getBaseFee()),
                scale(e.getDistanceBonus()),
                scale(e.getIncentiveAmount()),
                scale(e.getTotalEarning()),
                e.getStatus(),
                e.getEarnedAt()
        );
    }

    private PaymentReportRow buildPaymentRow(Payment p) {
        return new PaymentReportRow(
                p.getId(),
                p.getPaymentReference(),
                p.getCheckoutSession().getCheckoutReference(),
                p.getCustomer().getEmail(),
                p.getGatewayProvider(),
                p.getGatewayOrderId(),
                p.getGatewayPaymentId(),
                scale(p.getAmount()),
                scale(p.getRefundedAmount()),
                p.getCurrency(),
                p.getStatus(),
                p.getCapturedAt(),
                p.getCreatedAt()
        );
    }

    private Long computeDurationMinutes(Delivery d) {
        if (d.getDeliveredAt() == null) {
            return null;
        }
        Instant start = d.getAcceptedAt() != null
                ? d.getAcceptedAt()
                : (d.getAssignedAt() != null ? d.getAssignedAt() : d.getCreatedAt());
        if (start == null || d.getDeliveredAt().isBefore(start)) {
            return 0L;
        }
        return Duration.between(start, d.getDeliveredAt()).toMinutes();
    }

    private void appendCsvRow(StringBuilder sb, Object... values) {
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escapeCsv(values[i]));
        }
        sb.append('\n');
    }

    private String escapeCsv(Object value) {
        if (value == null) {
            return "";
        }
        String str = String.valueOf(value);
        if (!str.isEmpty()) {
            char first = str.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                str = "'" + str;
            }
        }
        boolean needsQuotes = str.indexOf(',') >= 0
                || str.indexOf('"') >= 0
                || str.indexOf('\n') >= 0
                || str.indexOf('\r') >= 0;
        if (!needsQuotes) {
            return str;
        }
        return "\"" + str.replace("\"", "\"\"") + "\"";
    }

    private BigDecimal scale(BigDecimal value) {
        return (value != null ? value : BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    private double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private static final class SalesAccumulator {
        private final Long pharmacyId;
        private final String pharmacyName;
        private long count = 0;
        private BigDecimal gross = BigDecimal.ZERO;
        private BigDecimal commission = BigDecimal.ZERO;
        private BigDecimal payout = BigDecimal.ZERO;

        private SalesAccumulator(Long pharmacyId, String pharmacyName) {
            this.pharmacyId = pharmacyId;
            this.pharmacyName = pharmacyName;
        }

        private void add(BigDecimal orderGross, BigDecimal orderCommission, BigDecimal orderPayout) {
            this.count++;
            this.gross = this.gross.add(orderGross);
            this.commission = this.commission.add(orderCommission);
            this.payout = this.payout.add(orderPayout);
        }

        private PharmacySalesRow toRow() {
            return new PharmacySalesRow(
                    pharmacyId,
                    pharmacyName,
                    count,
                    gross.setScale(2, RoundingMode.HALF_UP),
                    commission.setScale(2, RoundingMode.HALF_UP),
                    payout.setScale(2, RoundingMode.HALF_UP)
            );
        }
    }

    private static final class RiderPerfAccumulator {
        private final Long riderId;
        private final String riderName;
        private long totalAssigned = 0;
        private long delivered = 0;
        private long failed = 0;
        private long durationSumMinutes = 0;
        private long durationSamples = 0;
        private BigDecimal earning = BigDecimal.ZERO;

        private RiderPerfAccumulator(Long riderId, String riderName) {
            this.riderId = riderId;
            this.riderName = riderName;
        }

        private void add(Delivery d, Long durationMins) {
            this.totalAssigned++;
            if (d.getStatus() == DeliveryStatus.DELIVERED) {
                this.delivered++;
            } else if (d.getStatus() == DeliveryStatus.FAILED) {
                this.failed++;
            }
            if (durationMins != null) {
                this.durationSumMinutes += durationMins;
                this.durationSamples++;
            }
            if (d.getRiderEarningAmount() != null) {
                this.earning = this.earning.add(d.getRiderEarningAmount());
            }
        }

        private RiderPerformanceRow toRow() {
            double avg = durationSamples > 0
                    ? BigDecimal.valueOf((double) durationSumMinutes / durationSamples)
                            .setScale(2, RoundingMode.HALF_UP)
                            .doubleValue()
                    : 0.0;
            return new RiderPerformanceRow(
                    riderId,
                    riderName,
                    totalAssigned,
                    delivered,
                    failed,
                    avg,
                    earning.setScale(2, RoundingMode.HALF_UP)
            );
        }
    }
}
