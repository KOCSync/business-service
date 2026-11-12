package com.influencer.business.core.application.port.in;

import com.influencer.business.core.domain.model.BusinessProfile;

import java.util.UUID;

/** Các lệnh quản lý và duyệt hồ sơ doanh nghiệp. */
public interface ManageBusinessProfileUseCase {

    /**
     * ownerUserId/ownerEmail lấy từ JWT của BUSINESS lúc tạo hồ sơ (F15) —
     * phục vụ email duyệt hồ sơ; null khi Admin tạo hộ (không backfill).
     */
    record CreateCommand(String companyName, String taxCode, String industry, String address,
                         UUID ownerUserId, String ownerEmail) {

        public CreateCommand(String companyName, String taxCode, String industry, String address) {
            this(companyName, taxCode, industry, address, null, null);
        }
    }

    /** Field null giữ nguyên giá trị hiện tại. */
    record UpdateCommand(String companyName, String taxCode, String industry, String address) {
    }

    /** Tạo hồ sơ; tài khoản Business chưa có tenant sẽ được tự động liên kết. */
    BusinessProfile create(Actor actor, CreateCommand command);

    /** Chỉ Admin được cập nhật dữ liệu hồ sơ. */
    BusinessProfile update(Actor actor, UUID profileId, UpdateCommand command);

    /**
     * BUSINESS/ADMIN sửa hồ sơ của mình theo tenant claim.
     * BUSINESS bị chặn khi hồ sơ đã APPROVED — lúc đó chỉ Admin được sửa.
     */
    BusinessProfile updateMine(Actor actor, UpdateCommand command);

    /**
     * BUSINESS/ADMIN gửi lại hồ sơ REJECTED của chính mình (theo tenant claim) → PENDING.
     * Hồ sơ của KOC khác không với tới được — không nhận profileId từ client.
     */
    BusinessProfile submitMine(Actor actor);

    /** Admin phê duyệt hồ sơ đang chờ. */
    BusinessProfile approve(Actor actor, UUID profileId);

    /** Admin từ chối hồ sơ đang chờ, bắt buộc có lý do. */
    BusinessProfile reject(Actor actor, UUID profileId, String reason);

    void delete(UUID profileId);
}
