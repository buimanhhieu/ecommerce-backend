# E-Commerce Platform API Documentation

> Bộ sưu tập API đầy đủ cho hệ thống E-Commerce Microservices. Tất cả request đi qua Gateway tại port 8080.

## 🔐 Auth Service

### Register
**Description**: Đăng ký tài khoản mới (USER hoặc SELLER)

- **Method**: `POST`
- **Endpoint**: `/api/auth/register`
- **Authentication**: None

**Request Body** (JSON):
```json
{
  "email": "user@example.com",
  "password": "password123",
  "fullName": "Nguyen Van A",
  "role": "USER"
}
```

**Expected Response**:
```json
{
  "email": "user@example.com",
  "message": "User registered successfully. Please check your email for the verification code."
}
```

---

### Login
**Description**: Đăng nhập và lưu access_token, refresh_token tự động vào biến collection

- **Method**: `POST`
- **Endpoint**: `/api/auth/login`
- **Authentication**: None

**Request Body** (JSON):
```json
{
  "email": "user@example.com",
  "password": "password123"
}
```

**Expected Response**:
```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiIsInR...",
  "refreshToken": "eyJhbGciOiJIUzI1NiIsInR...",
  "user": {
    "id": "uuid-1234",
    "email": "user@example.com",
    "role": "USER"
  }
}
```

---

### Refresh Token
**Description**: Làm mới Access Token bằng Refresh Token

- **Method**: `POST`
- **Endpoint**: `/api/auth/refresh`
- **Authentication**: None

**Request Body** (JSON):
```json
{
  "refreshToken": "{{refresh_token}}"
}
```

**Expected Response**:
```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiIsInR...",
  "refreshToken": "eyJhbGciOiJIUzI1NiIsInR...",
  "user": {
    "id": "uuid-1234",
    "email": "user@example.com",
    "role": "USER"
  }
}
```

---

### Logout
**Description**: Đăng xuất, vô hiệu hóa token hiện tại

- **Method**: `POST`
- **Endpoint**: `/api/auth/logout`
- **Authentication**: `Bearer Token`

**Expected Response**:
```json
"Logged out successfully"
```

---

### Verify Email
**Description**: Xác minh email người dùng

- **Method**: `POST`
- **Endpoint**: `/api/auth/verify-email?email=user@example.com`
- **Authentication**: None

**Expected Response**:
```json
"Email verified successfully" // OR 400 Bad Request: "INVALID_VERIFICATION_CODE"
```

---

### Change Password
**Description**: Đổi mật khẩu người dùng hiện tại

- **Method**: `PUT`
- **Endpoint**: `/api/auth/password`
- **Authentication**: `Bearer Token`

**Request Body** (JSON):
```json
{
  "oldPassword": "password123",
  "newPassword": "newpassword456"
}
```

**Expected Response**:
```json
"Password changed successfully"
```

---

## 🗂️ Category Service

### Create Category
**Description**: Tạo danh mục mới (ADMIN). parentId = null nếu là danh mục gốc

- **Method**: `POST`
- **Endpoint**: `/api/products/categories`
- **Authentication**: `Bearer Token`

**Request Body** (JSON):
```json
{
  "name": "Điện thoại & Phụ kiện",
  "parentId": null
}
```

**Expected Response**:
```json
{
  "id": "cat-123",
  "name": "Điện thoại & Phụ kiện",
  "parentId": null
}
```

---

### Get All Categories
**Description**: Lấy toàn bộ danh mục (Public - không cần token)

- **Method**: `GET`
- **Endpoint**: `/api/products/categories`
- **Authentication**: None

**Expected Response**:
```json
[
  {
    "id": "cat-123",
    "name": "Điện thoại & Phụ kiện",
    "parentId": null,
    "children": [ ... ]
  }
]
```

---

### Get Category By ID
**Description**: Lấy chi tiết một danh mục theo ID

- **Method**: `GET`
- **Endpoint**: `/api/products/categories/{{category_id}}`
- **Authentication**: None

**Expected Response**:
```json
{
  "id": "cat-123",
  "name": "Điện thoại & Phụ kiện",
  "parentId": null
}
```

---

### Update Category
**Description**: Cập nhật tên hoặc danh mục cha

