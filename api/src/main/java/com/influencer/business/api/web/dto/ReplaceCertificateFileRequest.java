package com.influencer.business.api.web.dto;

import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/** Thay file giấy chứng nhận bằng file mới đã upload lên upload-service. */
public record ReplaceCertificateFileRequest(@NotNull UUID fileId) {
}
