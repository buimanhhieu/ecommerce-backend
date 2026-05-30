# ZORA Ecommerce — Backend

Backend của nền tảng thương mại điện tử ZORA được tổ chức theo mô hình **microservices**. Tất cả request từ frontend đi vào qua một **API Gateway** duy nhất; gateway xác thực JWT, kiểm tra role, rate limit, rồi route đến service tương ứng. Service giao tiếp với nhau qua REST và Apache Kafka.

> Frontend (React) nằm ở `../ecommerce-frontend/`.

---

## Kiến trúc

```
                   ┌────────────────────┐
                   │   React Frontend   │  :5173
                   └─────────┬──────────┘
                             │ HTTPS
                   ┌─────────▼──────────┐
                   │   gateway-service  │  :8080
                   │  (Spring Cloud GW) │
                   │ JWT + Role + RateLimit
                   └─────────┬──────────┘
            ┌────────┬───────┼───────┬─────────┬─────────┐
            │        │       │       │         │         │
     ┌──────▼───┐ ┌──▼──┐ ┌──▼───┐ ┌─▼────┐ ┌──▼────┐ ┌──▼──────┐
     │  auth    │ │user │ │product│ │ cart │ │ order │ │ payment │
     │  :8081   │ │:8082│ │ :8083 │ │:8084 │ │ :8085 │ │  :8086  │
     └──────────┘ └─────┘ └───────┘ └──────┘ └───┬───┘ └─────────┘
                                                 │ Kafka
                                                 ▼
                      ┌──────────────────┐  ┌──────────────┐
                      │ notification svc │  │  chat svc    │
                      │     :8087        │  │   :8088      │
                      │  STOMP/WebSocket │  │  Socket.IO   │
                      │  Kafka consumer  │  │  WebRTC sig. │
                      └──────────────────┘  └──────────────┘
```

---

## Service map

| Service | Port | Stack | Vai trò |
|---------|------|-------|---------|
| gateway-service | 8080 | Spring Cloud Gateway | Entry point duy nhất, JWT auth filter, role filter, rate limit Redis token bucket |
| auth-service | 8081 | Spring Boot, JWT, BCrypt, Redis | Register/login/refresh/logout, OTP email, blacklist token |
| user-service | 8082 | Spring Boot, JPA | Profile, addresses (mặc định / phụ) |
| product-service | 8083 | Spring Boot, JPA, S3 | Catalog, variants, ảnh, review, category |
| cart-service | 8084 | Spring Boot, JPA | Server cart cho user đã login |
| order-service | 8085 | Spring Boot, JPA, Kafka producer | Tạo đơn, validate stock, decrement stock, publish `order_created` |
| payment-service | 8086 | Spring Boot (stub) | Chưa implement — chỉ entry point |
| notification-service | 8087 | Spring Boot, STOMP, Kafka consumer | Push real-time + lưu lịch sử notification |
| chat-service | 8088 | Node.js, Express, Socket.IO, DynamoDB | Chat 1-1, group, WebRTC signaling, file/ảnh upload S3 |
| ai-service | — | Tuỳ implement | Tích hợp AI (xem `ai-service/`) |

---

## Infrastructure

| Thành phần | Image | Mục đích |
|------------|-------|----------|
| PostgreSQL 15 (pgvector) | `pgvector/pgvector:pg15` | DB chính cho auth/user/cart/order/product/notification |
| Redis 7 | `redis:7` | JWT blacklist, rate limit token bucket |
| Apache Kafka | `confluentinc/cp-kafka:7.3.0` | Event giữa services |
| Zookeeper | `confluentinc/cp-zookeeper:7.3.0` | Coordination cho Kafka |
| AWS S3 (ap-southeast-1) | — | Ảnh sản phẩm, avatar, file chat |
| AWS DynamoDB (ap-southeast-2) | — | Storage cho chat-service |

---

## Kafka topics

| Topic | Producer | Consumer | Trạng thái |
|-------|----------|----------|-----------|
| `product_events` | product-service | notification-service | Hoạt động |
| `order_created` | order-service | notification-service | Hoạt động |
| `payment_success` | (chưa có) | notification-service | Chưa có producer |
| `order_shipped` | (chưa có) | notification-service | Chưa có producer |

---

## Database schema (tóm tắt)