- **Method**: `PUT`
- **Endpoint**: `/api/products/categories/{{category_id}}`
- **Authentication**: `Bearer Token`

**Request Body** (JSON):
```json
{
  "name": "Điện thoại (Updated)",
  "parentId": null
}
```

**Expected Response**:
```json
{
  "id": "cat-123",
  "name": "Điện thoại & Phụ kiện",
  "parentId": null
}
```

---

### Delete Category
**Description**: Xóa danh mục theo ID

- **Method**: `DELETE`
- **Endpoint**: `/api/products/categories/{{category_id}}`
- **Authentication**: `Bearer Token`

**Expected Response**:
```json
{
  "id": "cat-123",
  "name": "Điện thoại & Phụ kiện",
  "parentId": null
}
```

---

## 📦 Product Service

### Create Product
**Description**: Tạo sản phẩm mới (SELLER). sellerId lấy từ X-User-Id header do Gateway inject

- **Method**: `POST`
- **Endpoint**: `/api/products`
- **Authentication**: `Bearer Token`

**Request Body** (JSON):
```json
{
  "name": "iPhone 15 Pro Max",
  "description": "Điện thoại Apple mới nhất năm 2024",
  "price": 29990000,
  "stockQuantity": 100,
  "categoryId": "{{category_id}}"
}
```

**Expected Response**:
```json
{
  "id": "prod-123",
  "name": "iPhone 15 Pro Max",
  "price": 29990000,
  "stockQuantity": 100,
  "images": ["url1", "url2"],
  "variants": [],
  "categoryId": "cat-xyz",
  "sellerId": "seller-xyz",
  "status": "ACTIVE"
}
```

---

### Get All Products (Paginated)
**Description**: Lấy danh sách sản phẩm có phân trang và lọc. Bật các query param tuỳ ý để lọc

- **Method**: `GET`
- **Endpoint**: `/api/products?page=0&size=20`
- **Authentication**: None

**Expected Response**:
```json
{
  "content": [
    {
      "id": "prod-123",
      "name": "iPhone 15 Pro Max",
      "price": 29990000,
      "stockQuantity": 100,
      "images": ["url1", "url2"],
      "categoryId": "cat-xyz",
      "sellerId": "seller-xyz",
      "status": "ACTIVE"
    }
  ],
  "pageable": {
    "pageNumber": 0,
    "pageSize": 20
  },
  "totalElements": 50,
  "totalPages": 3,
  "last": false
}
```

---

### Get All Products (Filter by keyword)
**Description**: Tìm kiếm sản phẩm theo từ khóa

- **Method**: `GET`
- **Endpoint**: `/api/products?keyword=iphone&page=0&size=10`
- **Authentication**: None

**Expected Response**:
```json
{
  "content": [
    {
      "id": "prod-123",
      "name": "iPhone 15 Pro Max",
      "price": 29990000,
      "stockQuantity": 100,
      "images": ["url1", "url2"],
      "categoryId": "cat-xyz",
      "sellerId": "seller-xyz",
      "status": "ACTIVE"
    }
  ],
  "pageable": {
    "pageNumber": 0,
    "pageSize": 20
  },
  "totalElements": 50,
  "totalPages": 3,
  "last": false
}
```

---

### Get Product By ID
**Description**: Lấy chi tiết một sản phẩm (Public)

- **Method**: `GET`
- **Endpoint**: `/api/products/{{product_id}}`
- **Authentication**: None

**Expected Response**:
```json
{
  "id": "prod-123",
  "name": "iPhone 15 Pro Max",
  "price": 29990000,
  "stockQuantity": 100,
  "images": ["url1", "url2"],
  "variants": [],
  "categoryId": "cat-xyz",
  "sellerId": "seller-xyz",
  "status": "ACTIVE"
}
```

---

### Update Product
**Description**: Cập nhật thông tin sản phẩm (chỉ Seller sở hữu mới được cập nhật)

- **Method**: `PUT`
- **Endpoint**: `/api/products/{{product_id}}`
- **Authentication**: `Bearer Token`

**Request Body** (JSON):
```json
{
  "name": "iPhone 15 Pro Max (Updated)",
  "description": "Mô tả mới",
  "price": 27990000,
  "stockQuantity": 80,
  "categoryId": "{{category_id}}"
}
```

