package com.influencer.business.api.web.request;

import com.influencer.business.core.domain.exception.BusinessProfileNotFoundException;
import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import com.influencer.business.core.domain.exception.ReviewStateConflictException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Dữ liệu request đầu vào cho /api/v1/admin/businesses/{id}/approve|reject. */
class AdminBusinessReviewRequestTest extends RequestTestBase {

    private static final String BASE = "/api/v1/admin/businesses/";

    // ---- approve ----

    @Test
    void approve_admin_200() throws Exception {
        when(manageProfile.approve(any(), eq(PROFILE_ID))).thenReturn(profile());
        mvc.perform(post(BASE + PROFILE_ID + "/approve").with(admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(PROFILE_ID.toString()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"abc", "1", "22222222-2222-2222-2222-22222222222Z"})
    void approve_invalidUuid_400(String id) throws Exception {
        mvc.perform(post(BASE + id + "/approve").with(admin())).andExpect(status().isBadRequest());
        verifyNoInteractions(manageProfile);
    }

    @Test
    void approve_notFound_404() throws Exception {
        when(manageProfile.approve(any(), any())).thenThrow(new BusinessProfileNotFoundException(PROFILE_ID));
        mvc.perform(post(BASE + PROFILE_ID + "/approve").with(admin())).andExpect(status().isNotFound());
    }

    @Test
    void approve_notPending_422() throws Exception {
        when(manageProfile.approve(any(), any())).thenThrow(new DomainRuleViolationException("không PENDING"));
        mvc.perform(post(BASE + PROFILE_ID + "/approve").with(admin())).andExpect(status().isUnprocessableEntity());
    }

    @Test
    void approve_concurrentReview_409() throws Exception {
        when(manageProfile.approve(any(), any())).thenThrow(new ReviewStateConflictException("đã bị đổi"));
        mvc.perform(post(BASE + PROFILE_ID + "/approve").with(admin())).andExpect(status().isConflict());
    }

    @Test
    void approve_business_moderator_403_noToken_401() throws Exception {
        mvc.perform(post(BASE + PROFILE_ID + "/approve").with(business())).andExpect(status().isForbidden());
        mvc.perform(post(BASE + PROFILE_ID + "/approve").with(moderator())).andExpect(status().isForbidden());
        mvc.perform(post(BASE + PROFILE_ID + "/approve")).andExpect(status().isUnauthorized());
        verifyNoInteractions(manageProfile);
    }

    // ---- reject ----

    @Test
    void reject_admin_200_passesReason() throws Exception {
        when(manageProfile.reject(any(), eq(PROFILE_ID), eq("Thiếu giấy phép"))).thenReturn(profile());
        mvc.perform(post(BASE + PROFILE_ID + "/reject").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Thiếu giấy phép\"}").with(admin()))
                .andExpect(status().isOk());
        verify(manageProfile).reject(any(), eq(PROFILE_ID), eq("Thiếu giấy phép"));
    }

    @Test
    void reject_noBody_400() throws Exception {
        mvc.perform(post(BASE + PROFILE_ID + "/reject").contentType(MediaType.APPLICATION_JSON).with(admin()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(manageProfile);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"reason\":null}", "{\"reason\":\"\"}", "{\"reason\":\"    \"}"})
    void reject_reasonMissingOrBlank_400(String body) throws Exception {
        mvc.perform(post(BASE + PROFILE_ID + "/reject").contentType(MediaType.APPLICATION_JSON)
                        .content(body).with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").value("reason is required"));
        verifyNoInteractions(manageProfile);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"reason\":123}", "{\"reason\":false}"})
    void reject_reasonNotString_400(String body) throws Exception {
        mvc.perform(post(BASE + PROFILE_ID + "/reject").contentType(MediaType.APPLICATION_JSON)
                        .content(body).with(admin()))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(manageProfile);
    }

    @Test
    void reject_reason500_ok_501_400() throws Exception {
        when(manageProfile.reject(any(), any(), any())).thenReturn(profile());
        mvc.perform(post(BASE + PROFILE_ID + "/reject").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"" + repeat('r', 500) + "\"}").with(admin()))
                .andExpect(status().isOk());
        mvc.perform(post(BASE + PROFILE_ID + "/reject").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"" + repeat('r', 501) + "\"}").with(admin()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.reason").value("reason must not exceed 500 characters"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"reason\":", "reason=abc", "{\"reason\":[\"a\"]}", "{\"reason\":{}}"})
    void reject_malformedOrWrongType_400(String body) throws Exception {
        mvc.perform(post(BASE + PROFILE_ID + "/reject").contentType(MediaType.APPLICATION_JSON)
                        .content(body).with(admin()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reject_invalidUuid_400() throws Exception {
        mvc.perform(post(BASE + "bad-id/reject").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"x\"}").with(admin()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reject_notFound_404() throws Exception {
        when(manageProfile.reject(any(), any(), any())).thenThrow(new BusinessProfileNotFoundException(PROFILE_ID));
        mvc.perform(post(BASE + PROFILE_ID + "/reject").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"x\"}").with(admin()))
                .andExpect(status().isNotFound());
    }

    @Test
    void reject_business_403() throws Exception {
        mvc.perform(post(BASE + PROFILE_ID + "/reject").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"x\"}").with(business()))
                .andExpect(status().isForbidden());
    }
}
