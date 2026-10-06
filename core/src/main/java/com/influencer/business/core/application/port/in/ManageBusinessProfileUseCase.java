package com.influencer.business.core.application.port.in;

import com.influencer.business.core.domain.model.BusinessProfile;

import java.util.UUID;

/** CRUD hồ sơ doanh nghiệp. Phép gọi endpoint quản trị nằm ở api layer (@PreAuthorize). */
public interface ManageBusinessProfileUseCase {

    record CreateCommand(String companyName, String taxCode, String industry, String address) {
    }

    /** Field null = giữ nguyên (patch semantics). */
    record UpdateCommand(String companyName, String taxCode, String industry, String address) {
    }

    /**
     * Tạo hồ sơ; nếu caller là BUSINESS chưa có tenant thì tự link luôn
     * (fail-closed: link lỗi thì hồ sơ bị xóa bù).
     */
    BusinessProfile create(Actor actor, CreateCommand command);

    BusinessProfile update(Actor actor, UUID profileId, UpdateCommand command);

    /** Sửa hồ sơ của chính caller (lấy tenant từ JWT) — BR-8.3. */
    BusinessProfile updateMine(Actor actor, UpdateCommand command);

    void delete(UUID profileId);
}