**Expected Response**:
```json
{
  "id": "prod-123",
  "name": "iPhone 15 Pro Max",
  "price": 29990000,
  "stockQuantity": 100,
  "images": ["url1", "url2"],
  "variants": [],
  "categoryId": "cat-xyz",
  "sellerId": "seller-xyz",
  "status": "ACTIVE"
}
```

---

### Delete Product (Disable)
**Description**: Ngưng bán sản phẩm (chuyển trạng thái sang DISABLED, không xóa hẳn)

- **Method**: `DELETE`
- **Endpoint**: `/api/products/{{product_id}}`
- **Authentication**: `Bearer Token`

**Expected Response**:
```json
{
  "id": "prod-123",
  "name": "iPhone 15 Pro Max",
  "price": 29990000,
  "stockQuantity": 100,
  "images": ["url1", "url2"],
  "variants": [],
  "categoryId": "cat-xyz",
  "sellerId": "seller-xyz",
  "status": "ACTIVE"
}
```

---

### Upload Product Images
**Description**: Upload ảnh cho sản phẩm lên AWS S3. Trả về danh sách URL ảnh

- **Method**: `POST`
- **Endpoint**: `/api/products/{{product_id}}/images`
- **Authentication**: `Bearer Token`

**Request Body** (FormData):
- `files` (file): Upload 1 hoặc nhiều file ảnh (jpg, png, webp)

**Expected Response**:
```json
[
  "https://s3.bucket.url/image1.jpg",
  "https://s3.bucket.url/image2.jpg"
]
```

---

### Add Product Variant
**Description**: Thêm biến thể (màu sắc, kích cỡ) cho sản phẩm

- **Method**: `POST`
- **Endpoint**: `/api/products/{{product_id}}/variants`
- **Authentication**: `Bearer Token`

**Request Body** (JSON):
```json
{
  "color": "Titan Đen",
  "size": null,
  "additionalPrice": 0,
  "stockQuantity": 50
}
```

**Expected Response**:
```json
{
  "message": "Success",
  "data": {}
}
```

---

### Create Product Review
**Description**: Người dùng đánh giá sản phẩm sau khi mua hàng

- **Method**: `POST`
- **Endpoint**: `/api/products/{{product_id}}/reviews`
- **Authentication**: `Bearer Token`

**Request Body** (JSON):
```json
{
  "rating": 5,
  "comment": "Sản phẩm rất tốt, giao hàng nhanh!"
}
```

**Expected Response**:
```json
{
  "id": "rev-123",
  "productId": "prod-123",
  "userId": "user-xyz",
  "rating": 5,
  "comment": "Sản phẩm tuyệt vời",
  "createdAt": "2024-01-01T10:00:00Z"
}
```

---

### Get Product Reviews
**Description**: Lấy tất cả đánh giá của một sản phẩm (Public)

- **Method**: `GET`
- **Endpoint**: `/api/products/{{product_id}}/reviews`
- **Authentication**: None

**Expected Response**:
```json
[
  {
    "id": "rev-123",
    "productId": "prod-123",
    "userId": "user-xyz",
    "rating": 5,
    "comment": "Sản phẩm tuyệt vời",
    "createdAt": "2024-01-01T10:00:00Z"
  }
]
```

---

## 🛒 Cart Service

### Get Cart
**Description**: Lấy giỏ hàng hiện tại của người dùng.

- **Method**: `GET`
- **Endpoint**: `/api/cart`
- **Authentication**: `X-User-Id` header required

**Expected Response**:
```json
{
  "success": true,
  "data": {
    "userId": "user-xyz",
    "items": [
      {
        "id": "item-123",
        "productId": "prod-123",
        "name": "Áo Thun Nam",
        "price": 150000,
        "quantity": 2,
        "subtotal": 300000
      }
    ],
    "totalQuantity": 2,
    "totalPrice": 300000
  },
  "message": "success"
}
```

---

### Add Cart Item
**Description**: Thêm một sản phẩm vào giỏ hàng.

- **Method**: `POST`
- **Endpoint**: `/api/cart/items` or `/api/cart/add`
- **Authentication**: `X-User-Id` header required

**Request Body** (JSON):
```json
{
  "productId": "prod-123",
  "quantity": 2
}
```

**Expected Response**:
```json
{
  "success": true,
  "message": "Item added"
}
```

