package com.medexa.rider.service;

import com.medexa.common.audit.AuditService;
import com.medexa.common.exception.BusinessRuleException;
import com.medexa.common.exception.ConflictException;
import com.medexa.common.exception.ResourceNotFoundException;
import com.medexa.notification.NotificationType;
import com.medexa.notification.service.NotificationService;
import com.medexa.rider.EarningStatus;
import com.medexa.rider.Rider;
import com.medexa.rider.RiderEarning;
import com.medexa.rider.RiderEarningRepository;
import com.medexa.rider.RiderMonthlyStatement;
import com.medexa.rider.RiderMonthlyStatementRepository;
import com.medexa.rider.RiderRepository;
import com.medexa.rider.RiderSalaryConfig;
import com.medexa.rider.RiderSalaryConfigRepository;
import com.medexa.rider.RiderStatementStatus;
import com.medexa.rider.dto.RiderSalaryDtos.ApproveRiderStatementRequest;
import com.medexa.rider.dto.RiderSalaryDtos.GenerateRiderStatementRequest;
import com.medexa.rider.dto.RiderSalaryDtos.MarkStatementPaidRequest;
import com.medexa.rider.dto.RiderSalaryDtos.RiderMonthlyStatementResponse;
import com.medexa.rider.dto.RiderSalaryDtos.RiderSalaryConfigRequest;
import com.medexa.rider.dto.RiderSalaryDtos.RiderSalaryConfigResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RiderSalaryService {

    private final RiderRepository riderRepository;
    private final RiderSalaryConfigRepository configRepository;
    private final RiderMonthlyStatementRepository statementRepository;
    private final RiderEarningRepository earningRepository;
    private final NotificationService notificationService;
    private final AuditService auditService;

    @Transactional
    public RiderSalaryConfigResponse configureSalary(Long adminUserId, RiderSalaryConfigRequest request) {
        Rider rider = riderRepository.findById(request.riderId())
                .orElseThrow(() -> new ResourceNotFoundException("Rider profile not found."));

        LocalDate effectiveFrom = request.effectiveFrom() != null
                ? request.effectiveFrom()
                : LocalDate.now(ZoneOffset.UTC);

        RiderSalaryConfig config = RiderSalaryConfig.builder()
                .rider(rider)
                .baseMonthlySalary(request.baseMonthlySalary().setScale(2, RoundingMode.HALF_UP))
                .perDeliveryIncentive(request.perDeliveryIncentive().setScale(2, RoundingMode.HALF_UP))
                .effectiveFrom(effectiveFrom)
                .createdBy(adminUserId)
                .createdAt(Instant.now())
                .build();

        RiderSalaryConfig saved = configRepository.save(config);

        notificationService.send(
                rider.getUser().getId(),
                NotificationType.GENERAL,
                "Salary Configuration Updated",
                "Base monthly salary: ₹" + saved.getBaseMonthlySalary()
                        + ", per-delivery incentive: ₹" + saved.getPerDeliveryIncentive()
                        + " (effective " + saved.getEffectiveFrom() + ").",
                "RIDER_SALARY_CONFIG",
                saved.getId()
        );

        auditService.log(
                adminUserId,
                "ADMIN",
                null,
                "RIDER_SALARY_CONFIG_SAVED",
                "RIDER_SALARY_CONFIG",
                saved.getId(),
                "Configured salary for rider " + rider.getId() + " base=" + saved.getBaseMonthlySalary()
                        + " incentive=" + saved.getPerDeliveryIncentive(),
                null
        );

        return RiderSalaryConfigResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<RiderSalaryConfigResponse> listConfigsForRider(Long riderId) {
        if (!riderRepository.existsById(riderId)) {
            throw new ResourceNotFoundException("Rider profile not found.");
        }
        return configRepository.findByRiderIdOrderByEffectiveFromDescIdDesc(riderId)
                .stream()
                .map(RiderSalaryConfigResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public RiderSalaryConfigResponse getOwnActiveConfig(Long riderUserId) {
        Rider rider = riderRepository.findByUserId(riderUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider profile not found."));
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        return configRepository
                .findTopByRiderIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDescIdDesc(rider.getId(), today)
                .map(RiderSalaryConfigResponse::from)
                .orElseGet(() -> new RiderSalaryConfigResponse(
                        null,
                        rider.getId(),
                        rider.getUser().getFullName(),
                        BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                        BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                        today,
                        null,
                        null
                ));
    }

    @Transactional
    public RiderMonthlyStatementResponse generateStatement(
            Long adminUserId,
            GenerateRiderStatementRequest request) {
        Rider rider = riderRepository.findById(request.riderId())
                .orElseThrow(() -> new ResourceNotFoundException("Rider profile not found."));

        if (statementRepository.existsByRiderIdAndStatementYearAndStatementMonth(
                rider.getId(), request.year(), request.month())) {
            throw new ConflictException(
                    "Monthly statement already exists for rider " + rider.getId()
                            + " for " + request.year() + "-" + String.format("%02d", request.month()) + ".");
        }

        YearMonth yearMonth = YearMonth.of(request.year(), request.month());
        Instant start = yearMonth.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant end = yearMonth.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        List<RiderEarning> earnings = earningRepository
                .findByRiderIdAndEarnedAtGreaterThanEqualAndEarnedAtLessThanOrderByEarnedAtDesc(
                        rider.getId(), start, end);

        RiderSalaryConfig config = configRepository
                .findTopByRiderIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDescIdDesc(
                        rider.getId(), yearMonth.atEndOfMonth())
                .orElse(null);

        BigDecimal baseSalary = config != null
                ? zeroIfNull(config.getBaseMonthlySalary()).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        BigDecimal perDeliveryIncentive = config != null
                ? zeroIfNull(config.getPerDeliveryIncentive()).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

        int totalDeliveries = earnings.size();
        BigDecimal deliveryEarnings = earnings.stream()
                .map(e -> zeroIfNull(e.getTotalEarning()))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        BigDecimal incentiveTotal = perDeliveryIncentive
                .multiply(BigDecimal.valueOf(totalDeliveries))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal bonus = zeroIfNull(request.bonusAmount()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal deductions = zeroIfNull(request.deductionsAmount()).setScale(2, RoundingMode.HALF_UP);

        BigDecimal netPayable = baseSalary
                .add(deliveryEarnings)
                .add(incentiveTotal)
                .add(bonus)
                .subtract(deductions)
                .max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);

        RiderStatementStatus initialStatus = Boolean.FALSE.equals(request.submitForApproval())
                ? RiderStatementStatus.DRAFT
                : RiderStatementStatus.PENDING_APPROVAL;

        RiderMonthlyStatement statement = RiderMonthlyStatement.builder()
                .statementReference(generateReference(yearMonth))
                .rider(rider)
                .statementYear(request.year())
                .statementMonth(request.month())
                .totalDeliveries(totalDeliveries)
                .baseSalary(baseSalary)
                .deliveryEarnings(deliveryEarnings)
                .incentiveTotal(incentiveTotal)
                .bonusAmount(bonus)
                .deductionsAmount(deductions)
                .netPayable(netPayable)
                .status(initialStatus)
                .notes(request.notes())
                .build();

        RiderMonthlyStatement saved = statementRepository.save(statement);

        notificationService.send(
                rider.getUser().getId(),
                NotificationType.GENERAL,
                "Monthly Salary Statement Ready",
                "Statement " + saved.getStatementReference() + " for " + yearMonth
                        + " (net payable: ₹" + netPayable + ") has been generated.",
                "RIDER_STATEMENT",
                saved.getId()
        );

        auditService.log(
                adminUserId,
                "ADMIN",
                null,
                "RIDER_STATEMENT_GENERATED",
                "RIDER_MONTHLY_STATEMENT",
                saved.getId(),
                "Generated statement " + saved.getStatementReference() + " for rider " + rider.getId()
                        + " net=" + netPayable,
                null
        );

        return RiderMonthlyStatementResponse.from(saved);
    }

    @Transactional
    public RiderMonthlyStatementResponse approve(
            Long adminUserId,
            Long statementId,
            ApproveRiderStatementRequest request) {
        RiderMonthlyStatement statement = statementRepository.findById(statementId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider monthly statement not found."));

        if (statement.getStatus() != RiderStatementStatus.DRAFT
                && statement.getStatus() != RiderStatementStatus.PENDING_APPROVAL) {
            throw new BusinessRuleException(
                    "Only draft or pending-approval statements can be approved.");
        }

        statement.setStatus(RiderStatementStatus.APPROVED);
        statement.setApprovedBy(adminUserId);
        statement.setApprovedAt(Instant.now());
        if (request != null && request.notes() != null && !request.notes().isBlank()) {
            statement.setNotes(request.notes().trim());
        }

        RiderMonthlyStatement saved = statementRepository.save(statement);
        updateEarningsStatusForStatement(saved, EarningStatus.ACCRUED, EarningStatus.PAYOUT_PENDING);

        notificationService.send(
                saved.getRider().getUser().getId(),
                NotificationType.GENERAL,
                "Monthly Salary Statement Approved",
                "Statement " + saved.getStatementReference() + " (₹" + saved.getNetPayable() + ") is approved.",
                "RIDER_STATEMENT",
                saved.getId()
        );

        auditService.log(
                adminUserId,
                "ADMIN",
                null,
                "RIDER_STATEMENT_APPROVED",
                "RIDER_MONTHLY_STATEMENT",
                saved.getId(),
                "Approved statement " + saved.getStatementReference(),
                null
        );

        return RiderMonthlyStatementResponse.from(saved);
    }

    @Transactional
    public RiderMonthlyStatementResponse markPaid(
            Long adminUserId,
            Long statementId,
            MarkStatementPaidRequest request) {
        RiderMonthlyStatement statement = statementRepository.findById(statementId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider monthly statement not found."));

        if (statement.getStatus() != RiderStatementStatus.APPROVED) {
            throw new BusinessRuleException("Only approved statements can be marked as paid.");
        }
        if (request.paymentReference() == null || request.paymentReference().isBlank()) {
            throw new BusinessRuleException("Payment reference is required.");
        }

        statement.setStatus(RiderStatementStatus.PAID);
        statement.setPaymentReference(request.paymentReference().trim());
        statement.setPaidAt(Instant.now());
        if (request.notes() != null && !request.notes().isBlank()) {
            statement.setNotes(request.notes().trim());
        }

        RiderMonthlyStatement saved = statementRepository.save(statement);
        updateEarningsStatusForStatement(saved, EarningStatus.PAYOUT_PENDING, EarningStatus.PAID);
        updateEarningsStatusForStatement(saved, EarningStatus.ACCRUED, EarningStatus.PAID);

        notificationService.send(
                saved.getRider().getUser().getId(),
                NotificationType.GENERAL,
                "Monthly Salary Paid",
                "Statement " + saved.getStatementReference() + " (₹" + saved.getNetPayable()
                        + ") has been paid. Ref: " + saved.getPaymentReference(),
                "RIDER_STATEMENT",
                saved.getId()
        );

        auditService.log(
                adminUserId,
                "ADMIN",
                null,
                "RIDER_STATEMENT_PAID",
                "RIDER_MONTHLY_STATEMENT",
                saved.getId(),
                "Marked statement " + saved.getStatementReference() + " PAID ref=" + saved.getPaymentReference(),
                null
        );

        return RiderMonthlyStatementResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public Page<RiderMonthlyStatementResponse> listForRider(Long riderUserId, Pageable pageable) {
        Rider rider = riderRepository.findByUserId(riderUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider profile not found."));
        return statementRepository
                .findByRiderIdOrderByStatementYearDescStatementMonthDesc(rider.getId(), pageable)
                .map(RiderMonthlyStatementResponse::from);
    }

    @Transactional(readOnly = true)
    public RiderMonthlyStatementResponse getForRider(Long riderUserId, Long statementId) {
        Rider rider = riderRepository.findByUserId(riderUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider profile not found."));
        RiderMonthlyStatement stmt = statementRepository.findByIdAndRiderId(statementId, rider.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Rider monthly statement not found."));
        return RiderMonthlyStatementResponse.from(stmt);
    }

    @Transactional(readOnly = true)
    public Page<RiderMonthlyStatementResponse> listForAdmin(
            Long riderId,
            Integer year,
            Integer month,
            RiderStatementStatus status,
            Pageable pageable) {
        return statementRepository.findForAdmin(riderId, year, month, status, pageable)
                .map(RiderMonthlyStatementResponse::from);
    }

    @Transactional(readOnly = true)
    public RiderMonthlyStatementResponse getForAdmin(Long statementId) {
        RiderMonthlyStatement stmt = statementRepository.findById(statementId)
                .orElseThrow(() -> new ResourceNotFoundException("Rider monthly statement not found."));
        return RiderMonthlyStatementResponse.from(stmt);
    }

    private void updateEarningsStatusForStatement(
            RiderMonthlyStatement statement,
            EarningStatus fromStatus,
            EarningStatus toStatus) {
        YearMonth ym = YearMonth.of(statement.getStatementYear(), statement.getStatementMonth());
        Instant start = ym.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant end = ym.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        List<RiderEarning> earnings = earningRepository
                .findByRiderIdAndEarnedAtGreaterThanEqualAndEarnedAtLessThanOrderByEarnedAtDesc(
                        statement.getRider().getId(), start, end);

        List<RiderEarning> changed = earnings.stream()
                .filter(e -> e.getStatus() == fromStatus)
                .peek(e -> e.setStatus(toStatus))
                .toList();

        if (!changed.isEmpty()) {
            earningRepository.saveAll(changed);
        }
    }

    private BigDecimal zeroIfNull(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }

    private String generateReference(YearMonth ym) {
        String ymPart = ym.getYear() + String.format("%02d", ym.getMonthValue());
        return "RSTMT-" + ymPart + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
    }
}
