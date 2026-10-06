package com.influencer.business.api.web.dto;

import com.influencer.business.core.application.port.in.ManageBusinessProfileUseCase.CreateCommand;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateBusinessProfileRequest(
        @NotBlank(message = "Tên công ty không được để trống")
        @Size(max = 200, message = "Tên công ty tối đa 200 ký tự")
        String companyName,

        @Size(max = 50, message = "Mã số thuế tối đa 50 ký tự")
        String taxCode,

        @Size(max = 100, message = "Ngành hàng tối đa 100 ký tự")
        String industry,

        String address) {

    public CreateCommand toCommand() {
        return new CreateCommand(companyName, taxCode, industry, address);
    }
}
