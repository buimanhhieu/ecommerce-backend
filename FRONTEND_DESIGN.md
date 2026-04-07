# FRONTEND DESIGN DOCUMENT — E-Commerce Platform

> **Mục đích tài liệu này:** Đây là bộ quy tắc bắt buộc (mandatory ruleset) dành cho bất kỳ AI tool nào (v0, Cursor, Copilot, ...) hoặc lập trình viên tham gia xây dựng Frontend. Mọi component, service, hook, và page PHẢI tuân theo tài liệu này. Không được phán đoán (hallucinate) thêm API endpoint hay cấu trúc dữ liệu ngoài những gì đã định nghĩa ở đây.

---

## 1. TECH STACK BẮT BUỘC

| Lớp | Công nghệ | Phiên bản yêu cầu |
|-----|-----------|-------------------|
| Framework | **React.js** | 18.x |
| Build Tool | **Vite** | 5.x (KHÔNG dùng CRA) |
| Ngôn ngữ | **TypeScript** | 5.x (Bắt buộc, KHÔNG dùng JavaScript thuần) |
| Styling | **Tailwind CSS** | 3.x |
| UI Components | **shadcn/ui** | Latest (built on Radix UI) |
| Routing | **React Router DOM** | v6.x |
| State Management | **Zustand** | 4.x (KHÔNG dùng Redux) |
| Data Fetching | **TanStack Query (React Query)** | v5.x |
| HTTP Client | **Axios** | 1.x |
| Realtime | **socket.io-client** | 4.x |
| Form Handling | **React Hook Form + Zod** | Latest |
| Icons | **Lucide React** | Latest |
| Notifications | **Sonner (Toast)** | Latest |
| Testing | **Vitest + React Testing Library** | Latest |

---

## 2. CẤU TRÚC THƯ MỤC (Bắt buộc tuân theo)

```
ecommerce-frontend/
├── public/
├── src/
│   ├── assets/               # Ảnh, font, svg tĩnh
│   ├── components/           # Shared/Reusable components
│   │   ├── ui/               # Shadcn components (auto-generated, KHÔNG sửa thủ công)
│   │   ├── layout/           # Header, Footer, Sidebar, MainLayout
│   │   └── common/           # Button, Modal, Spinner, EmptyState, ErrorBoundary
│   ├── features/             # Feature-based modules (xem mục 4)
│   │   ├── auth/
│   │   ├── product/
│   │   ├── cart/
│   │   ├── order/
│   │   ├── user/
│   │   ├── chat/
│   │   └── notification/
│   ├── hooks/                # Custom hooks dùng chung (useDebounce, useIntersectionObserver...)
│   ├── lib/
│   │   ├── axios.ts          # Axios instance với interceptors
│   │   ├── queryClient.ts    # TanStack Query global config
│   │   └── socket.ts         # Socket.IO singleton
│   ├── stores/               # Zustand stores (cartStore, authStore, chatStore)
│   ├── types/                # Global TypeScript types & interfaces
│   │   ├── api.types.ts      # Response/Request types từ API
│   │   └── index.ts
│   ├── utils/                # Pure utility functions (format, validate, transform)
│   ├── router/               # Route definitions (React Router)
│   │   └── index.tsx
│   ├── App.tsx
│   └── main.tsx
├── .env.local
├── .env.example
├── tailwind.config.ts
├── vite.config.ts
└── tsconfig.json
```

**Quy tắc:** Mỗi folder trong `features/` PHẢI có cấu trúc internal riêng:
```
features/product/
├── components/     # Components dùng riêng cho feature này
├── hooks/          # Custom hooks riêng (useProducts, useProductDetail)
├── services/       # Hàm gọi API riêng (productService.ts)
├── types/          # Types riêng của feature
└── pages/          # Page-level components
    ├── ProductListPage.tsx
    └── ProductDetailPage.tsx
```

---

## 3. KẾT NỐI BACKEND — API & NETWORKING

### 3.1 Thông tin Endpoint
- **Gateway URL (REST API):** `http://localhost:8080`
- **Chat Socket.IO URL:** `http://localhost:8088` (KẾT NỐI TRỰC TIẾP, KHÔNG qua Gateway)
- Biến môi trường: `VITE_API_BASE_URL=http://localhost:8080` và `VITE_SOCKET_URL=http://localhost:8088`

### 3.2 Cấu hình Axios Instance (`src/lib/axios.ts`) — Bắt buộc
```typescript
// ĐÂY LÀ FILE CHUẨN. Mọi API call PHẢI đi qua instance này.
import axios from 'axios';

const api = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL,
  timeout: 10000, // 10 giây timeout
  headers: { 'Content-Type': 'application/json' },
});

// Request Interceptor: Tự động đính kèm Access Token
api.interceptors.request.use((config) => {
  const token = localStorage.getItem('access_token');
  if (token) config.headers.Authorization = `Bearer ${token}`;
  return config;
});

// Response Interceptor: Xử lý hết hạn token tự động (Silent Refresh)
api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config;
    if (error.response?.status === 401 && !originalRequest._retry) {
      originalRequest._retry = true;
      try {
        const refreshToken = localStorage.getItem('refresh_token');
        const res = await axios.post(`${import.meta.env.VITE_API_BASE_URL}/api/auth/refresh`, { refreshToken });
        const newToken = res.data.data.accessToken;
        localStorage.setItem('access_token', newToken);
        originalRequest.headers.Authorization = `Bearer ${newToken}`;
        return api(originalRequest);
      } catch {
        // Refresh thất bại → Logout
        localStorage.clear();
        window.location.href = '/login';
      }
    }
    return Promise.reject(error);
  }
);
export default api;
```