| Service | DB | Bảng chính |
|---------|----|------------|
| auth-service | `ecommerce` | `users`, `user_profile`, `refresh_tokens` |
| user-service | `ecommerce` | `users` (bảng riêng), `addresses` |
| cart-service | `ecommerce` | `carts`, `cart_items` |
| product-service | `product_db` | `products`, `product_images`, `product_variants`, `product_reviews`, `categories` |
| order-service | `order_db` | `orders`, `order_items` |
| notification-service | `ecommerce` | `notifications` |
| chat-service | DynamoDB | `conversations`, `messages`, `groups`, `group_members`, `group_messages`, `group_pins`, `polls`, `poll_votes`, `reminders` |

> auth-service và user-service dùng chung database `ecommerce` nhưng có 2 bảng `users` riêng biệt. `userId` phải khớp giữa hai service.

---

## Gateway routing

| Path prefix | Forward đến | Port |
|-------------|-------------|------|
| `/api/auth/**` | auth-service | 8081 |
| `/api/users/**` | user-service | 8082 |
| `/api/products/**` | product-service | 8083 |
| `/api/cart/**` | cart-service | 8084 |
| `/api/orders/**` | order-service | 8085 |
| `/api/payments/**` | payment-service | 8086 |
| `/api/notifications/**` | notification-service | 8087 |
| `/api/chat/**` | chat-service | 8088 |
| `/socket.io/**` | chat-service | 8088 |
| `/ws/**` | notification-service | 8087 |

JWT filter inject các header sau cho downstream service:

```
X-User-Id:    <UUID lấy từ JWT subject>
X-Role:       USER | SELLER | ADMIN
X-User-Email: <email từ JWT claim>
```

### Role-based access

- `POST/PUT/DELETE /api/products/**` → SELLER hoặc ADMIN
- `GET /api/orders` (list all) → ADMIN
- `PATCH /api/orders/:id/status` → SELLER hoặc ADMIN
- Còn lại chỉ cần JWT hợp lệ

---

## Yêu cầu

- Docker ≥ 24 + Docker Compose v2
- Java 17 (nếu build từng service ngoài container)
- Maven 3.9+
- Node.js ≥ 18 (cho chat-service)
- AWS credentials có quyền `s3:PutObject/GetObject` trên các bucket cấu hình và `dynamodb:*` cho table chat
- 8 GB RAM trở lên (Kafka + PostgreSQL + 8 service Spring Boot khá nặng)

---

## Cài đặt & chạy với Docker Compose

```bash
# 1. Tạo file .env (xem mẫu bên dưới)
cp .env.example .env  # nếu chưa có .env.example, dùng mẫu trong README

# 2. Build & up toàn bộ stack
docker compose up -d --build

# 3. Theo dõi log
docker compose logs -f gateway-service

# 4. Dừng
docker compose down
```

Sau khi tất cả service health, frontend kết nối tới `http://localhost:8080`.

### Production compose

Dùng `docker-compose.prod.yml` để chạy bản production (Caddy reverse proxy, image từ GHCR). Cấu hình `.env.prod` riêng — xem `.env.prod.example`.

```bash
docker compose -f docker-compose.prod.yml up -d
```

---

## Biến môi trường (`.env`)

Mẫu tối thiểu:

```env
# App
NODE_ENV=development
PORT=8000

# PostgreSQL (root password được hardcode "root" trong compose dev)
POSTGRES_HOST=postgres
POSTGRES_PORT=5432
POSTGRES_USER=postgres
POSTGRES_DB=ecommerce

# Redis
REDIS_HOST=redis
REDIS_PORT=6379

# JWT
JWT_SECRET=<chuoi-bi-mat-toi-thieu-256-bit>
JWT_ACCESS_EXPIRATION=900000        # 15 phút (ms)
JWT_REFRESH_EXPIRATION=604800000    # 7 ngày (ms)

# Kafka
KAFKA_BOOTSTRAP_SERVERS=kafka:29092

# AWS S3 (ảnh sản phẩm, avatar, file chat)
AWS_REGION=ap-southeast-1
AWS_ACCESS_KEY_ID=<...>
AWS_SECRET_ACCESS_KEY=<...>
AWS_S3_BUCKET_PRODUCT=<bucket>
AWS_S3_BUCKET_AVATAR=<bucket>
AWS_S3_BUCKET_CHAT=<bucket>

# AWS DynamoDB (chat)
AWS_DYNAMODB_REGION=ap-southeast-2

# SMTP (gửi OTP email)
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=<...>
MAIL_PASSWORD=<app-password>

# Service URLs nội bộ (compose network)
GATEWAY_SERVICE_URL=gateway-service:8080
AUTH_SERVICE_URL=auth-service:8081
USER_SERVICE_URL=user-service:8082
PRODUCT_SERVICE_URL=product-service:8083
CART_SERVICE_URL=cart-service:8084
ORDER_SERVICE_URL=order-service:8085
PAYMENT_SERVICE_URL=payment-service:8086
NOTIFICATION_SERVICE_URL=notification-service:8087
CHAT_SERVICE_URL=chat-service:8088
```

