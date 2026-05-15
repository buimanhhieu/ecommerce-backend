package com.ecommerce.user_service.service;

import com.ecommerce.user_service.dto.AddressRequest;
import com.ecommerce.user_service.dto.AddressResponse;
import com.ecommerce.user_service.dto.UserProfileRequest;
import com.ecommerce.user_service.dto.UserResponse;
import com.ecommerce.user_service.dto.WarehouseRequest;
import com.ecommerce.user_service.dto.WarehouseResponse;
import org.springframework.data.domain.Page;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface UserService {

    UserResponse getProfile(String userId, String email, String role);

    UserResponse getProfileById(String userId);

    UserResponse searchByEmail(String email);

    UserResponse updateProfile(String userId, UserProfileRequest request);

    String uploadAvatar(String userId, MultipartFile file);

    AddressResponse addAddress(String userId, AddressRequest request);

    List<AddressResponse> getAddresses(String userId);

    AddressResponse updateAddress(String userId, String addressId, AddressRequest request);

    void deleteAddress(String userId, String addressId);

    Page<UserResponse> searchSellers(String keyword, int page, int size);

    WarehouseResponse getMyWarehouse(String sellerId);

    WarehouseResponse updateMyWarehouse(String sellerId, WarehouseRequest request);

    WarehouseResponse getSellerWarehouse(String sellerId);
}
