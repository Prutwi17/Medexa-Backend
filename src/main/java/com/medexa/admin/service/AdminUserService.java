package com.medexa.admin.service;

import com.medexa.admin.dto.AdminDtos.AdminUserResponse;
import com.medexa.admin.dto.AdminDtos.AdminUserStatusUpdateRequest;
import com.medexa.admin.dto.AdminDtos.AdminUserUpdateRequest;
import com.medexa.auth.repository.RefreshTokenRepository;
import com.medexa.common.audit.AuditService;
import com.medexa.common.exception.BusinessRuleException;
import com.medexa.common.exception.ConflictException;
import com.medexa.common.exception.ResourceNotFoundException;
import com.medexa.common.validation.RealEmailValidator;
import com.medexa.pharmacy.PharmacyRepository;
import com.medexa.pharmacy.VerificationStatus;
import com.medexa.rider.RiderAvailabilityStatus;
import com.medexa.rider.RiderRepository;
import com.medexa.user.AccountStatus;
import com.medexa.user.User;
import com.medexa.user.UserRepository;
import com.medexa.user.UserRole;
import java.time.Instant;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrative user management: listing, editing details, and suspending/activating accounts.
 */
@Service
@RequiredArgsConstructor
public class AdminUserService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PharmacyRepository pharmacyRepository;
    private final RiderRepository riderRepository;
    private final AuditService auditService;

    @Transactional(readOnly = true)
    public Page<AdminUserResponse> listUsers(
            UserRole role,
            AccountStatus status,
            String query,
            Pageable pageable) {
        String normalizedQuery = query != null ? query.trim() : null;
        return userRepository.findForAdmin(role, status, normalizedQuery, pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public AdminUserResponse getUser(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));
        return toResponse(user);
    }

    @Transactional
    public AdminUserResponse updateUser(
            Long adminUserId,
            Long userId,
            AdminUserUpdateRequest request,
            String clientIp) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        String normalizedEmail = request.email().trim().toLowerCase(Locale.ROOT);
        RealEmailValidator.assertRealEmail(normalizedEmail);
        if (!user.getEmail().equalsIgnoreCase(normalizedEmail)
                && userRepository.existsByEmailIgnoreCaseAndIdNot(normalizedEmail, userId)) {
            throw new ConflictException("Another account already uses this email address.");
        }

        String trimmedName = request.fullName().trim();
        String trimmedPhone = request.phoneNumber() != null && !request.phoneNumber().isBlank()
                ? request.phoneNumber().trim()
                : null;

        user.setFullName(trimmedName);
        user.setEmail(normalizedEmail);
        user.setPhoneNumber(trimmedPhone);
        if (request.emailVerified() != null) {
            user.setEmailVerified(request.emailVerified());
        }
        userRepository.save(user);

        String note = request.reason() != null && !request.reason().isBlank()
                ? " (" + request.reason().trim() + ")"
                : "";
        auditService.log(
                adminUserId,
                UserRole.ADMIN.name(),
                resolveAdminName(adminUserId),
                "USER_UPDATED",
                "USER",
                userId,
                "Updated user details for " + normalizedEmail + note,
                clientIp
        );

        return toResponse(user);
    }

    @Transactional
    public AdminUserResponse updateUserStatus(
            Long adminUserId,
            Long userId,
            AdminUserStatusUpdateRequest request,
            String clientIp) {
        if (adminUserId.equals(userId)) {
            throw new BusinessRuleException("You cannot suspend or deactivate your own administrator account.");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found."));

        if (user.getRole() == UserRole.ADMIN && Boolean.TRUE.equals(request.suspended())) {
            throw new BusinessRuleException("Administrator accounts cannot be suspended.");
        }

        boolean suspend = Boolean.TRUE.equals(request.suspended());
        String reason = request.reason() != null ? request.reason().trim() : "";

        if (suspend) {
            user.setAccountStatus(AccountStatus.SUSPENDED);
            refreshTokenRepository.revokeAllForUser(user.getId(), Instant.now(), "ADMIN_USER_SUSPENDED");
            syncPartnerOnSuspend(user, reason);
        } else {
            syncPartnerOnActivate(user);
            user.setAccountStatus(AccountStatus.ACTIVE);
        }

        userRepository.save(user);

        auditService.log(
                adminUserId,
                UserRole.ADMIN.name(),
                resolveAdminName(adminUserId),
                suspend ? "USER_SUSPENDED" : "USER_ACTIVATED",
                "USER",
                userId,
                (suspend ? "Suspended account " : "Activated account ")
                        + user.getEmail()
                        + (reason.isEmpty() ? "" : ": " + reason),
                clientIp
        );

        return toResponse(user);
    }

    private void syncPartnerOnSuspend(User user, String reason) {
        if (user.getRole() == UserRole.PHARMACY) {
            pharmacyRepository.findByUserId(user.getId()).ifPresent(pharmacy -> {
                pharmacy.setVerificationStatus(VerificationStatus.SUSPENDED);
                pharmacy.setAcceptingOrders(false);
                if (!reason.isEmpty()) {
                    pharmacy.setRejectionReason(reason);
                }
                pharmacyRepository.save(pharmacy);
            });
        } else if (user.getRole() == UserRole.RIDER) {
            riderRepository.findByUserId(user.getId()).ifPresent(rider -> {
                rider.setVerificationStatus(VerificationStatus.SUSPENDED);
                rider.setAvailabilityStatus(RiderAvailabilityStatus.OFFLINE);
                if (!reason.isEmpty()) {
                    rider.setRejectionReason(reason);
                }
                riderRepository.save(rider);
            });
        }
    }

    private void syncPartnerOnActivate(User user) {
        if (user.getRole() == UserRole.PHARMACY) {
            pharmacyRepository.findByUserId(user.getId()).ifPresent(pharmacy -> {
                if (pharmacy.getVerifiedAt() == null) {
                    throw new BusinessRuleException("Pharmacy must pass license verification before activation.");
                }
                pharmacy.setVerificationStatus(VerificationStatus.APPROVED);
                pharmacy.setRejectionReason(null);
                pharmacy.setAcceptingOrders(true);
                pharmacyRepository.save(pharmacy);
            });
        } else if (user.getRole() == UserRole.RIDER) {
            riderRepository.findByUserId(user.getId()).ifPresent(rider -> {
                if (rider.getVerifiedAt() == null) {
                    throw new BusinessRuleException("Rider must pass KYC verification before activation.");
                }
                rider.setVerificationStatus(VerificationStatus.APPROVED);
                rider.setRejectionReason(null);
                riderRepository.save(rider);
            });
        }
    }

    private String resolveAdminName(Long adminUserId) {
        return userRepository.findById(adminUserId)
                .map(User::getFullName)
                .orElse("Platform Admin");
    }

    private AdminUserResponse toResponse(User u) {
        return new AdminUserResponse(
                u.getId(),
                u.getFullName(),
                u.getEmail(),
                u.getPhoneNumber(),
                u.getRole(),
                u.getAccountStatus(),
                u.getAuthProvider(),
                u.isEmailVerified(),
                u.getLastLoginAt(),
                u.getCreatedAt(),
                u.getUpdatedAt()
        );
    }
}
