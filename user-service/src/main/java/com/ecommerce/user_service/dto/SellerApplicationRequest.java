package com.ecommerce.user_service.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class SellerApplicationRequest {

    // Step 1 — Shop info
    @NotBlank
    @Size(max = 100)
    private String shopName;

    private String shopDescription;

    @NotBlank
    private String mainCategory;

    @NotBlank
    private String warehouseAddress;

    // Step 2 — KYC
    @NotBlank
    private String accountType; // INDIVIDUAL, HOUSEHOLD, COMPANY

    @NotBlank
    @Size(max = 100)
    private String fullName;

    @NotBlank
    @Size(max = 20)
    private String idNumber;

    @NotBlank
    private String idFrontUrl;

    @NotBlank
    private String idBackUrl;

    @NotBlank
    private String selfieUrl;

    private LocalDate dateOfBirth;

    private String permanentAddress;

    // Business only (nullable for INDIVIDUAL)
    private String businessName;
    private String taxCode;
    private String businessLicenseUrl;

    // Step 3 — Bank
    @NotBlank
    private String bankName;

    @NotBlank
    private String bankAccount;

    @NotBlank
    private String bankHolder;

    private String bankBranch;

    // OCR results (returned by /ocr-cccd, sent back by frontend for server to store)
    private String ocrFullName;
    private String ocrIdNumber;
}
