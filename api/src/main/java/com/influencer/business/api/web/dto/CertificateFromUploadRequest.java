package com.influencer.business.api.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** Nộp giấy chứng nhận bằng file đã upload lên upload-service (purpose BUSINESS_CERTIFICATE). */
public record CertificateFromUploadRequest(@NotBlank @Size(max = 200) String name, @NotNull UUID fileId) {
}
