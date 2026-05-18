package com.ecommerce.user_service.service;

public interface WalletService {
    void createWalletIfNotExists(String userId, String walletType);
    void addAvailableBalance(String userId, Double amount, String description, String orderId);
    void addEscrowBalance(String userId, Double amount, String description, String orderId);
    void releaseEscrowToAvailable(String userId, Double amount, String description, String orderId);
    void requestWithdrawal(String sellerId, Double amount, String bankName, String bankAccountNumber, String bankAccountName);
    void processWithdrawal(String requestId, boolean isApproved);
}
