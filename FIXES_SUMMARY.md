# Tổng hợp các thay đổi — Bug Fix Session

> Branch backend: `fix-bug` | Frontend: commit trên `main`

---

## 1. Security — Chống userId giả mạo

**Vấn đề:** Các endpoint nhận `userId` từ request body hoặc query param → client có thể tự đặt bất kỳ userId nào.

**Fix:** Lấy `userId` từ header `X-User-Id` do Gateway inject sau khi xác thực JWT. Trả `401` nếu không có header này.

| Service | File |
|---------|------|
| order-service | `controller/OrderController.java` — `@RequestHeader("X-User-Id")` |
| product-service | `controller/ProductController.java` — 401 thay vì default fallback |
| user-service | `controller/UserController.java` — 401 thay vì default fallback |
| notification-service | `controller/NotificationController.java` — `@RequestHeader` thay `@RequestParam` |

---

## 2. Order Service — Tạo đơn hàng an toàn

**Vấn đề:**
- `userId` lấy từ body (có thể giả mạo)
- Không trừ stock sau khi đặt hàng
- Không xóa giỏ hàng sau khi đặt hàng
- Không có endpoint xem đơn hàng của riêng user (chỉ có admin getAll)

**Fix:**
- `OrderRequest` bỏ field `userId`
- `userId` inject từ `X-User-Id` header
- Gọi HTTP đồng bộ đến product-service để trừ stock
- Gọi HTTP đến cart-service để clear cart
- Thêm endpoint `GET /orders/my` → xem đơn hàng của chính mình
- Thêm endpoint `PATCH /orders/{id}/status` → cập nhật trạng thái (SELLER/ADMIN)
- Publish Kafka event `order_created` (orderId, userId, totalPrice)

**Files:**
```
order-service/src/main/java/com/ecommerce/order_service/
├── controller/OrderController.java
├── service/OrderService.java + impl/OrderServiceImpl.java
├── dto/request/OrderRequest.java (bỏ userId)
├── dto/request/StockDecrementRequest.java (thêm mới)
├── kafka/event/OrderCreatedEvent.java (thêm mới)
├── kafka/producer/OrderEventProducer.java (thêm mới)
└── repository/OrderRepository.java (thêm findByUserId)
```

---

## 3. Product Service — Stock & Review

**Vấn đề:**
- Không có endpoint trừ stock (cần cho order-service gọi)
- Review có race condition (nhiều request cùng lúc → ratingCount sai)
- Upload nhiều ảnh: nếu ảnh thứ 3 fail → ảnh 1+2 đã up lên S3 nhưng không lưu DB → mất file

**Fix:**
- Thêm `POST /products/{id}/decrement-stock` (internal, dùng cho order-service)
- `createReview()` dùng `@Lock(PESSIMISTIC_WRITE)` để tránh race condition
- `uploadProductImages()`: upload tất cả trước → nếu có lỗi thì xóa lại file đã upload → chỉ lưu DB khi tất cả thành công
- Thêm `deleteImage(String imageUrl)` vào `ImageUploadService`

**Files:**
```
product-service/src/main/java/com/ecommerce/product_service/
├── controller/ProductController.java
├── service/ProductService.java + impl/ProductServiceImpl.java
├── service/ImageUploadService.java + impl/S3ImageUploadServiceImpl.java
└── repository/ProductRepository.java (thêm findByIdWithLock, sửa searchProducts N+1)
```

---

## 4. Product Service — N+1 Query & Index

**Vấn đề:**
- `searchProducts` dùng JOIN mà không có `JOIN FETCH` → N+1 query khi load category
- `Product` entity không có index → query chậm khi data lớn

**Fix:**
- `searchProducts` dùng `JOIN FETCH p.category` + `countQuery` riêng (tránh lỗi Hibernate count với fetch join)
- Thêm 3 composite `@Index` trên `Product` entity: `(category_id, status)`, `(seller_id, status)`, `(status, created_at)`

---

## 5. Auth Service — Email verification & Token security

**Vấn đề:**
- User chưa verify email vẫn login được
- Logout không xóa refresh token → token cũ vẫn dùng được
- Không kiểm tra blacklist khi refresh → access token cũ bị blacklist nhưng refresh token vẫn tạo được access token mới

**Fix:**
- `login()`: check `isEmailVerified` → throw `EMAIL_NOT_VERIFIED` nếu chưa verify
- `logout()`: gọi `refreshTokenRepository.deleteByUser(user)` để xóa refresh token khỏi DB
- `refreshToken()`: check Redis blacklist trước → throw `TOKEN_REVOKED` nếu token đã bị blacklist