---

### Update Cart Item Quantity
**Description**: Cập nhật số lượng sản phẩm trong giỏ hàng.

- **Method**: `PUT`
- **Endpoint**: `/api/cart/items/{{item_id}}?quantity=3`
- **Authentication**: `X-User-Id` header required

**Expected Response**:
```json
{
  "success": true,
  "message": "Updated"
}
```

---

### Remove Cart Item
**Description**: Xóa một mục khỏi giỏ hàng.

- **Method**: `DELETE`
- **Endpoint**: `/api/cart/items/{{item_id}}`
- **Authentication**: `X-User-Id` header required

**Expected Response**:
```json
{
  "success": true,
  "message": "Deleted"
}
```

---

### Clear Cart
**Description**: Xóa toàn bộ giỏ hàng hiện tại.

- **Method**: `DELETE`
- **Endpoint**: `/api/cart`
- **Authentication**: `X-User-Id` header required

**Expected Response**:
```json
{
  "success": true,
  "message": "Cart cleared"
}
```

---

## 🛒 Order Service

### Create Order
**Description**: Tạo đơn hàng mới

- **Method**: `POST`
- **Endpoint**: `/api/orders`
- **Authentication**: `Bearer Token`

**Request Body** (JSON):
```json
{
  "userId": "user-uuid-here",
  "totalPrice": 29990000
}
```

**Expected Response**:
```json
{
  "id": "order-123",
  "userId": "user-xyz",
  "totalPrice": 29990000,
  "status": "PENDING",
  "createdAt": "2024-01-01T10:00:00Z"
}
```

---

### Get All Orders
**Description**: Lấy tất cả đơn hàng

- **Method**: `GET`
- **Endpoint**: `/api/orders`
- **Authentication**: `Bearer Token`

**Expected Response**:
```json
[
  {
    "id": "order-123",
    "userId": "user-xyz",
    "totalPrice": 29990000,
    "status": "PENDING",
    "createdAt": "2024-01-01T10:00:00Z"
  }
]
```

---

### Get Order By ID
**Description**: Lấy chi tiết một đơn hàng theo ID

- **Method**: `GET`
- **Endpoint**: `/api/orders/{{order_id}}`
- **Authentication**: `Bearer Token`

**Expected Response**:
```json
{
  "id": "order-123",
  "userId": "user-xyz",
  "totalPrice": 29990000,
  "status": "PENDING",
  "createdAt": "2024-01-01T10:00:00Z"
}
```

---

### Update Order
**Description**: Cập nhật thông tin đơn hàng

- **Method**: `PUT`
- **Endpoint**: `/api/orders/{{order_id}}`
- **Authentication**: `Bearer Token`

**Request Body** (JSON):
```json
{
  "userId": "user-uuid-here",
  "totalPrice": 25000000
}
```

**Expected Response**:
```json
{
  "id": "order-123",
  "userId": "user-xyz",
  "totalPrice": 29990000,
  "status": "PENDING",
  "createdAt": "2024-01-01T10:00:00Z"
}
```

---

### Delete Order
**Description**: Xóa đơn hàng theo ID

- **Method**: `DELETE`
- **Endpoint**: `/api/orders/{{order_id}}`
- **Authentication**: `Bearer Token`

**Expected Response**:
```json
{
  "id": "order-123",
  "userId": "user-xyz",
  "totalPrice": 29990000,
  "status": "PENDING",
  "createdAt": "2024-01-01T10:00:00Z"
}
```

---

## Notification Service

### Get My Notifications
**Description**: No description provided

- **Method**: `GET`
- **Endpoint**: `/api/notifications?userId={{user_id}}`
- **Authentication**: None

**Expected Response**:
```json
[
  {
    "id": "notif-123",
    "recipientId": "user-xyz",
    "type": "ORDER_UPDATE",
    "title": "Order Placed",
    "message": "Your order has been placed successfully",
    "isRead": false,
    "createdAt": "2024-01-01T10:00:00Z"
  }
]
```

---

### Mark Notification as Read
**Description**: No description provided

- **Method**: `PUT`
- **Endpoint**: `/api/notifications/{{notification_id}}/read`
- **Authentication**: None

**Expected Response**:
```json
{
  "message": "Success",
  "data": {}
}
```

---

