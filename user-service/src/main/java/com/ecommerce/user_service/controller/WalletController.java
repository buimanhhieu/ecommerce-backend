package com.ecommerce.user_service.controller;

import com.ecommerce.user_service.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/wallets")
@RequiredArgsConstructor
public class WalletController {

    private final WalletService walletService;

    // Seller tạo lệnh rút tiền
    @PostMapping("/withdraw")
    public ResponseEntity<Map<String, String>> requestWithdrawal(
            @RequestHeader("X-User-Id") String sellerId,
            @RequestBody Map<String, Object> request) {

        Double amount = Double.valueOf(request.get("amount").toString());
        String bankName = (String) request.get("bankName");
        String bankAccountNumber = (String) request.get("bankAccountNumber");
        String bankAccountName = (String) request.get("bankAccountName");

        walletService.requestWithdrawal(sellerId, amount, bankName, bankAccountNumber, bankAccountName);

        return ResponseEntity.ok(Map.of("message", "Yêu cầu rút tiền đã được tạo thành công"));
    }

    // Admin duyệt hoặc từ chối lệnh rút tiền
    @PostMapping("/admin/withdrawals/{requestId}/process")
    public ResponseEntity<Map<String, String>> processWithdrawal(
            @PathVariable String requestId,
            @RequestBody Map<String, Object> request) {

        boolean isApproved = (Boolean) request.get("isApproved");
        walletService.processWithdrawal(requestId, isApproved);

        String status = isApproved ? "duyệt" : "từ chối";
        return ResponseEntity.ok(Map.of("message", "Lệnh rút tiền đã được " + status));
    }
}
