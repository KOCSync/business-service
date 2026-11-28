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
#              KOC_INTERNAL_SECRET (gọi koc gate BR-0.1),
#              BUSINESS_INTERNAL_SECRET (service khác gọi /internal — >=16 ký tự),
#              NOTIFICATION_INTERNAL_SECRET (gọi notification — F15),
#              STORAGE_SIGNED_URL_SECRET (ký presigned URL certificate)

# 3. Build
.\gradlew.bat build

# 4. Chạy (hoặc start-business.bat ngoài repo)
java -jar apps\build\libs\business-service.jar
```

- **Liquibase** tự tạo bảng khi khởi động (`db/changelog`, changeset 001–011).
- JWKS verify token từ `identity-service` (`/.well-known/jwks.json`).

## API chính (Swagger: `/swagger-ui.html`)

### Hồ sơ doanh nghiệp — `/api/v1/businesses`
| Method | Path | Role |
|---|---|---|
| POST | `` | BUSINESS, ADMIN — tạo hồ sơ (tự link tenant BR-8.3) |
| GET | `/mine` | BUSINESS, ADMIN |
| PUT | `/mine` | BUSINESS, ADMIN — **chặn 403 nếu hồ sơ đã APPROVED** (lúc đó chỉ ADMIN qua `PUT /{id}`) |
| POST | `/mine/submit` | BUSINESS, ADMIN — gửi duyệt lại hồ sơ REJECTED của mình → PENDING (rate-limit 5/giờ) |
| GET | `/​{id}` · PUT `/​{id}` · DELETE `/​{id}` | ADMIN / MODERATOR (xem) |
| GET | `` (list) | ADMIN, MODERATOR |

### Duyệt hồ sơ — `/api/v1/admin/businesses` (ADMIN)

State machine: `PENDING → APPROVED | REJECTED`; hồ sơ REJECTED sửa xong gửi lại (`submit` / `POST /mine/submit`) → PENDING.

| Method | Path | Chức năng |
|---|---|---|
| POST | `/{id}/approve` | Duyệt hồ sơ đang PENDING |
| POST | `/{id}/submit` | ADMIN gửi duyệt lại hồ sơ REJECTED |
| POST | `/{id}/reject` | Từ chối PENDING — body `{ "reason": "..." }` (bắt buộc, ≤ 500 ký tự) |

| Lỗi | HTTP | Ý nghĩa |
|---|---|---|
| `403` | business tự sửa hồ sơ đã APPROVED / non-admin gọi duyệt |
| `409` | transition sai state (approve 2 lần, submit hồ sơ đang PENDING...) |
| `422` | reject thiếu lý do / lý do > 500 ký tự |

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
| POST | `/from-upload` | BUSINESS — nộp giấy bằng `fileId` đã upload qua upload-service |
| PUT | `/{id}/file` | BUSINESS — thay file giấy chưa duyệt / bị từ chối (về lại `PENDING`) |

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
| `422` | giấy đã được duyệt trước đó (chỉ duyệt 1 lần) / thay file giấy đã duyệt / file chưa upload xong |
| `409` | giấy vừa bị thay file hoặc được duyệt song song — tải lại rồi thử lại |
| `502` | upload-service lỗi hoặc chưa cấu hình |

#### Nộp / thay file qua upload-service (Cloudinary)

```
FE: POST /upload/api/v1/uploads {purpose: BUSINESS_CERTIFICATE, filename, size} → upload thẳng Cloudinary → complete
POST /api/v1/businesses/certificates/from-upload  { "name": "Giấy ATTP", "fileId": "..." }   → 201
PUT  /api/v1/businesses/certificates/{id}/file    { "fileId": "<file mới>" }                  → 200, status PENDING
```

Thay file: business attach file mới (sync), ghi đè `file_id` + ghi outbox `business_file_replaced_outbox`
trong cùng transaction → publisher gửi Kafka `upload.file-replaced` (key = id giấy) → upload-service xoá file cũ
trên Cloudinary. Giấy cũ lưu trên object storage (`file_path`) thì business xoá trực tiếp, không có event.
Env: `UPLOAD_BASE_URL`, `UPLOAD_INTERNAL_SECRET`.

> Trạng thái: `PENDING → APPROVED | REJECTED` — file lưu byte[]
> trong bảng `business_certificates` (changelog 006).

## Kiểm thử

```powershell
.\gradlew.bat test        # 76 unit tests (hồ sơ + duyệt hồ sơ + audit + internal API + outbox + BANNED filter + rate limit)
```

e2e (ngoài repo, temp): certificate upload → review → approved → presigned download.
Flow duyệt hồ sơ: create → admin reject → business PUT /mine sửa → POST /mine/submit
→ admin approve → GET /internal/{id}/review-status = APPROVED.

## Bảo mật

- JWKS RS256 (không shared secret cho user token)
- **UserStatusFilter** — sau khi verify JWT, đối chiếu trạng thái user qua
  identity-service (`GET /api/v1/internal/users/{id}/status`, cache TTL 60s,
  fail-open khi identity lỗi): chặn 403 với BANNED/LOCKED còn giữ JWT cũ
- Internal secrets tách theo service, chỉ đọc từ env: `IDENTITY_INTERNAL_SECRET`
  (gọi identity), `KOC_INTERNAL_SECRET` (gọi koc), `NOTIFICATION_INTERNAL_SECRET`
  (gọi notification — F15) — fail-fast nếu thiếu (<16 ký tự)
- `BUSINESS_INTERNAL_SECRET`: service khác gọi `/api/v1/internal/**` — header
  `X-Internal-Secret`, so sánh constant-time `MessageDigest.isEqual`,
  fail-fast khi khởi động nếu thiếu (<16 ký tự)
- Rate limit (Bucket4j): `POST /mine/submit` 5 lần/giờ theo user
- `.env` nằm ngoài git (`.gitignore`); repo chỉ chứa `.env.example`
- Lỗi hạ tầng upstream → `502 ProblemDetail`, không lộ body service khác
  (truncated 200 ký tự)
- File upload giới hạn 5MB (guard trong core) + multipart 6MB/8MB (application.yml)

## Thông báo & sự kiện (F15 / Step 10)

- Approve/reject hồ sơ phát domain event; listener AFTER_COMMIT gọi
  notification-service gửi email cho owner (REST, đường chính hiện tại).
- Song song đó, sự kiện `business.profile.reviewed` ghi vào
  `business_profile_review_outbox` **cùng transaction** với hồ sơ, publisher
  `@Scheduled` dual-publish Kafka (`business.profile.reviewed`, acks=all +
  idempotent). Cut-over REST → Kafka: đặt
  `PROFILE_REVIEW_REST_ENABLED=false` và bật consumer bên notification-service.
