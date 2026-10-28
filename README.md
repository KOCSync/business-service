# business-service

Microservice quản lý **hồ sơ doanh nghiệp** và **giấy chứng nhận sản phẩm**
trong nền tảng AI-Powered Influencer Marketing — Spring Boot 3.5.3 · JDK 21 ·
PostgreSQL · cấu trúc hexagonal 4 module (`api` / `core` / `infra` / `apps`).

> **Invitation chuyển sang campaign-service** (theo ERD Data Dictionary) —
> business-service chỉ còn hồ sơ + giấy chứng nhận.

## Cổng & dịch vụ lân cận

| Service | Port | DB |
|---|---|---|
| identity-service | 8081 | identity_db |
| business-service | **8086** | business_db |
| koc-service | 8087 | koc_db |
| kyc-service | 8088 | kyc_db |
| notification-service | 8089 | notification_db |

## Chạy local

```powershell
# 1. Yêu cầu: JDK 21, PostgreSQL 16 (db "business_db")
# 2. Biến môi trường — copy .env.example -> .env rồi điền (.env KHÔNG commit)
#    bắt buộc: SPRING_DATASOURCE_PASSWORD, IDENTITY_INTERNAL_SECRET (>=16 ký tự),
#              KOC_INTERNAL_SECRET (gọi koc gate BR-0.1)

# 3. Build
.\gradlew.bat build

# 4. Chạy (hoặc start-business.bat ngoài repo)
java -jar apps\build\libs\business-service.jar
```

- **Liquibase** tự tạo bảng khi khởi động (`db/changelog`, changeset 001–003, 006).
- JWKS verify token từ `identity-service` (`/.well-known/jwks.json`).

## API chính (Swagger: `/swagger-ui.html`)

### Hồ sơ doanh nghiệp — `/api/v1/businesses`
| Method | Path | Role |
|---|---|---|
| POST | `` | BUSINESS, ADMIN — tạo hồ sơ (tự link tenant BR-8.3) |
| GET | `/mine` | BUSINESS, ADMIN |
| PUT | `/mine` | BUSINESS, ADMIN |
| GET | `/​{id}` · PUT `/​{id}` · DELETE `/​{id}` | ADMIN / MODERATOR (xem) |
| GET | `` (list) | ADMIN, MODERATOR |

### Giấy chứng nhận — `/api/v1/businesses/certificates`

Doanh nghiệp upload giấy chứng nhận sản phẩm (VD: giấy an toàn thực phẩm)
để chứng minh sản phẩm hợp pháp — **cần ≥ 1 giấy `APPROVED` ("viewable")
mới được phép mời KOC quảng bá**.

| Method | Path | Role |
|---|---|---|
| POST | `` | BUSINESS, ADMIN — upload multipart (`name` + `file`, ≤ 5MB) |
| GET | `` | BUSINESS, ADMIN — danh sách (không kèm byte file) |
| GET | `/approved` | BUSINESS, ADMIN — `true/false` (gate trước invite) |
| PUT | `/{id}/review` | ADMIN — duyệt `APPROVED` / `REJECTED` |

```json
POST /api/v1/businesses/certificates   (multipart/form-data)
  name=Giấy ATTT so 12345
  file=@giay-chung-nhan.jpg
→ 201 { "id": "...", "status": "PENDING", ... }

PUT /api/v1/businesses/certificates/{id}/review
{ "status": "APPROVED", "notes": "Hợp lệ" }
→ 200 { "status": "APPROVED", "reviewedAt": "..." }
```

| Lỗi | HTTP | Ý nghĩa |
|---|---|---|
| `400` | thiếu `name`/`file`, file > 5MB, status review không hợp lệ |
| `403` | chưa tạo hồ sơ doanh nghiệp / không phải ADMIN gọi review |
| `404` | không tìm thấy giấy chứng nhận |
| `422` | giấy đã được duyệt trước đó (chỉ duyệt 1 lần) |

> Trạng thái: `PENDING → APPROVED | REJECTED` — file lưu byte[]
> trong bảng `business_certificates` (changelog 006).

## Kiểm thử

```powershell
.\gradlew.bat test        # 16 unit tests (hồ sơ doanh nghiệp)
```

e2e (ngoài repo, temp): certificate upload → review → approved;
invitation mock flow ở koc-service (confirm-knowledge → accept).

## Bảo mật

- JWKS RS256 (không shared secret cho user token)
- Internal secrets tách theo service, chỉ đọc từ env: `IDENTITY_INTERNAL_SECRET`
  (gọi identity), `KOC_INTERNAL_SECRET` (gọi koc) — fail-fast nếu thiếu (<16 ký tự)
- `.env` nằm ngoài git (`.gitignore`); repo chỉ chứa `.env.example`
- Lỗi hạ tầng upstream → `502 ProblemDetail`, không lộ body service khác
  (truncated 200 ký tự)
- File upload giới hạn 5MB (guard trong core) + multipart 6MB/8MB (application.yml)