### 3.3 Cấu hình Socket.IO Singleton (`src/lib/socket.ts`) — Bắt buộc
```typescript
import { io, Socket } from 'socket.io-client';

let socket: Socket | null = null;

export const getSocket = (): Socket => {
  if (!socket) {
    socket = io(import.meta.env.VITE_SOCKET_URL, {
      auth: { token: localStorage.getItem('access_token') },
      transports: ['websocket'], // KHÔNG dùng long-polling
      reconnection: true,
      reconnectionAttempts: 5,
      reconnectionDelay: 2000,
    });
  }
  return socket;
};

export const disconnectSocket = () => {
  socket?.disconnect();
  socket = null;
};
```

### 3.4 Pattern Service Layer — Bắt buộc tuân theo
Mỗi feature PHẢI có một file `services/` riêng. **TUYỆT ĐỐI KHÔNG được gọi `api.get/post` trực tiếp trong Component.**

```typescript
// features/product/services/productService.ts — VÍ DỤ CHUẨN
import api from '@/lib/axios';
import type { Product, ProductsResponse, CreateProductPayload } from '../types';

const BASE = '/api/products';

export const productService = {
  getAll: (params?: Record<string, unknown>) =>
    api.get<ProductsResponse>(BASE, { params }).then((r) => r.data),

  getById: (id: string) =>
    api.get<{ data: Product }>(`${BASE}/${id}`).then((r) => r.data.data),

  create: (payload: CreateProductPayload) =>
    api.post<{ data: Product }>(BASE, payload).then((r) => r.data.data),

  update: (id: string, payload: Partial<CreateProductPayload>) =>
    api.put<{ data: Product }>(`${BASE}/${id}`, payload).then((r) => r.data.data),
};
```

---

## 4. DANH SÁCH MODULE VÀ API TƯƠNG ỨNG

### Module 1: Auth (Xác thực)
| Method | Endpoint | Mô tả |
|--------|----------|-------|
| POST | `/api/auth/register` | Đăng ký tài khoản |
| POST | `/api/auth/login` | Đăng nhập, nhận `accessToken` + `refreshToken` |
| POST | `/api/auth/refresh` | Làm mới Access Token bằng Refresh Token |
| POST | `/api/auth/logout` | Đăng xuất |
| POST | `/api/auth/verify-email` | Xác thực email bằng OTP |
| PUT | `/api/auth/change-password` | Đổi mật khẩu |

**Auth Response Structure:**
```typescript
interface AuthResponse {
  success: boolean;
  data: {
    accessToken: string;
    refreshToken: string;
    user: { id: string; email: string; role: 'USER' | 'SELLER' | 'ADMIN'; }
  }
}
```
**Lưu trữ:** `accessToken` → `localStorage.access_token`, `refreshToken` → `localStorage.refresh_token`. `userId` và `role` → **Zustand `authStore`**.

---

### Module 2: Product & Category
| Method | Endpoint | Mô tả |
|--------|----------|-------|
| GET | `/api/products?page=0&size=10&keyword=` | Danh sách sản phẩm có phân trang |
| GET | `/api/products/{id}` | Chi tiết sản phẩm |
| GET | `/api/categories` | Danh sách danh mục |
| POST | `/api/products/{id}/reviews` | Đánh giá sản phẩm (cần Auth) |
| GET | `/api/products/{id}/reviews` | Lấy đánh giá |

---

### Module 3: Cart & Order
| Method | Endpoint | Mô tả |
|--------|----------|-------|
| GET | `/api/cart` | Lấy giỏ hàng hiện tại |
| POST | `/api/cart/items` | Thêm sản phẩm vào giỏ |
| PUT | `/api/cart/items/{id}` | Cập nhật số lượng |
| DELETE | `/api/cart/items/{id}` | Xóa item |
| POST | `/api/orders` | Tạo đơn hàng |
| GET | `/api/orders` | Lịch sử đơn hàng |

---

### Module 4: User Profile
| Method | Endpoint | Mô tả |
|--------|----------|-------|
| GET | `/api/users/profile` | Lấy thông tin cá nhân |
| PUT | `/api/users/profile` | Cập nhật thông tin |
| POST | `/api/users/avatar` | Upload ảnh đại diện |
| POST | `/api/users/addresses` | Thêm địa chỉ |
| GET | `/api/users/addresses` | Danh sách địa chỉ |

---

### Module 5: Chat (Realtime)
**REST API (qua Gateway port 8080):**

| Method | Endpoint | Mô tả |
|--------|----------|-------|
| POST | `/api/chat/conversations` | Tạo/lấy hội thoại. Body: `{ sellerId, productId }` |
| GET | `/api/chat/conversations` | Danh sách hội thoại của tôi |
| GET | `/api/chat/conversations/{id}/messages` | Lịch sử tin nhắn (có phân trang cursor) |
| PUT | `/api/chat/conversations/{id}/read` | Đánh dấu đã đọc |
| POST | `/api/chat/upload` | Upload ảnh/file (multipart/form-data) |

**Socket.IO Events (kết nối trực tiếp port 8088):**

```typescript
// Client → Server (EMIT)
socket.emit('join_conversation', { conversationId });
socket.emit('send_message', { conversationId, type: 'TEXT' | 'IMAGE', content: string });
socket.emit('typing', { conversationId, isTyping: boolean });
socket.emit('mark_read', { conversationId });

// Server → Client (ON)
socket.on('new_message', (message: Message) => { /* Thêm vào danh sách */ });
socket.on('user_typing', ({ userId, isTyping }) => { /* Hiện "... đang nhập" */ });
socket.on('message_read', ({ conversationId }) => { /* Cập nhật trạng thái đã đọc */ });
```

---

## 5. NGUYÊN TẮC CLEAN CODE & SOLID

### 5.1 Nguyên tắc SOLID áp dụng trong React

