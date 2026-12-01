package com.medexa.admin.controller;

import com.medexa.common.api.ApiResponse;
import com.medexa.config.OpenApiConfig;
import com.medexa.inventory.service.InventoryService;
import com.medexa.medicine.MedicineApprovalStatus;
import com.medexa.medicine.dto.MedicineDtos.ClassificationRuleResponse;
import com.medexa.medicine.dto.MedicineDtos.ClassificationRuleUpdateRequest;
import com.medexa.medicine.dto.MedicineDtos.CsvImportResultResponse;
import com.medexa.medicine.dto.MedicineDtos.MedicineImageResponse;
import com.medexa.medicine.dto.MedicineDtos.MedicineReviewRequest;
import com.medexa.medicine.dto.MedicineDtos.MedicineUpsertRequest;
import com.medexa.medicine.dto.MedicineDtos.PharmacyInventoryResponse;
import com.medexa.medicine.dto.MedicineDtos.PharmacyMedicineResponse;
import com.medexa.medicine.service.MedicineClassificationService;
import com.medexa.medicine.service.MedicineService;
import com.medexa.security.MedexaUserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/admin/medicines")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Admin Medicines", description = "Central medicine catalog, approval, CSV import, and inventory oversight")
public class AdminMedicineController {

    private final MedicineService medicineService;
    private final MedicineClassificationService classificationService;
    private final InventoryService inventoryService;

    @GetMapping
    @Operation(summary = "List medicine listings in approval queue")
    public ApiResponse<List<PharmacyMedicineResponse>> list(
            @RequestParam(required = false) MedicineApprovalStatus status,
            @RequestParam(required = false) String q,
            Pageable pageable) {
        Page<PharmacyMedicineResponse> page = medicineService.listAdminQueue(status, q, pageable);
        return ApiResponse.paged("Medicine approval queue fetched.", page);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Add a new medicine directly to the central catalog")
    public ApiResponse<PharmacyMedicineResponse> createCentral(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @Valid @RequestBody MedicineUpsertRequest request) {
        return ApiResponse.ok(
                "Medicine added to central catalog.",
                medicineService.createCentralMedicine(principal.getUserId(), request)
        );
    }

    @PutMapping("/{medicineId}")
    @Operation(summary = "Edit a medicine in the central catalog")
    public ApiResponse<PharmacyMedicineResponse> updateCentral(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @PathVariable Long medicineId,
            @Valid @RequestBody MedicineUpsertRequest request) {
        return ApiResponse.ok(
                "Medicine updated in central catalog.",
                medicineService.updateCentralMedicine(principal.getUserId(), medicineId, request)
        );
    }

    @PostMapping(value = "/{medicineId}/images", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Upload product image for a central catalog medicine")
    public ApiResponse<MedicineImageResponse> uploadImage(
            @PathVariable Long medicineId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(defaultValue = "true") boolean primary,
            @RequestParam(required = false) String altText) {
        return ApiResponse.ok(
                "Medicine image uploaded.",
                medicineService.uploadAdminImage(medicineId, file, primary, altText)
        );
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Bulk import medicines into central catalog from CSV with validation & duplicate detection")
    public ApiResponse<CsvImportResultResponse> importCsv(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.ok(
                "CSV medicine import processed.",
                medicineService.importMedicinesCsv(principal.getUserId(), file)
        );
    }

    @GetMapping("/inventory")
    @Operation(summary = "View pharmacy inventory records across all verified pharmacies")
    public ApiResponse<List<PharmacyInventoryResponse>> listInventory(
            @RequestParam(required = false) Long pharmacyId,
            @RequestParam(required = false) String q,
            Pageable pageable) {
        Page<PharmacyInventoryResponse> page = inventoryService.listAdminInventory(pharmacyId, q, pageable);
        return ApiResponse.paged("Pharmacy inventory records fetched.", page);
    }

    @PostMapping("/{medicineId}/review")
    @Operation(summary = "Approve or reject a medicine listing")
    public ApiResponse<PharmacyMedicineResponse> review(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @PathVariable Long medicineId,
            @Valid @RequestBody MedicineReviewRequest request) {
        return ApiResponse.ok(
                "Medicine review decision saved.",
                medicineService.reviewMedicine(principal.getUserId(), medicineId, request)
        );
    }

    @GetMapping("/classifications")
    @Operation(summary = "List configurable medicine classification rules")
    public ApiResponse<List<ClassificationRuleResponse>> listClassifications() {
        return ApiResponse.ok(classificationService.listAllRules());
    }

    @PutMapping("/classifications/{code}")
    @Operation(summary = "Update medicine classification rule configuration")
    public ApiResponse<ClassificationRuleResponse> updateClassification(
            @PathVariable String code,
            @Valid @RequestBody ClassificationRuleUpdateRequest request) {
        return ApiResponse.ok(
                "Classification rule updated.",
                classificationService.updateRule(code, request)
        );
    }
}
