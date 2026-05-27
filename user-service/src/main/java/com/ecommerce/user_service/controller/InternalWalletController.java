package com.ecommerce.user_service.controller;

import com.ecommerce.user_service.entity.User;
import com.ecommerce.user_service.repository.UserRepository;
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
    private final UserRepository userRepository;

    @PostMapping("/settlement")
    public ResponseEntity<Void> processSettlement(@RequestBody Map<String, Object> request) {
        String orderId = (String) request.get("orderId");
        Double totalAmount = Double.valueOf(request.get("totalAmount").toString());
        String sellerId = (String) request.get("sellerId");
        
        Object commissionObj = request.get("commissionFee");
        Double commissionFee = commissionObj != null ? Double.valueOf(commissionObj.toString()) : totalAmount * 0.05;

        Object shippingObj = request.get("shippingFee");
        Double shippingFee = shippingObj != null ? Double.valueOf(shippingObj.toString()) : 0.0;
        
        Object isDirectObj = request.get("isDirectAvailable");
        boolean isDirectAvailable = isDirectObj != null && Boolean.parseBoolean(isDirectObj.toString());

        Double adminRevenue = commissionFee + shippingFee;
        Double sellerAmount = totalAmount - commissionFee - shippingFee;

        log.info("Starting settlement for Order: {}. Admin Revenue: {}, Seller Amount: {}, DirectToAvailable: {}", orderId, adminRevenue, sellerAmount, isDirectAvailable);

        // 1. Tìm tài khoản Admin thật trong hệ thống
        String adminId = userRepository.findFirstByRole("ADMIN")
                .map(User::getUserId)
                .orElse("ADMIN");

        // 2. Tạo ví Admin nếu chưa có
        walletService.createWalletIfNotExists(adminId, "ADMIN");
        // 3. Cộng doanh thu (Hoa hồng + Ship) vào Ví Khả Dụng của Admin
        walletService.addAvailableBalance(adminId, adminRevenue, "Doanh thu (Hoa hồng + Ship) từ đơn " + orderId, orderId);

        // 4. Tạo ví Seller nếu chưa có
        walletService.createWalletIfNotExists(sellerId, "SELLER");
        
        // 5. Cộng tiền cho Seller
        if (isDirectAvailable) {
            walletService.addAvailableBalance(sellerId, sellerAmount, "Tiền bán hàng đơn COD " + orderId, orderId);
        } else {
            walletService.addEscrowBalance(sellerId, sellerAmount, "Tiền bán hàng chờ giao từ đơn " + orderId, orderId);
        }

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
