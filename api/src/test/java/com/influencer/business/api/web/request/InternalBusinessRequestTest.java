package com.influencer.business.api.web.request;

import com.influencer.business.core.domain.exception.BusinessProfileNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** /api/v1/internal/businesses — không JWT, bảo vệ bằng header X-Internal-Secret (sai/thiếu → 403). */
class InternalBusinessRequestTest extends RequestTestBase {

    private static final String BASE = "/api/v1/internal/businesses/";
    private static final String HEADER = "X-Internal-Secret";

    // ---- review-status ----

    @Test
    void reviewStatus_validSecret_200_noJwtNeeded() throws Exception {
        when(profileQuery.getById(PROFILE_ID)).thenReturn(profile());
        mvc.perform(get(BASE + PROFILE_ID + "/review-status").header(HEADER, INTERNAL_SECRET))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.businessId").value(PROFILE_ID.toString()))
                .andExpect(jsonPath("$.reviewStatus").value("PENDING"));
    }

    @Test
    void reviewStatus_missingSecret_403() throws Exception {
        mvc.perform(get(BASE + PROFILE_ID + "/review-status")).andExpect(status().isForbidden());
        verifyNoInteractions(profileQuery);
    }

    @ParameterizedTest
    @ValueSource(strings = {"wrong", "", " ", INTERNAL_SECRET + "x", "UNIT-TEST-INTERNAL-VALUE-0001"})
    void reviewStatus_wrongSecret_403(String secret) throws Exception {
        mvc.perform(get(BASE + PROFILE_ID + "/review-status").header(HEADER, secret))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Invalid internal secret"));
        verifyNoInteractions(profileQuery);
    }

    @Test
    void reviewStatus_jwtInsteadOfSecret_403() throws Exception {
        mvc.perform(get(BASE + PROFILE_ID + "/review-status").with(admin())).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "123", "22222222-2222-2222-2222"})
    void reviewStatus_invalidUuid_400(String id) throws Exception {
        mvc.perform(get(BASE + id + "/review-status").header(HEADER, INTERNAL_SECRET))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reviewStatus_notFound_404() throws Exception {
        when(profileQuery.getById(PROFILE_ID)).thenThrow(new BusinessProfileNotFoundException(PROFILE_ID));
        mvc.perform(get(BASE + PROFILE_ID + "/review-status").header(HEADER, INTERNAL_SECRET))
                .andExpect(status().isNotFound());
    }

    // ---- by-code ----

    @Test
    void byCode_200() throws Exception {
        when(profileQuery.getByCode("BSN000001")).thenReturn(profile());
        mvc.perform(get(BASE + "by-code/BSN000001").header(HEADER, INTERNAL_SECRET))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(PROFILE_ID.toString()))
                .andExpect(jsonPath("$.companyName").value("Công ty A"));
    }

    @Test
    void byCode_notFound_404() throws Exception {
        when(profileQuery.getByCode("NOPE")).thenThrow(new BusinessProfileNotFoundException(PROFILE_ID));
        mvc.perform(get(BASE + "by-code/NOPE").header(HEADER, INTERNAL_SECRET)).andExpect(status().isNotFound());
    }

    @Test
    void byCode_missingOrWrongSecret_403() throws Exception {
        mvc.perform(get(BASE + "by-code/BSN000001")).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "by-code/BSN000001").header(HEADER, "nope")).andExpect(status().isForbidden());
        verifyNoInteractions(profileQuery);
    }

    // ---- code ----

    @Test
    void code_200() throws Exception {
        when(profileQuery.getById(PROFILE_ID)).thenReturn(profile());
        mvc.perform(get(BASE + PROFILE_ID + "/code").header(HEADER, INTERNAL_SECRET))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("BSN000001"));
    }

    @Test
    void code_wrongSecret_403_invalidUuid_400() throws Exception {
        mvc.perform(get(BASE + PROFILE_ID + "/code").header(HEADER, "nope")).andExpect(status().isForbidden());
        mvc.perform(get(BASE + "xyz/code").header(HEADER, INTERNAL_SECRET)).andExpect(status().isBadRequest());
    }

    @Test
    void code_notFound_404() throws Exception {
        when(profileQuery.getById(PROFILE_ID)).thenThrow(new BusinessProfileNotFoundException(PROFILE_ID));
        mvc.perform(get(BASE + PROFILE_ID + "/code").header(HEADER, INTERNAL_SECRET))
                .andExpect(status().isNotFound());
    }

    /** Chỉ GET /internal/** được permitAll — method khác vẫn phải có JWT. */
    @Test
    void nonGetInternal_withoutJwt_401() throws Exception {
        mvc.perform(post(BASE + PROFILE_ID + "/code").header(HEADER, INTERNAL_SECRET))
                .andExpect(status().isUnauthorized());
    }
}