| Nguyên tắc | Cách áp dụng trong React |
|-----------|--------------------------|
| **S** - Single Responsibility | Mỗi component CHỈ làm 1 việc. Tách `ProductCard` ra khỏi `ProductList`. Tách logic ra Custom Hook. |
| **O** - Open/Closed | Dùng Props và Composition để mở rộng. Không sửa component cũ, thêm variant mới qua `props`. |
| **L** - Liskov Substitution | Component con phải thay thế được component cha trong context tương tự. |
| **I** - Interface Segregation | Không truyền toàn bộ object cồng kềnh vào component. Chỉ truyền đúng props cần thiết. |
| **D** - Dependency Inversion | Component UI KHÔNG tự gọi API. Phụ thuộc vào `props` hoặc `hook` được inject từ ngoài. |

### 5.2 Quy tắc cụ thể — Bắt buộc

**a. Custom Hook tách Logic ra khỏi UI:**
```typescript
// ✅ ĐÚNG
const { products, isLoading, error } = useProducts({ page: 1, size: 10 });
return <ProductList products={products} isLoading={isLoading} />;

// ❌ SAI: Gọi axios trực tiếp trong component
const [products, setProducts] = useState([]);
useEffect(() => { axios.get('/api/products').then(...) }, []);
```

**b. Mỗi Component KHÔNG được quá 200 dòng.** Nếu quá, tách nhỏ ra.

**c. Prop Types với TypeScript:**
```typescript
// ✅ ĐÚNG
interface ProductCardProps {
  id: string;
  name: string;
  price: number;
  imageUrl: string;
  onAddToCart: (id: string) => void;
}
```

**d. Tránh "Prop Drilling":** Nếu truyền prop quá 2 cấp, dùng Zustand store hoặc React Context thay thế.

**e. Không có `any` trong TypeScript.** Mọi type PHẢI được định nghĩa.

---

## 6. PERFORMANCE — Chịu Tải Cao & Phản Hồi Nhanh

### 6.1 Code Splitting & Lazy Loading — Bắt buộc cho mọi route
```typescript
// router/index.tsx — MỌI PAGE phải dùng lazy loading
import { lazy, Suspense } from 'react';
const ProductListPage = lazy(() => import('@/features/product/pages/ProductListPage'));
const ChatPage = lazy(() => import('@/features/chat/pages/ChatPage'));

// Bọc router bằng Suspense
<Route path="/products" element={<Suspense fallback={<PageSkeleton />}><ProductListPage /></Suspense>} />
```

### 6.2 Caching với TanStack Query — Bắt buộc
```typescript
// Cấu hình global (src/lib/queryClient.ts)
import { QueryClient } from '@tanstack/react-query';
export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      staleTime: 1000 * 60 * 5,      // 5 phút: dữ liệu coi là "mới" trong 5 phút
      gcTime: 1000 * 60 * 10,         // 10 phút: giữ trong bộ nhớ cache
      retry: 2,                        // Thử lại 2 lần nếu lỗi
      refetchOnWindowFocus: false,     // Không tự fetch lại khi focus tab
    },
  },
});
```

### 6.3 Danh sách dài — Dùng Virtual Scrolling
- Với danh sách > 50 items (sản phẩm, tin nhắn, thông báo): Dùng **`@tanstack/react-virtual`**.
- KHÔNG render toàn bộ danh sách dài vào DOM.

### 6.4 Tối ưu Re-render
```typescript
// ✅ Dùng React.memo cho component thuần hiển thị
export const ProductCard = React.memo(({ product }: ProductCardProps) => { ... });

// ✅ Dùng useCallback cho hàm được truyền qua props
const handleAddToCart = useCallback((id: string) => { addItem(id); }, [addItem]);

// ✅ Dùng useMemo cho tính toán phức tạp
const sortedProducts = useMemo(() =>
  products.sort((a, b) => b.price - a.price), [products]
);
```

### 6.5 Ảnh — Tối ưu bắt buộc
- Luôn dùng thuộc tính `loading="lazy"` cho thẻ `<img>`.
- Luôn định nghĩa `width` và `height` để tránh layout shift (CLS).
- Ảnh từ S3 (`ecommerce-chat-service`): Hiển thị thẳng URL từ response API.

### 6.6 Skeleton Loading — Phải có ở mọi nơi
- Mọi state đang tải (`isLoading: true`) PHẢI hiển thị **Skeleton UI** thay vì spinner vòng tròn.
- Skeleton phải có cùng hình dạng với nội dung thực để tránh layout shift.

---

## 7. STATE MANAGEMENT VỚI ZUSTAND

### Quy tắc chung:
- Chỉ lưu vào Zustand những gì cần **global và persist**: `authStore` (user, token), `cartStore` (cart items), `chatStore` (conversation active).
- **State cục bộ** của component dùng `useState`. **State của server** (danh sách sản phẩm...) dùng TanStack Query. **KHÔNG** dùng Zustand để cache server data.

### Cấu trúc Store chuẩn:
```typescript
// stores/authStore.ts
import { create } from 'zustand';
import { persist } from 'zustand/middleware';

interface AuthState {
  user: User | null;
  isAuthenticated: boolean;
  setUser: (user: User) => void;
  logout: () => void;
}

export const useAuthStore = create<AuthState>()(
  persist(
    (set) => ({
      user: null,
      isAuthenticated: false,
      setUser: (user) => set({ user, isAuthenticated: true }),
      logout: () => {
        localStorage.removeItem('access_token');
        localStorage.removeItem('refresh_token');
        set({ user: null, isAuthenticated: false });
      },
    }),
    { name: 'auth-storage' } // persist vào localStorage
  )
);
```

---

## 8. FORM HANDLING VỚI REACT HOOK FORM + ZOD

