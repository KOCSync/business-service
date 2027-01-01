package com.influencer.business.api.web.dto;

import com.influencer.business.api.web.validation.TaxCode;
import com.influencer.business.core.application.port.in.ManageBusinessProfileUseCase.CreateCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CreateBusinessProfileRequest(
        @NotBlank(message = "Tên công ty không được để trống")
        @Size(max = 200, message = "Tên công ty tối đa 200 ký tự")
        String companyName,

        @TaxCode
        String taxCode,

        @Size(max = 100, message = "Ngành hàng tối đa 100 ký tự")
        String industry,

        String address) {

    /** ownerUserId/ownerEmail lấy từ JWT ở controller (F15) — không nhận từ client. */
    public CreateCommand toCommand(UUID ownerUserId, String ownerEmail) {
        return new CreateCommand(companyName, taxCode, industry, address, ownerUserId, ownerEmail);
    }
}
