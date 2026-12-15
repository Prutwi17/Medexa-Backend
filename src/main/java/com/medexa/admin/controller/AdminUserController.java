package com.medexa.admin.controller;

import com.medexa.admin.dto.AdminDtos.AdminUserResponse;
import com.medexa.admin.dto.AdminDtos.AdminUserStatusUpdateRequest;
import com.medexa.admin.dto.AdminDtos.AdminUserUpdateRequest;
import com.medexa.admin.service.AdminUserService;
import com.medexa.common.api.ApiResponse;
import com.medexa.common.web.ClientIpResolver;
import com.medexa.config.OpenApiConfig;
import com.medexa.security.MedexaUserPrincipal;
import com.medexa.user.AccountStatus;
import com.medexa.user.UserRole;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Admin Users", description = "Platform user directory, profile editing, and account suspension")
public class AdminUserController {

    private final AdminUserService adminUserService;

    @GetMapping
    @Operation(summary = "List users filtered by role, status, or search term")
    public ApiResponse<List<AdminUserResponse>> list(
            @RequestParam(required = false) UserRole role,
            @RequestParam(required = false) AccountStatus status,
            @RequestParam(required = false) String q,
            Pageable pageable) {
        Page<AdminUserResponse> page = adminUserService.listUsers(role, status, q, pageable);
        return ApiResponse.paged("Users fetched.", page);
    }

    @GetMapping("/{userId}")
    @Operation(summary = "Get single user account details")
    public ApiResponse<AdminUserResponse> getOne(@PathVariable Long userId) {
        return ApiResponse.ok(adminUserService.getUser(userId));
    }

    @PutMapping("/{userId}")
    @Operation(summary = "Update user account details")
    public ApiResponse<AdminUserResponse> updateUser(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @PathVariable Long userId,
            @Valid @RequestBody AdminUserUpdateRequest request,
            HttpServletRequest httpRequest) {
        return ApiResponse.ok(
                "User details updated.",
                adminUserService.updateUser(
                        principal.getUserId(),
                        userId,
                        request,
                        ClientIpResolver.resolve(httpRequest)
                )
        );
    }

    @PatchMapping("/{userId}/status")
    @Operation(summary = "Suspend or reactivate a user account")
    public ApiResponse<AdminUserResponse> updateStatus(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @PathVariable Long userId,
            @Valid @RequestBody AdminUserStatusUpdateRequest request,
            HttpServletRequest httpRequest) {
        return ApiResponse.ok(
                "User account status updated.",
                adminUserService.updateUserStatus(
                        principal.getUserId(),
                        userId,
                        request,
                        ClientIpResolver.resolve(httpRequest)
                )
        );
    }
}