```typescript
// Ví dụ chuẩn: Form Đăng nhập
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';

const loginSchema = z.object({
  email: z.string().email('Email không hợp lệ'),
  password: z.string().min(6, 'Mật khẩu ít nhất 6 ký tự'),
});

type LoginForm = z.infer<typeof loginSchema>; // Tự sinh TypeScript type từ Zod schema

const { register, handleSubmit, formState: { errors, isSubmitting } } = useForm<LoginForm>({
  resolver: zodResolver(loginSchema),
});
```

---

## 9. XỬ LÝ LỖI — Error Handling

### 9.1 Error Boundary (Bắt lỗi Runtime React)
```typescript
// components/common/ErrorBoundary.tsx — Bắt buộc bọc quanh mỗi Feature route
import { ErrorBoundary } from 'react-error-boundary';
<ErrorBoundary fallback={<ErrorPage />}>
  <ProductListPage />
</ErrorBoundary>
```

### 9.2 Xử lý lỗi API thống nhất
```typescript
// hooks/useApiError.ts
export const useApiError = () => {
  const showError = (error: unknown) => {
    if (axios.isAxiosError(error)) {
      const message = error.response?.data?.message || error.response?.data?.error || 'Có lỗi xảy ra';
      toast.error(message);
    }
  };
  return { showError };
};
```

### 9.3 Quy tắc hiển thị lỗi
- **4xx errors:** Hiển thị thông báo lỗi cụ thể từ `error.response.data.error` cho người dùng.
- **5xx errors:** Hiển thị toast chung: *"Hệ thống đang gặp sự cố, vui lòng thử lại."*
- **Network errors:** Hiển thị toast: *"Không thể kết nối mạng."*

---

## 10. ROUTING & PHÂN QUYỀN

### Cấu trúc Route
```typescript
// Các route không cần đăng nhập
/                     → Trang chủ
/login                → Đăng nhập
/register             → Đăng ký
/products             → Danh sách sản phẩm
/products/:id         → Chi tiết sản phẩm

// Route yêu cầu đăng nhập (role: USER hoặc SELLER)
/profile              → Thông tin cá nhân
/orders               → Lịch sử đơn hàng
/cart                 → Giỏ hàng
/chat                 → Chat

// Route chỉ dành cho SELLER
/seller/products      → Quản lý sản phẩm
/seller/orders        → Quản lý đơn hàng
```

### Protected Route Component
```typescript
// router/ProtectedRoute.tsx
const ProtectedRoute = ({ allowedRoles }: { allowedRoles?: string[] }) => {
  const { user, isAuthenticated } = useAuthStore();
  if (!isAuthenticated) return <Navigate to="/login" replace />;
  if (allowedRoles && !allowedRoles.includes(user!.role)) return <Navigate to="/" replace />;
  return <Outlet />;
};
```

---

## 11. QUY TẮC ĐẶT TÊN

| Loại | Convention | Ví dụ |
|------|-----------|-------|
| Component | PascalCase | `ProductCard.tsx`, `ChatWindow.tsx` |
| Hook | camelCase, bắt đầu `use` | `useProducts.ts`, `useChat.ts` |
| Service | camelCase, kết thúc `Service` | `productService.ts` |
| Store | camelCase, kết thúc `Store` | `authStore.ts`, `cartStore.ts` |
| Types/Interface | PascalCase | `Product`, `ApiResponse<T>` |
| Constants | SCREAMING_SNAKE_CASE | `MAX_FILE_SIZE`, `API_TIMEOUT` |
| CSS class | Tailwind utility | Không đặt tên class riêng |
| Folder | kebab-case | `product-detail/`, `user-profile/` |

---

## 12. BIẾN MÔI TRƯỜNG `.env.local` — Bắt buộc

```bash
# .env.local — Không được commit file này lên Git
VITE_API_BASE_URL=http://localhost:8080
VITE_SOCKET_URL=http://localhost:8088

# .env.example — File này PHẢI được commit để làm mẫu
VITE_API_BASE_URL=http://localhost:8080
VITE_SOCKET_URL=http://localhost:8088
```

---

## 13. QUY TRÌNH LÀM VIỆC VỚI V0.DEV

Khi dùng v0.dev để làm đẹp giao diện, bắt buộc gửi kèm prompt sau:

> *"Đây là code React TypeScript của component [TÊN COMPONENT]. Hãy làm lại phần JSX/TSX để giao diện đẹp, hiện đại và responsive hơn, sử dụng Tailwind CSS và shadcn/ui. YÊU CẦU BẮT BUỘC: (1) Không được thêm/xoá/đổi tên bất kỳ props nào. (2) Không được xoá hoặc đổi tên bất kỳ hook, hàm event handler nào (onClick, onSubmit...). (3) Không được thêm useState hay useEffect mới. (4) Chỉ được phép thay đổi phần return JSX và import thêm shadcn/ui components."*

---

## 14. CHECKLIST TRƯỚC KHI MERGE CODE

- [ ] Không có lỗi TypeScript (`npx tsc --noEmit` phải pass).
- [ ] Không có `any` type trong code mới.
- [ ] Mọi API call đi qua `services/` layer, không gọi thẳng trong component.
- [ ] Mọi page đều có `Suspense` + Skeleton loading.
- [ ] Mọi form đều dùng React Hook Form + Zod validation.
- [ ] Đã thêm `React.memo` cho các component render nhiều trong danh sách.
- [ ] Không có `console.log` còn sót trong code.
- [ ] Đã xử lý cả trường hợp `isError` (không chỉ `isLoading`).

---

## 15. TASK BREAKDOWN — Chia nhỏ cho AI làm từng phần

> **Hướng dẫn sử dụng:** Mỗi task dưới đây là **một session riêng biệt** gửi cho AI (v0/Cursor). Mỗi session CHỈ làm đúng phần được giao. Bắt buộc đọc file `FRONTEND_DESIGN.md` trước mỗi session. Hoàn thành task trước, commit code, rồi mới chuyển sang task tiếp theo.