**Files:**
```
auth-service/src/main/java/com/ecommerce/auth_service/
└── service/impl/AuthServiceImpl.java
```

---

## 6. User Service — Avatar upload (S3)

**Vấn đề:**
- Upload avatar mới không xóa ảnh cũ trên S3 → tốn storage
- DTO field `name` không khớp với frontend (`fullName`)

**Fix:**
- Thêm `deleteFile(String fileUrl)` vào `S3Service`
- `uploadAvatar()`: xóa ảnh cũ trên S3 trước khi upload mới
- Đổi tên field DTO: `name` → `fullName` trong `UserResponse` và `UserProfileRequest`

---

## 7. User Service — Merge duplicate tables *(quan trọng)*

**Vấn đề:**
Auth-service và user-service cùng kết nối **một database `ecommerce`** nhưng tạo ra 2 bộ bảng gần như giống hệt nhau:

| user-service (cũ) | auth-service (đúng) | Trùng |
|---|---|---|
| `profile_details` | `user_profiles` | name/full_name, phone, avatar_url |
| `user_addresses` | `addresses` | receiver_name, phone, province, district, street, is_default |

Hậu quả: user cập nhật profile qua user-service chỉ update `profile_details`, còn `user_profiles` vẫn lỗi thời → dữ liệu không đồng bộ.

**Fix:**
- `User` entity: `@Table("profile_details")` → `@Table("user_profiles")`
  - Thêm field `userId` (mapped to `user_id` column) làm natural key
  - `id` vẫn là UUID PK của `user_profiles`
- `Address` entity: `@Table("user_addresses")` → `@Table("addresses")`
  - `id`: `Long IDENTITY` → `String UUID`
  - Bỏ `@ManyToOne User user` → dùng plain `String userId` column
  - Thêm field `ward` (bắt buộc trong `addresses` table)
- `UserRepository`: thêm `findByUserId(String userId)`
- `AddressRepository`: `Long id` → `String id`, sửa JPQL `a.user.id` → `a.userId`
- `UserServiceImpl`: `getUserOrCreate` dùng `findByUserId`, `mapToUserResponse` trả `userId` (auth user ID)
- `UserService` interface + `UserController`: `Long addressId` → `String addressId`

**Files:**
```
user-service/src/main/java/com/ecommerce/user_service/
├── entity/User.java
├── entity/Address.java
├── repository/UserRepository.java
├── repository/AddressRepository.java
├── service/UserService.java
├── service/impl/UserServiceImpl.java
├── controller/UserController.java
├── dto/AddressRequest.java (thêm ward)
└── dto/AddressResponse.java (id Long→String, thêm ward)
```

---

## 8. Notification Service — Pagination & Header

**Vấn đề:**
- `userId` lấy từ query param → spoofable
- Trả về tất cả notification không có pagination → chậm khi nhiều data

**Fix:**
- `userId` → `@RequestHeader("X-User-Id")`
- Thêm pagination: `page`, `size` params; response có `totalPages`, `totalElements`

---

## 9. Cart Service — Clear cart

**Vấn đề:** `clearCart()` dùng loop delete từng item → N queries.

**Fix:** Thêm `deleteByCartId(String cartId)` trong repository → 1 DELETE query duy nhất.

---

## 10. Gateway — Route authorization

**Thêm rule:**
- `POST/PUT/DELETE /api/products` → SELLER hoặc ADMIN
- `GET /api/orders` → ADMIN only
- `PATCH /api/orders/{id}/status` → SELLER hoặc ADMIN

---

## 11. Logging cleanup

Tắt `show-sql: true` và xóa `System.out.println` debug trong:
- `auth-service`, `user-service`, `order-service` `application.yml`
- `user-service/UserController.java`

---

## Frontend changes (`ecommerce-frontend`)

| File | Thay đổi |
|------|---------|
| `src/types/api.types.ts` | Bỏ `userId` khỏi `CreateOrderPayload` |
| `src/features/order/services/orderService.ts` | `getOrders()` → `getMyOrders()`, URL `/api/orders/my` |
| `src/features/order/pages/CheckoutPage.tsx` | Bỏ `userId: user.id` khỏi order payload |
| `src/features/user/services/userService.ts` | `Address`/`AddressPayload`: đổi sang field mới (receiverName, phone, province, district, ward, street, default) |
| `src/features/user/pages/ProfilePage.tsx` | Rewrite address form: field mới + ward + receiverName + phone + default checkbox |
| `src/features/user/hooks/useUser.ts` | Thêm `staleTime` 5 phút, sync `phone` vào authStore |
| `src/features/auth/hooks/useAuth.ts` | `useLogout` gọi `qc.clear()` xóa toàn bộ React Query cache |
