package com.ecommerce.user_service.service;

import com.ecommerce.user_service.dto.FollowStatusResponse;

public interface SellerFollowService {
    void follow(String userId, String sellerId);

    void unfollow(String userId, String sellerId);

    FollowStatusResponse getStatus(String sellerId, String userId);
}
