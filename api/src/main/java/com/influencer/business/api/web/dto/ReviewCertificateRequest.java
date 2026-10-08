package com.influencer.business.api.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** ADMIN duyệt giấy chứng nhận — status = APPROVED | REJECTED. */
public record ReviewCertificateRequest(
        @NotBlank(message = "status is required") String status,
        @Size(max = 500, message = "notes tối đa 500 ký tự") String notes) {
}