### Send Notification (Manual)
**Description**: No description provided

- **Method**: `POST`
- **Endpoint**: `/api/notifications`
- **Authentication**: None

**Request Body** (JSON):
```json
{
    "recipientId": "{{user_id}}",
    "type": "SYSTEM_ALERT",
    "title": "Test Notification",
    "message": "This is a manually sent notification."
}
```

**Expected Response**:
```json
{
  "message": "Success",
  "data": {}
}
```

---

## User Service

### Get Profile
**Description**: No description provided

- **Method**: `GET`
- **Endpoint**: `/api/users/me`
- **Authentication**: None

**Expected Response**:
```json
{
  "id": "user-xyz",
  "email": "user@example.com",
  "role": "USER",
  "fullName": "Nguyen Van A",
  "phone": "0123456789",
  "avatarUrl": "https://s3.bucket.url/avatar.jpg"
}
```

---

### Update Profile
**Description**: No description provided

- **Method**: `PUT`
- **Endpoint**: `/api/users/me`
- **Authentication**: None

**Request Body** (JSON):
```json
{
    "fullName": "Updated Name",
    "phone": "0123456789"
}
```

**Expected Response**:
```json
{
  "id": "user-xyz",
  "email": "user@example.com",
  "role": "USER",
  "fullName": "Nguyen Van A",
  "phone": "0123456789",
  "avatarUrl": "https://s3.bucket.url/avatar.jpg"
}
```

---

### Upload Avatar
**Description**: No description provided

- **Method**: `POST`
- **Endpoint**: `/api/users/avatar`
- **Authentication**: None

**Request Body** (FormData):
- `file` (file): 

**Expected Response**:
```json
{
  "message": "Success",
  "data": {}
}
```

---

### Add Address
**Description**: No description provided

- **Method**: `POST`
- **Endpoint**: `/api/users/address`
- **Authentication**: None

**Request Body** (JSON):
```json
{
    "street": "123 Main St",
    "city": "HCM",
    "state": "HCM",
    "country": "Vietnam",
    "zipCode": "700000"
}
```

**Expected Response**:
```json
{
  "id": "addr-123",
  "street": "123 Main St",
  "city": "HCM",
  "country": "Vietnam"
}
```

---

### Get Addresses
**Description**: No description provided

- **Method**: `GET`
- **Endpoint**: `/api/users/address`
- **Authentication**: None

**Expected Response**:
```json
[
  {
    "id": "addr-123",
    "street": "123 Main St",
    "city": "HCM",
    "country": "Vietnam"
  }
]
```

---

### Update Address
**Description**: No description provided

- **Method**: `PUT`
- **Endpoint**: `/api/users/address/{{address_id}}`
- **Authentication**: None

**Request Body** (JSON):
```json
{
    "street": "456 New St"
}
```

**Expected Response**:
```json
{
  "id": "addr-123",
  "street": "123 Main St",
  "city": "HCM",
  "country": "Vietnam"
}
```

---

### Delete Address
**Description**: No description provided

- **Method**: `DELETE`
- **Endpoint**: `/api/users/address/{{address_id}}`
- **Authentication**: None

**Expected Response**:
```json
{
  "id": "addr-123",
  "street": "123 Main St",
  "city": "HCM",
  "country": "Vietnam"
}
```

---

## Chat Service

### Create/Get Conversation
**Description**: No description provided

- **Method**: `POST`
- **Endpoint**: `/api/chat/conversations`
- **Authentication**: None

**Request Body** (JSON):
```json
{"sellerId": "{{seller_id}}", "productId": "{{product_id}}"}
```

**Expected Response**:
```json
{
  "id": "conv-123",
  "participants": ["user1", "user2"],
  "productId": "prod-123"
}
```

---

### Get My Conversations
**Description**: No description provided

- **Method**: `GET`
- **Endpoint**: `/api/chat/conversations`
- **Authentication**: None

**Expected Response**:
```json
[
  {
    "id": "conv-123",
    "participants": ["user1", "user2"],
    "productId": "prod-123",
    "lastMessage": "Hello",
    "updatedAt": "2024-01-01T10:00:00Z"
  }
]
```

---

### Get Conversation Detail
**Description**: No description provided

- **Method**: `GET`
- **Endpoint**: `/api/chat/conversations/{{conversation_id}}`
- **Authentication**: None

