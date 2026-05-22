package com.ecommerce.user_service.repository;

import com.ecommerce.user_service.entity.SellerApplication;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SellerApplicationRepository extends JpaRepository<SellerApplication, String> {

    Optional<SellerApplication> findByUserId(String userId);

    boolean existsByUserId(String userId);

    boolean existsByIdNumber(String idNumber);

    boolean existsByTaxCode(String taxCode);

    Page<SellerApplication> findByStatus(String status, Pageable pageable);

    Page<SellerApplication> findAll(Pageable pageable);

    long countByStatus(String status);
}