---

### 🏗️ PHASE 0 — Khởi tạo Project (1 session)

#### Task 0.1 — Bootstrap Project
```
Khởi tạo project React với Vite + TypeScript tên là "ecommerce-frontend".

Việc cần làm:
1. Chạy: npm create vite@latest ecommerce-frontend -- --template react-ts
2. Cài toàn bộ package: tailwindcss, shadcn/ui, react-router-dom@6,
   zustand, @tanstack/react-query@5, axios, socket.io-client,
   react-hook-form, @hookform/resolvers, zod, lucide-react, sonner,
   @tanstack/react-virtual
3. Tạo file cấu trúc thư mục đầy đủ như mục 2 trong FRONTEND_DESIGN.md
   (tạo file index.ts rỗng trong mỗi folder để giữ cấu trúc)
4. Tạo src/lib/axios.ts — copy NGUYÊN XI từ mục 3.2
5. Tạo src/lib/queryClient.ts — copy NGUYÊN XI từ mục 6.2
6. Tạo src/lib/socket.ts — copy NGUYÊN XI từ mục 3.3
7. Tạo .env.local và .env.example như mục 12
8. Cấu hình tailwind.config.ts và tsconfig paths alias "@/*" → "src/*"
9. Tạo src/main.tsx bọc app bằng QueryClientProvider + BrowserRouter + Toaster (sonner)

Kết quả: project chạy được `npm run dev` không có lỗi nào.
```

---

### 🔐 PHASE 1 — Authentication (3 tasks)

#### Task 1.1 — Types & Service Layer Auth
```
Tạo TypeScript types và service layer cho Auth module.
Không tạo UI, chỉ tạo logic thuần.

Files cần tạo:
1. src/types/api.types.ts — định nghĩa:
   - interface ApiResponse<T> { success: boolean; data: T; message?: string; error?: string; }
   - interface User { id: string; email: string; role: 'USER' | 'SELLER' | 'ADMIN'; }
   - interface AuthTokens { accessToken: string; refreshToken: string; user: User; }
   - interface LoginPayload { email: string; password: string; }
   - interface RegisterPayload { email: string; password: string; firstName: string; lastName: string; }

2. src/stores/authStore.ts — copy cấu trúc từ mục 7 FRONTEND_DESIGN.md

3. src/features/auth/services/authService.ts:
   - login(payload: LoginPayload) → POST /api/auth/login
   - register(payload: RegisterPayload) → POST /api/auth/register
   - logout() → POST /api/auth/logout
   - refreshToken(token: string) → POST /api/auth/refresh
   - verifyEmail(email: string, otp: string) → POST /api/auth/verify-email
   - changePassword(oldPassword: string, newPassword: string) → PUT /api/auth/change-password

4. src/features/auth/hooks/useAuth.ts:
   - useLogin() → useMutation gọi authService.login, lưu token và user vào authStore
   - useRegister() → useMutation gọi authService.register
   - useLogout() → gọi authStore.logout() và authService.logout()
```

#### Task 1.2 — UI: Trang Login & Register (thô, không cần đẹp)
```
Tạo 2 trang Login và Register đơn giản (chưa cần đẹp).
Dùng React Hook Form + Zod validation như mục 8 FRONTEND_DESIGN.md.

Files cần tạo:
1. src/features/auth/pages/LoginPage.tsx:
   - Form: email, password
   - Zod schema: email required, password min 6 ký tự
   - Submit → gọi useLogin() hook từ Task 1.1
   - Sau login thành công → navigate('/') 
   - Link sang trang Register

2. src/features/auth/pages/RegisterPage.tsx:
   - Form: email, password, confirmPassword, firstName, lastName
   - Zod: confirmPassword phải khớp password
   - Submit → gọi useRegister() hook
   - Sau đăng ký → navigate('/verify-email')

3. src/features/auth/pages/VerifyEmailPage.tsx:
   - Form: email, otp (6 số)
   - Gọi authService.verifyEmail

Chưa cần làm đẹp. Chỉ cần form chạy được, validation hiện lỗi, gọi API thật.
```

#### Task 1.3 — Router + Protected Routes
```
Tạo hệ thống routing đầy đủ cho toàn bộ app.

Files cần tạo/sửa:
1. src/router/ProtectedRoute.tsx — copy từ mục 10 FRONTEND_DESIGN.md
2. src/router/index.tsx — khai báo TẤT CẢ routes sau (dùng lazy loading):
   - / → HomePage (tạo placeholder trống)
   - /login → LoginPage
   - /register → RegisterPage
   - /verify-email → VerifyEmailPage
   - /products → ProductListPage (placeholder)
   - /products/:id → ProductDetailPage (placeholder)
   - Protected (USER|SELLER):
     - /cart → CartPage (placeholder)
     - /orders → OrderListPage (placeholder)
     - /orders/:id → OrderDetailPage (placeholder)
     - /profile → ProfilePage (placeholder)
     - /chat → ChatPage (placeholder)
   - Protected (SELLER):
     - /seller/products → SellerProductsPage (placeholder)
     - /seller/orders → SellerOrdersPage (placeholder)
   - * → NotFoundPage

3. Mỗi placeholder page chỉ cần: export default function XxxPage() { return <h1>Xxx Page</h1>; }
```

---

### 🧭 PHASE 2 — Layout & Navigation (2 tasks)

