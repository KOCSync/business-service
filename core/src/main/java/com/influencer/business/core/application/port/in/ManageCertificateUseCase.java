package com.influencer.business.core.application.port.in;

import com.influencer.business.core.domain.model.BusinessCertificate;

import java.util.List;
import java.util.UUID;

/**
 * Doanh nghiệp upload + xem giấy chứng nhận của mình.
 * Phép gọi endpoint (BUSINESS/ADMIN) nằm ở api layer (@PreAuthorize).
 */
public interface ManageCertificateUseCase {

    /** fileData = bytes file (≤5MB, guard trong service). */
    record UploadCommand(String name, String originalFilename, String fileType, byte[] fileData) {
    }

    /** Upload — tenant lấy từ JWT (BR-8.3); chưa link doanh nghiệp → 403. */
    BusinessCertificate upload(Actor actor, UploadCommand command);

    /** fileId = file đã upload + complete trên upload-service (purpose BUSINESS_CERTIFICATE). */
    record FromUploadCommand(String name, UUID fileId) {
    }

    /** Nộp giấy bằng file đã tải lên upload-service. */
    BusinessCertificate submitFromUpload(Actor actor, FromUploadCommand command);

    /**
     * Thay file của giấy (PENDING / REJECTED → PENDING, chờ duyệt lại). File cũ bị xoá:
     * trên upload-service qua event upload.file-replaced, trên object storage thì xoá trực tiếp.
     */
    BusinessCertificate replaceFile(Actor actor, UUID certificateId, UUID newFileId);

    /** Danh sách giấy chứng nhận của doanh nghiệp gọi (không kèm byte file). */
    List<BusinessCertificate> listMine(Actor actor);

    /** Admin / Moderator: mọi giấy chứng nhận của một doanh nghiệp (màn duyệt doanh nghiệp). */
    List<BusinessCertificate> listByBusiness(UUID businessProfileId);

    /** Đã có giấy chứng nhận nào được duyệt (APPROVED) chưa — gate mời KOC. */
    boolean hasApprovedCertificate(Actor actor);
}