**Expected Response**:
```json
[
  {
    "id": "conv-123",
    "participants": ["user1", "user2"],
    "productId": "prod-123",
    "lastMessage": "Hello",
    "updatedAt": "2024-01-01T10:00:00Z"
  }
]
```

---

### Send Message
**Description**: No description provided

- **Method**: `POST`
- **Endpoint**: `/api/chat/conversations/{{conversation_id}}/messages`
- **Authentication**: None

**Request Body** (JSON):
```json
{"type": "TEXT", "content": "Hello, is this product available?"}
```

**Expected Response**:
```json
[
  {
    "id": "msg-123",
    "senderId": "user1",
    "type": "TEXT",
    "content": "Hello",
    "createdAt": "2024-01-01T10:00:00Z"
  }
]
```

---

### Get Messages
**Description**: No description provided

- **Method**: `GET`
- **Endpoint**: `/api/chat/conversations/{{conversation_id}}/messages?limit=20`
- **Authentication**: None

**Expected Response**:
```json
[
  {
    "id": "msg-123",
    "senderId": "user1",
    "type": "TEXT",
    "content": "Hello",
    "createdAt": "2024-01-01T10:00:00Z"
  }
]
```

---

### Mark as Read
**Description**: No description provided

- **Method**: `PUT`
- **Endpoint**: `/api/chat/conversations/{{conversation_id}}/read`
- **Authentication**: None

**Expected Response**:
```json
{
  "id": "conv-123",
  "participants": ["user1", "user2"],
  "productId": "prod-123"
}
```

---

### Upload Chat Media
**Description**: No description provided

- **Method**: `POST`
- **Endpoint**: `/api/chat/upload?conversationId={{conversation_id}}`
- **Authentication**: None

**Request Body** (FormData):
- `file` (file): 

**Expected Response**:
```json
{
  "message": "Success",
  "data": {}
}
```

---

### Report Conversation
**Description**: Submit a report for a chat conversation or a user in the conversation.

- **Method**: `POST`
- **Endpoint**: `/api/chat/conversations/{{conversation_id}}/report`
- **Authentication**: Required

**Request Body** (JSON):
```json
{
  "reason": "spam",
  "description": "User spam link liên tục",
  "evidenceMessageIds": ["msg-1", "msg-2"]
}
```

**Expected Response**:
```json
{
  "success": true,
  "message": "Report submitted successfully",
  "reportId": "report-123"
}
```

---

### Get My Reports
**Description**: Retrieve reports submitted by the authenticated user.

- **Method**: `GET`
- **Endpoint**: `/api/chat/my-reports`
- **Authentication**: Required

**Expected Response**:
```json
{
  "success": true,
  "data": [
    {
      "reportId": "report-123",
      "conversationId": "conv-123",
      "reason": "SPAM",
      "status": "PENDING"
    }
  ]
}
```

---

### Get Reports by Status (Admin)
**Description**: List reports filtered by status.

- **Method**: `GET`
- **Endpoint**: `/api/chat/admin/reports?status=PENDING`
- **Authentication**: Required (admin)

**Expected Response**:
```json
{
  "success": true,
  "data": [
    {
      "reportId": "report-123",
      "conversationId": "conv-123",
      "status": "PENDING"
    }
  ]
}
```

---

### Get Conversation Reports (Admin)
**Description**: Retrieve all reports for a specific conversation.

- **Method**: `GET`
- **Endpoint**: `/api/chat/conversations/{{conversation_id}}/reports`
- **Authentication**: Required (admin)

**Expected Response**:
```json
{
  "success": true,
  "data": [
    {
      "reportId": "report-123",
      "reason": "spam",
      "status": "PENDING"
    }
  ]
}
```

---

### Update Report Status (Admin)
**Description**: Change the status of a report for moderation workflows.

- **Method**: `PATCH`
- **Endpoint**: `/api/chat/admin/reports/{{report_id}}`
- **Authentication**: Required (admin)

**Request Body** (JSON):
```json
{
  "status": "RESOLVED",
  "adminNote": "Handled"
}
```

**Expected Response**:
```json
{
  "success": true,
  "message": "Report status updated successfully",
  "data": {
    "reportId": "report-123",
    "status": "RESOLVED"
  }
}
```
```

---