#### Task 2.1 — Layout Components (thô)
```
Tạo các component layout dùng chung.

Files cần tạo:
1. src/components/layout/Header.tsx:
   - Logo bên trái (text "E-Shop")
   - Search bar giữa (input, chưa cần xử lý logic)
   - Bên phải: icon giỏ hàng (số lượng từ cartStore), icon thông báo, avatar user
   - Nếu chưa login: nút "Đăng nhập" và "Đăng ký"
   - Nếu đã login: dropdown avatar (Profile, Logout)

2. src/components/layout/Footer.tsx: Footer đơn giản với copyright

3. src/components/layout/MainLayout.tsx:
   - Bọc Header + <Outlet /> + Footer
   - Thêm <Toaster /> của sonner

4. src/components/common/PageSkeleton.tsx:
   - Skeleton toàn trang dùng cho Suspense fallback

5. src/components/common/EmptyState.tsx:
   - Props: icon, title, description, actionLabel, onAction
   - Dùng khi danh sách rỗng

6. Cập nhật router để dùng MainLayout bọc ngoài tất cả route
```

#### Task 2.2 — v0.dev Beautify: Header + Footer
```
[SESSION V0.DEV]
Đây là code Header.tsx và Footer.tsx tôi đã làm. Hãy trang trí lại giao diện:
- Phong cách: Modern e-commerce, màu chủ đạo Indigo/Violet, dark mode support
- Header: sticky top-0, blur backdrop, animation khi scroll
- Responsive: hamburger menu trên mobile
- YÊU CẦU: Không sửa logic, hook, props. Chỉ sửa JSX và Tailwind class.
[Dán code Header.tsx + Footer.tsx vào đây]
```

---

### 📦 PHASE 3 — Product Module (4 tasks)

#### Task 3.1 — Types & Service Layer Product
```
Files cần tạo:
1. src/features/product/types/index.ts:
   interface Product {
     id: string; name: string; description: string; price: number;
     discountedPrice?: number; stock: number; categoryId: string;
     images: string[]; averageRating: number; totalReviews: number;
     sellerId: string; status: 'ACTIVE' | 'INACTIVE';
   }
   interface Category { id: string; name: string; description: string; }
   interface ProductsResponse { data: Product[]; totalElements: number; totalPages: number; page: number; size: number; }
   interface ProductReview { id: string; userId: string; rating: number; comment: string; createdAt: string; }

2. src/features/product/services/productService.ts — theo pattern mục 3.4:
   - getAll(params: { page, size, keyword?, categoryId? })
   - getById(id: string)
   - getReviews(productId: string)
   - createReview(productId: string, payload: { rating: number; comment: string })

3. src/features/product/hooks/useProducts.ts:
   - useProducts(params) → useQuery gọi productService.getAll
   - useProductDetail(id) → useQuery gọi productService.getById
   - useProductReviews(productId) → useQuery
   - useCreateReview() → useMutation + invalidate query sau khi thành công

4. src/features/product/services/categoryService.ts:
   - getAll() → GET /api/categories

5. src/features/product/hooks/useCategories.ts → useQuery
```

#### Task 3.2 — UI: ProductCard + ProductList (thô)
```
Files cần tạo:
1. src/features/product/components/ProductCard.tsx:
   Props: { id, name, price, discountedPrice?, images, averageRating, stock }
   Hiển thị: ảnh đầu tiên, tên, giá (gạch nếu có discountedPrice), rating stars, nút "Thêm vào giỏ"
   Dùng React.memo

2. src/features/product/components/ProductFilters.tsx:
   Props: { onFilter: (params) => void }
   UI: dropdown Category, input tìm kiếm (debounce 500ms với useDebounce hook), sort (price asc/desc)

3. src/features/product/components/ProductSkeleton.tsx:
   Skeleton card cùng kích thước ProductCard

4. src/features/product/pages/ProductListPage.tsx:
   - Dùng useProducts hook, ProductCard, ProductFilters
   - Grid layout: 2 cột mobile, 3 cột tablet, 4 cột desktop
   - Infinite scroll HOẶC pagination (chọn pagination)
   - Hiện ProductSkeleton khi isLoading, EmptyState khi rỗng
```

#### Task 3.3 — UI: ProductDetailPage (thô)
```
src/features/product/pages/ProductDetailPage.tsx:
- Dùng useProductDetail(id từ params)
- Trình bày: image gallery (multi ảnh), tên, giá, mô tả, stock, rating
- Chọn số lượng (input number, min 1, max stock)
- Nút "Thêm vào giỏ" → gọi cartStore.addItem()
- Nút "Chat với seller" → navigate('/chat?sellerId=xxx&productId=yyy')
- Section Reviews: danh sách review + form thêm review (nếu đã login)
- Skeleton khi đang load
```

#### Task 3.4 — v0.dev Beautify: ProductCard + ProductDetailPage
```
[SESSION V0.DEV]
Trang trí lại giao diện ProductCard và ProductDetailPage.
Phong cách: Premium e-commerce (giống Shopee/Amazon nhưng tối giản hơn).
YÊU CẦU: Không sửa props, hooks, event handlers. Chỉ sửa JSX và Tailwind.
[Dán code vào đây]
```

---

### 🛒 PHASE 4 — Cart & Order Module (3 tasks)

#### Task 4.1 — Cart Store & Service
```
Files cần tạo:
1. src/stores/cartStore.ts:
   interface CartItem { productId: string; name: string; price: number; image: string; quantity: number; }
   interface CartState {
     items: CartItem[];
     addItem: (item: Omit<CartItem, 'quantity'>) => void;
     removeItem: (productId: string) => void;
     updateQuantity: (productId: string, qty: number) => void;
     clearCart: () => void;
     totalItems: () => number;
     totalPrice: () => number;
   }
   Dùng zustand persist.

2. src/features/cart/services/cartService.ts → sync với API:
   - getCart() → GET /api/cart
   - addItem(payload: { productId, quantity, variantId? }) → POST /api/cart/items
   - updateItem(itemId, quantity) → PUT /api/cart/items/{id}
   - removeItem(itemId) → DELETE /api/cart/items/{id}

3. src/features/cart/hooks/useCart.ts:
   - useCart() → useQuery lấy cart từ server (nếu đã login), sync vào cartStore
   - useAddToCart() → useMutation + invalidate cart query
   - useUpdateCartItem() → useMutation
   - useRemoveCartItem() → useMutation

4. src/features/order/services/orderService.ts:
   - createOrder(payload) → POST /api/orders
   - getOrders() → GET /api/orders
   - getOrderById(id) → GET /api/orders/{id}

5. src/features/order/hooks/useOrders.ts
```

