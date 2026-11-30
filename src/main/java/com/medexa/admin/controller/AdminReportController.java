package com.medexa.admin.controller;

import com.medexa.admin.service.ReportService;
import com.medexa.common.api.ApiResponse;
import com.medexa.config.OpenApiConfig;
import com.medexa.order.OrderStatus;
import com.medexa.payment.PaymentStatus;
import com.medexa.payout.PayoutStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/reports")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Admin Reports", description = "Operational, financial, inventory, and delivery reports (JSON and CSV)")
public class AdminReportController {

    private static final MediaType TEXT_CSV = MediaType.parseMediaType("text/csv; charset=UTF-8");

    private final ReportService reportService;

    @GetMapping("/orders")
    @Operation(summary = "Orders report (JSON or text/csv)")
    public ResponseEntity<Object> orders(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) OrderStatus status,
            @RequestParam(required = false) Long pharmacyId,
            @RequestParam(defaultValue = "json") String format,
            @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String acceptHeader) {
        return respond(
                format,
                acceptHeader,
                "orders-report.csv",
                "Orders report generated.",
                () -> reportService.exportOrdersCsv(from, to, status, pharmacyId),
                () -> reportService.getOrdersReport(from, to, status, pharmacyId)
        );
    }

    @GetMapping("/sales")
    @Operation(summary = "Sales breakdown by pharmacy (JSON or text/csv)")
    public ResponseEntity<Object> sales(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "json") String format,
            @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String acceptHeader) {
        return respond(
                format,
                acceptHeader,
                "sales-report.csv",
                "Sales report generated.",
                () -> reportService.exportSalesCsv(from, to),
                () -> reportService.getSalesReport(from, to)
        );
    }

    @GetMapping("/inventory")
    @Operation(summary = "Medicine inventory stock report (JSON or text/csv)")
    public ResponseEntity<Object> inventory(
            @RequestParam(defaultValue = "json") String format,
            @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String acceptHeader) {
        return respond(
                format,
                acceptHeader,
                "inventory-report.csv",
                "Inventory report generated.",
                reportService::exportInventoryCsv,
                reportService::getInventoryReport
        );
    }

    @GetMapping("/expired-batches")
    @Operation(summary = "Expired or expiring medicine batches report (JSON or text/csv)")
    public ResponseEntity<Object> expiredBatches(
            @RequestParam(defaultValue = "30") int withinDays,
            @RequestParam(defaultValue = "json") String format,
            @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String acceptHeader) {
        return respond(
                format,
                acceptHeader,
                "expired-batches-report.csv",
                "Expired batches report generated.",
                () -> reportService.exportExpiredBatchesCsv(withinDays),
                () -> reportService.getExpiredBatchesReport(withinDays)
        );
    }

    @GetMapping("/payouts")
    @Operation(summary = "Pharmacy payouts report (JSON or text/csv)")
    public ResponseEntity<Object> payouts(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) PayoutStatus status,
            @RequestParam(defaultValue = "json") String format,
            @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String acceptHeader) {
        return respond(
                format,
                acceptHeader,
                "payouts-report.csv",
                "Payouts report generated.",
                () -> reportService.exportPayoutsCsv(from, to, status),
                () -> reportService.getPayoutsReport(from, to, status)
        );
    }

    @GetMapping("/earnings")
    @Operation(summary = "Rider per-delivery earnings report (JSON or text/csv)")
    public ResponseEntity<Object> earnings(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "json") String format,
            @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String acceptHeader) {
        return respond(
                format,
                acceptHeader,
                "rider-earnings-report.csv",
                "Rider earnings report generated.",
                () -> reportService.exportEarningsCsv(from, to),
                () -> reportService.getEarningsReport(from, to)
        );
    }

    @GetMapping("/payments")
    @Operation(summary = "Payment transactions report (JSON or text/csv)")
    public ResponseEntity<Object> payments(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) PaymentStatus status,
            @RequestParam(defaultValue = "json") String format,
            @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String acceptHeader) {
        return respond(
                format,
                acceptHeader,
                "payments-report.csv",
                "Payments report generated.",
                () -> reportService.exportPaymentsCsv(from, to, status),
                () -> reportService.getPaymentsReport(from, to, status)
        );
    }

    @GetMapping("/delivery-performance")
    @Operation(summary = "Rider delivery SLA and completion performance report (JSON or text/csv)")
    public ResponseEntity<Object> deliveryPerformance(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "json") String format,
            @RequestHeader(value = HttpHeaders.ACCEPT, required = false) String acceptHeader) {
        return respond(
                format,
                acceptHeader,
                "delivery-performance-report.csv",
                "Delivery performance report generated.",
                () -> reportService.exportDeliveryPerformanceCsv(from, to),
                () -> reportService.getDeliveryPerformanceReport(from, to)
        );
    }

    private ResponseEntity<Object> respond(
            String format,
            String acceptHeader,
            String csvFilename,
            String jsonMessage,
            Supplier<String> csvSupplier,
            Supplier<Object> jsonSupplier) {
        boolean wantsCsv = "csv".equalsIgnoreCase(format)
                || (acceptHeader != null && acceptHeader.toLowerCase().contains("text/csv"));
        if (wantsCsv) {
            return ResponseEntity.ok()
                    .contentType(TEXT_CSV)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + csvFilename + "\"")
                    .header("X-Content-Type-Options", "nosniff")
                    .body(csvSupplier.get());
        }
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(ApiResponse.ok(jsonMessage, jsonSupplier.get()));
    }
}
