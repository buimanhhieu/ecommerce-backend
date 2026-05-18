package com.ecommerce.user_service.controller;

import com.ecommerce.user_service.service.WalletService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/internal/wallets")
@RequiredArgsConstructor
@Slf4j
public class InternalWalletController {

    private final WalletService walletService;

    @PostMapping("/settlement")
    public ResponseEntity<Void> processSettlement(@RequestBody Map<String, Object> request) {
        String orderId = (String) request.get("orderId");
        Double totalAmount = Double.valueOf(request.get("totalAmount").toString());
        String sellerId = (String) request.get("sellerId");
        
        // Cấu hình tỷ lệ hoa hồng (Giả sử Admin thu 5%)
        Double commissionFee = totalAmount * 0.05;
        Double sellerAmount = totalAmount - commissionFee;

        log.info("Starting settlement for Order: {}. Admin Fee: {}, Seller Escrow: {}", orderId, commissionFee, sellerAmount);

        // 1. Tạo ví Admin nếu chưa có (Dùng ID "ADMIN" làm mặc định)
        walletService.createWalletIfNotExists("ADMIN", "ADMIN");
        // 2. Cộng ngay phí hoa hồng vào Ví Khả Dụng của Admin
        walletService.addAvailableBalance("ADMIN", commissionFee, "Phí hoa hồng từ đơn hàng " + orderId, orderId);

        // 3. Tạo ví Seller nếu chưa có
        walletService.createWalletIfNotExists(sellerId, "SELLER");
        // 4. Cộng tiền vào Ví Tạm Giữ (Escrow) của Seller
        walletService.addEscrowBalance(sellerId, sellerAmount, "Tiền bán hàng chờ giao từ đơn " + orderId, orderId);

        return ResponseEntity.ok().build();
    }

    @PostMapping("/escrow/release")
    public ResponseEntity<Void> releaseEscrow(@RequestBody Map<String, Object> request) {
        String orderId = (String) request.get("orderId");
        String sellerId = (String) request.get("sellerId");
        Double amount = Double.valueOf(request.get("amount").toString());

        log.info("Releasing escrow for Order: {}. Seller: {}, Amount: {}", orderId, sellerId, amount);
        walletService.releaseEscrowToAvailable(sellerId, amount, "Giải phóng tiền đơn hàng " + orderId, orderId);

        return ResponseEntity.ok().build();
    }
}