#### Task 4.2 — UI: CartPage + CheckoutPage (thô)
```
Files cần tạo:
1. src/features/cart/pages/CartPage.tsx:
   - Danh sách CartItem: ảnh, tên, giá, input số lượng, nút xóa
   - Tổng tiền sidebar bên phải
   - Nút "Đặt hàng" → navigate('/checkout')
   - EmptyState nếu giỏ rỗng

2. src/features/order/pages/CheckoutPage.tsx:
   - Chọn địa chỉ giao hàng (lấy từ GET /api/users/addresses)
   - Tóm tắt đơn hàng (items từ cartStore)
   - Chọn phương thức thanh toán (COD hoặc Online - chỉ UI, chưa tích hợp)
   - Nút "Xác nhận đặt hàng" → gọi orderService.createOrder → sau thành công clearCart và navigate('/orders')

3. src/features/order/pages/OrderListPage.tsx:
   - Danh sách đơn hàng với status badge (PENDING, CONFIRMED, SHIPPING, DELIVERED, CANCELLED)
   - Click → navigate('/orders/:id')

4. src/features/order/pages/OrderDetailPage.tsx:
   - Chi tiết đơn hàng: items, địa chỉ, tổng tiền, trạng thái timeline
```

#### Task 4.3 — v0.dev Beautify: CartPage + OrderListPage
```
[SESSION V0.DEV]
Trang trí lại CartPage và OrderListPage.
Phong cách: Clean, minimal, dễ đọc. CartPage: layout 2 cột (danh sách trái, tóm tắt phải).
OrderListPage: dạng table hoặc card list với status badge màu sắc rõ ràng.
YÊU CẦU: Không sửa props, hooks, handlers. Chỉ sửa JSX và Tailwind.
[Dán code vào đây]
```

---

### 👤 PHASE 5 — User Profile Module (2 tasks)

#### Task 5.1 — User Service & UI Profile (thô)
```
Files cần tạo:
1. src/features/user/services/userService.ts:
   - getProfile() → GET /api/users/profile
   - updateProfile(payload) → PUT /api/users/profile
   - uploadAvatar(file: File) → POST /api/users/avatar (multipart/form-data)
   - getAddresses() → GET /api/users/addresses
   - addAddress(payload) → POST /api/users/addresses
   - updateAddress(id, payload) → PUT /api/users/addresses/{id}
   - deleteAddress(id) → DELETE /api/users/addresses/{id}

2. src/features/user/hooks/useUser.ts:
   - useProfile() → useQuery
   - useUpdateProfile() → useMutation
   - useUploadAvatar() → useMutation
   - useAddresses() → useQuery
   - useAddAddress() → useMutation
   - useDeleteAddress() → useMutation

3. src/features/user/pages/ProfilePage.tsx:
   - Tab 1: Thông tin cá nhân (form: firstName, lastName, phone) + upload avatar
   - Tab 2: Danh sách địa chỉ + form thêm địa chỉ mới
   - Tab 3: Đổi mật khẩu (form: oldPassword, newPassword, confirmNewPassword)
```

#### Task 5.2 — v0.dev Beautify: ProfilePage
```
[SESSION V0.DEV]
Trang trí ProfilePage với tab layout, avatar upload có preview,
address card grid layout.
YÊU CẦU: Không sửa hooks, props, handlers.
[Dán code ProfilePage.tsx]
```

---

### 💬 PHASE 6 — Chat Module (3 tasks) ⚠️ QUAN TRỌNG NHẤT

#### Task 6.1 — Chat Types, Service & Store
```
Files cần tạo:
1. src/features/chat/types/index.ts:
   interface Conversation { conversationId: string; userId: string; sellerId: string; productId?: string; lastMessage: string; lastMessageAt: number; unreadUser: number; unreadSeller: number; }
   interface Message { messageId: string; conversationId: string; senderId: string; senderRole: 'USER' | 'SELLER'; type: 'TEXT' | 'IMAGE'; content: string; createdAt: number; }

2. src/features/chat/services/chatService.ts:
   - getOrCreateConversation(payload: { sellerId: string; productId?: string }) → POST /api/chat/conversations
   - getConversations() → GET /api/chat/conversations
   - getMessages(conversationId: string, params?: { limit?: number; lastKey?: string }) → GET /api/chat/conversations/{id}/messages
   - sendMessage(conversationId: string, payload: { type: 'TEXT' | 'IMAGE'; content: string }) → POST /api/chat/conversations/{id}/messages
   - markAsRead(conversationId: string) → PUT /api/chat/conversations/{id}/read
   - uploadFile(file: File, conversationId: string) → POST /api/chat/upload (multipart)

3. src/stores/chatStore.ts (Zustand, KHÔNG persist):
   interface ChatState {
     activeConversationId: string | null;
     messages: Record<string, Message[]>;  // key: conversationId
     typingUsers: Record<string, boolean>;  // key: userId
     setActiveConversation: (id: string) => void;
     addMessage: (conversationId: string, message: Message) => void;
     setTyping: (userId: string, isTyping: boolean) => void;
   }

4. src/features/chat/hooks/useChat.ts:
   - useConversations() → useQuery gọi chatService.getConversations
   - useMessages(conversationId) → useQuery + infinite scroll (cursor-based)
   - useCreateConversation() → useMutation
   - useSendMessage() → useMutation + thêm message vào chatStore ngay (optimistic update)

5. src/features/chat/hooks/useChatSocket.ts:
   LƯU Ý: Socket kết nối trực tiếp port 8088, KHÔNG qua Gateway.
   - Trong useEffect, gọi getSocket() từ src/lib/socket.ts
   - Emit 'join_conversation' khi activeConversationId thay đổi
   - Listen 'new_message' → chatStore.addMessage()
   - Listen 'user_typing' → chatStore.setTyping()
   - Listen 'message_read' → invalidate query conversations
   - Cleanup: emit leave, remove listeners khi unmount
```

