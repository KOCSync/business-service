package com.influencer.business.api.web.dto;

import com.influencer.business.core.application.port.in.ManageBusinessProfileUseCase.UpdateCommand;
import jakarta.validation.constraints.Size;

/** Patch: field null = giữ nguyên giá trị cũ. */
public record UpdateBusinessProfileRequest(
        @Size(max = 200, message = "Tên công ty tối đa 200 ký tự")
        String companyName,

        @Size(max = 50, message = "Mã số thuế tối đa 50 ký tự")
        String taxCode,

        @Size(max = 100, message = "Ngành hàng tối đa 100 ký tự")
        String industry,

        String address) {

    public UpdateCommand toCommand() {
        return new UpdateCommand(companyName, taxCode, industry, address);
    }
}