---

## Chạy từng service riêng (Spring Boot)

```bash
cd auth-service
./mvnw spring-boot:run     # cần postgres/redis/kafka đã chạy sẵn
```

Hoặc dùng IDE — mỗi service là Maven project độc lập với `application.yml` riêng. Profile mặc định đọc env từ shell.

---

## Chat service (Node.js)

```bash
cd chat-service
npm install
npm run dev    # nodemon
# hoặc
npm start
```

Cần biến `AWS_*`, `DYNAMODB_*`, `JWT_SECRET`.

---

## Database

- File `init-db.sql` được mount vào container Postgres ở `docker-entrypoint-initdb.d/` → chạy 1 lần khi DB khởi tạo lần đầu. Tạo các database `ecommerce`, `product_db`, `order_db`.
- Backup / restore: `./backup-db.sh` và `./restore-db.sh`.
- Có sẵn `seed_*.sql` để tạo dữ liệu mẫu, **mặc định KHÔNG tự động nạp** — phải `psql -f` thủ công nếu cần.

---

## Real-time endpoints

| Endpoint | Service | Giao thức |
|----------|---------|----------|
| `ws://<host>/ws` | notification-service | STOMP / SockJS, subscribe `/topic/notifications/{userId}` |
| `ws://<host>/socket.io` | chat-service | Socket.IO (chat, presence, WebRTC signaling) |

Frontend kết nối với JWT trong query/auth.

---

## API documentation

- Tổng quan request/response: [`API_DOCUMENTATION.md`](API_DOCUMENTATION.md)
- Checkout flow: [`CHECKOUT_API.md`](CHECKOUT_API.md)
- Postman collection: [`ecommerce-postman-collection.json`](ecommerce-postman-collection.json), [`cart-service-postman-collection.json`](cart-service-postman-collection.json), [`postman-checkout-collection.json`](postman-checkout-collection.json)
- Audit chi tiết kiến trúc & bug: [`PROJECT_KNOWLEDGE.md`](PROJECT_KNOWLEDGE.md), [`../CLAUDE.md`](../CLAUDE.md)

---

## Bug / debt đã biết

Tổng hợp trong [`../CLAUDE.md`](../CLAUDE.md). Các điểm cần ưu tiên xử lý:

1. `OrderRequest.totalPrice` do client gửi, server không tính lại → **security bug**.
2. Decrement stock và publish Kafka không trong distributed transaction → cần outbox / saga.
3. `ProductStatus` enum backend chỉ có `ACTIVE/DISABLED` (frontend gửi `INACTIVE` sẽ reject).
4. Sort sản phẩm không có hiệu lực — query thiếu `ORDER BY` theo `sort` param.
5. Server cart `CartItemResponse` thiếu `name`, thiếu `totalQuantity`.
6. OTP dùng `java.util.Random` thay vì `SecureRandom`.
7. `getMyOrders` / `getSellerOrders` không phân trang.
8. payment-service chưa được implement (chỉ entry point).

---

## Cấu trúc thư mục

```
ecommerce-platform/
├── docker-compose.yml         # Stack dev
├── docker-compose.prod.yml    # Stack prod (Caddy + GHCR)
├── Caddyfile                  # Reverse proxy cho prod
├── init-db.sql                # Khởi tạo schema lần đầu
├── seed_*.sql                 # Dữ liệu mẫu (không tự load)
├── backup-db.sh / restore-db.sh
├── gateway-service/           # Spring Cloud Gateway
├── auth-service/              # Spring Boot
├── user-service/              # Spring Boot
├── product-service/           # Spring Boot
├── cart-service/              # Spring Boot
├── order-service/             # Spring Boot
├── payment-service/           # Spring Boot (stub)
├── notification-service/      # Spring Boot + STOMP
├── chat-service/              # Node.js + Socket.IO
└── ai-service/                # AI integration
```

---

## Liên kết

- Frontend: [`../ecommerce-frontend/`](../ecommerce-frontend/)
- Project audit & mức độ hoàn thiện từng feature: [`../CLAUDE.md`](../CLAUDE.md)
- Deploy plan: [`../DEPLOY.md`](../DEPLOY.md), [`../DEPLOY_PLAN.md`](../DEPLOY_PLAN.md)