#### Task 6.2 — UI: ChatPage Layout (thô, nhưng logic phải chạy đầy đủ)
```
QUAN TRỌNG: Đây là feature phức tạp nhất. Logic phải chạy đúng trước khi làm đẹp.

src/features/chat/pages/ChatPage.tsx: Layout 2 cột
  Cột trái (danh sách conversation):
  - Dùng useConversations hook
  - Mỗi item hiển thị: avatar, tên, preview tin nhắn cuối, badge unread count
  - Click → setActiveConversation

  Cột phải (khung chat):
  - Header: tên người đang chat với
  - Message list: dùng useChatSocket để nhận tin realtime
    - Tin của mình: bong bóng bên phải
    - Tin của họ: bong bóng bên trái
    - Ảnh: render thẻ <img>
    - Hiện thị "... đang nhập" khi typingUsers có userId của họ
    - Auto scroll xuống cuối khi có tin mới
  - Input area:
    - TextField nhập text + nút gửi
    - Emit 'typing' event khi đang gõ (debounce 1s)
    - Nút upload ảnh (gọi chatService.uploadFile, sau đó gửi message type IMAGE với URL trả về)
    - Enter để gửi, Shift+Enter xuống dòng

src/features/chat/components/MessageBubble.tsx (tách riêng, dùng React.memo)
src/features/chat/components/ConversationItem.tsx (tách riêng, dùng React.memo)
src/features/chat/components/ChatInput.tsx (tách riêng)
```

#### Task 6.3 — v0.dev Beautify: ChatPage
```
[SESSION V0.DEV]
Trang trí ChatPage, phong cách giống Zalo Web / Messenger:
- Cột trái: danh sách chat tối giản, hover effect, active conversation highlight
- Cột phải: bong bóng chat màu sắc (tin mình: màu indigo, tin đối phương: màu trắng/xám)
- Input area: bo tròn, nút gửi có animation
- Responsive: trên mobile chỉ hiện 1 cột (list hoặc chat)
YÊU CẦU: Không sửa hooks, socket logic, handlers. Chỉ sửa JSX và Tailwind.
[Dán code ChatPage.tsx + MessageBubble.tsx + ChatInput.tsx]
```

---

### 🔔 PHASE 7 — Notification Module (1 task)

#### Task 7.1 — Notification Service & UI
```
Files cần tạo:
1. src/features/notification/services/notificationService.ts:
   - getNotifications() → GET /api/notifications
   - markAsRead(id: string) → PUT /api/notifications/{id}/read

2. src/features/notification/hooks/useNotifications.ts:
   - useNotifications() → useQuery (polling mỗi 30s: refetchInterval: 30000)
   - useMarkAsRead() → useMutation + invalidate

3. src/features/notification/components/NotificationDropdown.tsx:
   - Dropdown gắn vào icon chuông ở Header
   - Danh sách thông báo, click vào mark as read
   - Badge số lượng unread trên icon chuông
```

---

### 🏪 PHASE 8 — Seller Dashboard (1 task)

#### Task 8.1 — Seller Product Management
```
Files cần tạo:
1. src/features/product/pages/SellerProductsPage.tsx:
   - Table danh sách sản phẩm của seller hiện tại
   - Nút "Thêm sản phẩm" → mở modal/drawer
   - Form thêm/sửa: tên, mô tả, giá, stock, category, upload nhiều ảnh
   - Nút Disable/Enable sản phẩm

2. src/features/order/pages/SellerOrdersPage.tsx:
   - Table đơn hàng liên quan đến seller
   - Cập nhật trạng thái đơn hàng
```

---

### ✅ PHASE 9 — Final Polish (1 task)

#### Task 9.1 — SEO, Performance, Accessibility
```
Việc cần làm ở task cuối cùng:
1. Thêm <title> và <meta description> cho mỗi page (dùng react-helmet-async)
2. Tất cả <img> phải có alt text
3. Tất cả button/link phải có aria-label rõ ràng
4. Kiểm tra và sửa tất cả lỗi TypeScript: npx tsc --noEmit
5. Xóa tất cả console.log
6. Thêm loading state cho mọi mutation button (disabled + spinner khi isLoading)
7. Kiểm tra trên mobile (responsive tất cả trang)
8. Tạo src/utils/format.ts: formatPrice(price: number), formatDate(timestamp: number), formatFileSize(bytes: number)
9. Đảm bảo mọi trang đều có ErrorBoundary bọc ngoài
```

---

### 📊 TỔNG QUAN TIẾN ĐỘ

```
PHASE 0: ████░░░░░░ Bootstrap
PHASE 1: ████░░░░░░ Auth (3 tasks)
PHASE 2: ████░░░░░░ Layout (2 tasks)
PHASE 3: ████░░░░░░ Product (4 tasks)
PHASE 4: ████░░░░░░ Cart & Order (3 tasks)
PHASE 5: ████░░░░░░ User Profile (2 tasks)
PHASE 6: ████░░░░░░ Chat ⭐ (3 tasks)
PHASE 7: ████░░░░░░ Notification (1 task)
PHASE 8: ████░░░░░░ Seller (1 task)
PHASE 9: ████░░░░░░ Final Polish (1 task)

Tổng: 21 tasks | Ước tính: 15-20 sessions AI
```

