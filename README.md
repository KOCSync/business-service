# business-service

Microservice quản lý **hồ sơ doanh nghiệp** và **lời mời KOC** trong nền tảng
AI-Powered Influencer Marketing — Spring Boot 3.5.3 · JDK 21 · PostgreSQL ·
cấu trúc hexagonal 4 module (`api` / `core` / `infra` / `apps`).

## Cổng & dịch vụ lân cận

| Service | Port | DB |
|---|---|---|
| identity-service | 8081 | identity_db |
| business-service | **8086** | business_db |
| koc-service | 8087 | koc_db |
| kyc-service | 8088 | kyc_db |

## Chạy local

```powershell
# 1. Yêu cầu: JDK 21, PostgreSQL 16 (db "business_db")
# 2. Biến môi trường — copy .env.example -> .env rồi điền (.env KHÔNG commit)
#    bắt buộc: SPRING_DATASOURCE_PASSWORD, INTERNAL_API_SECRET (>=16 ký tự)

# 3. Build
.\gradlew.bat build

# 4. Chạy (hoặc start-business.bat ngoài repo)
java -jar apps\build\libs\business-service.jar
```

- **Liquibase** tự tạo bảng khi khởi động (`db/changelog`, changeset 001–005).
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

### Invite KOC — `POST /api/v1/businesses/invitations` (gate BR-0.1)

Chỉ tạo được lời mời khi KOC đạt **đủ 4 điều kiện** (vi phạm → `403`):

1. Hồ sơ cá nhân hoàn thiện (bio, danh mục, khu vực, đơn giá)
2. Liên kết ≥ 1 tài khoản mạng xã hội
3. `kycStatus = APPROVED` (xác thực danh tính qua kyc-service)
4. Số CCCD khai báo **khớp** CCCD đã verify (`documentMatched ≠ false`)

```json
POST /api/v1/businesses/invitations
{ "kocId": "<uuid-koc>" }
→ 201 { "id": "...", "status": "INVITED", ... }
```

| Lỗi | HTTP | Ý nghĩa |
|---|---|---|
| `403` | thiếu 1 trong 4 điều kiện / chưa tạo hồ sơ |
| `422` | đã invite KOC này rồi (unique constraint chống race) |
| `502` | koc-service không phản hồi (lỗi hạ tầng) |

> Điều kiện được đọc qua endpoint nội bộ
> `GET koc-service/api/v1/internal/koc-profiles/{id}/kyc-status`
> với header `X-Internal-Secret` (constant-time compare ở phía koc).

## Kiểm thử

```powershell
.\gradlew.bat test        # 25 unit tests (profile + invitation gate)
```

## Bảo mật

- JWKS RS256 (không shared secret cho user token)
- Secret nội bộ `INTERNAL_API_SECRET` chỉ đọc từ env — fail-fast nếu thiếu (<16 ký tự)
- `.env` nằm ngoài git (`.gitignore`); repo chỉ chứa `.env.example`
- Lỗi hạ tầng upstream → `502 ProblemDetail`, không lộ body service khác
  (truncated 200 ký tự)
