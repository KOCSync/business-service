package com.influencer.business.api.web.request;

import com.influencer.business.core.application.port.in.Actor;
import com.influencer.business.core.application.port.in.ManageBusinessProfileUseCase.CreateCommand;
import com.influencer.business.core.application.port.in.ManageBusinessProfileUseCase.UpdateCommand;
import com.influencer.business.core.domain.exception.BusinessProfileNotFoundException;
import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.exception.ReviewStateConflictException;
import com.influencer.business.core.domain.exception.TaxCodeAlreadyUsedException;
import com.influencer.business.core.domain.model.UserRole;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Dữ liệu request đầu vào cho /api/v1/businesses (hồ sơ doanh nghiệp). */
class BusinessControllerRequestTest extends RequestTestBase {

    private static final String BASE = "/api/v1/businesses";

    private static final String TAX_CODE_MSG = "Mã số thuế không hợp lệ: phải gồm 10 chữ số, hoặc 10 chữ số kèm "
            + "mã chi nhánh 3 chữ số (ví dụ 0101234567 hoặc 0101234567-001)";

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder b, String body) {
        return b.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Nested
    class CreateProfile {

        private static final String VALID = """
                {"companyName":"Công ty A","taxCode":"0101234567","industry":"Mỹ phẩm","address":"Hà Nội"}""";

        @Test
        void happy_business_201_ownerFromJwt() throws Exception {
            when(manageProfile.create(any(), any())).thenReturn(profile());

            mvc.perform(json(post(BASE), VALID).with(business()))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.id").value(PROFILE_ID.toString()))
                    .andExpect(jsonPath("$.code").value("BSN000001"))
                    .andExpect(jsonPath("$.reviewStatus").value("PENDING"));

            ArgumentCaptor<Actor> actor = ArgumentCaptor.forClass(Actor.class);
            ArgumentCaptor<CreateCommand> cmd = ArgumentCaptor.forClass(CreateCommand.class);
            verify(manageProfile).create(actor.capture(), cmd.capture());
            assertThat(actor.getValue().role()).isEqualTo(UserRole.BUSINESS);
            assertThat(cmd.getValue().companyName()).isEqualTo("Công ty A");
            assertThat(cmd.getValue().ownerUserId()).isEqualTo(USER_ID);
            assertThat(cmd.getValue().ownerEmail()).isEqualTo("owner@example.test");
        }

        @Test
        void happy_onlyCompanyName_optionalFieldsNull_201() throws Exception {
            when(manageProfile.create(any(), any())).thenReturn(profile());

            mvc.perform(json(post(BASE), "{\"companyName\":\"A\"}").with(admin()))
                    .andExpect(status().isCreated());
        }

        @Test
        void ownerIdInBody_isIgnored_takenFromJwt() throws Exception {
            when(manageProfile.create(any(), any())).thenReturn(profile());
            String other = UUID.randomUUID().toString();

            mvc.perform(json(post(BASE), "{\"companyName\":\"A\",\"ownerUserId\":\"" + other + "\"}")
                            .with(business()))
                    .andExpect(status().isCreated());

            ArgumentCaptor<CreateCommand> cmd = ArgumentCaptor.forClass(CreateCommand.class);
            verify(manageProfile).create(any(), cmd.capture());
            assertThat(cmd.getValue().ownerUserId()).isEqualTo(USER_ID);
        }

        @Test
        void noToken_401() throws Exception {
            mvc.perform(json(post(BASE), VALID)).andExpect(status().isUnauthorized());
            verifyNoInteractions(manageProfile);
        }

        @Test
        void kocRole_403() throws Exception {
            mvc.perform(json(post(BASE), VALID).with(koc())).andExpect(status().isForbidden());
        }

        @Test
        void moderatorRole_403() throws Exception {
            mvc.perform(json(post(BASE), VALID).with(moderator())).andExpect(status().isForbidden());
        }

        @Test
        void noBody_400() throws Exception {
            mvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).with(business()))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(manageProfile);
        }

        @Test
        void emptyObject_400_companyNameError() throws Exception {
            mvc.perform(json(post(BASE), "{}").with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.companyName").exists());
            verifyNoInteractions(manageProfile);
        }

        @ParameterizedTest
        @ValueSource(strings = {"null", "\"\"", "\"   \"", "\"\\t\\n\""})
        void companyNameMissingOrBlank_400(String value) throws Exception {
            mvc.perform(json(post(BASE), "{\"companyName\":" + value + "}").with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.companyName").exists());
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "{\"companyName\":\"A\"",          // thiếu }
                "{companyName:\"A\"}",             // key không có nháy
                "not-json",
                "[]",                                // mảng thay vì object
                "{\"companyName\":{\"x\":1}}",     // object vào field chuỗi
                "{\"companyName\":[\"A\"]}"        // mảng vào field chuỗi
        })
        void malformedOrWrongType_400(String body) throws Exception {
            mvc.perform(json(post(BASE), body).with(business()))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(manageProfile);
        }

        @Test
        void wrongContentType_415() throws Exception {
            mvc.perform(post(BASE).contentType(MediaType.TEXT_PLAIN).content(VALID).with(business()))
                    .andExpect(status().isUnsupportedMediaType());
        }

        @Test
        void companyName_200chars_ok_201chars_400() throws Exception {
            when(manageProfile.create(any(), any())).thenReturn(profile());
            mvc.perform(json(post(BASE), "{\"companyName\":\"" + repeat('a', 200) + "\"}").with(business()))
                    .andExpect(status().isCreated());
            mvc.perform(json(post(BASE), "{\"companyName\":\"" + repeat('a', 201) + "\"}").with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.companyName").value("Tên công ty tối đa 200 ký tự"));
        }

        @Test
        void taxCode_tooLong_400_formatMessage() throws Exception {
            mvc.perform(json(post(BASE), "{\"companyName\":\"A\",\"taxCode\":\"" + repeat('1', 51) + "\"}")
                            .with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.taxCode").value(TAX_CODE_MSG));
            verifyNoInteractions(manageProfile);
        }

        @Test
        void industry_100chars_ok_101chars_400() throws Exception {
            when(manageProfile.create(any(), any())).thenReturn(profile());
            mvc.perform(json(post(BASE), "{\"companyName\":\"A\",\"industry\":\"" + repeat('x', 100) + "\"}")
                            .with(business()))
                    .andExpect(status().isCreated());
            mvc.perform(json(post(BASE), "{\"companyName\":\"A\",\"industry\":\"" + repeat('x', 101) + "\"}")
                            .with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.industry").exists());
        }

        @Test
        void manyFieldErrors_reportedTogether() throws Exception {
            String body = "{\"companyName\":\"\",\"taxCode\":\"" + repeat('1', 51) + "\",\"industry\":\""
                    + repeat('x', 101) + "\"}";
            mvc.perform(json(post(BASE), body).with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.companyName").exists())
                    .andExpect(jsonPath("$.errors.taxCode").exists())
                    .andExpect(jsonPath("$.errors.industry").exists());
        }

        @Test
        void duplicateTaxCode_409() throws Exception {
            when(manageProfile.create(any(), any())).thenThrow(new TaxCodeAlreadyUsedException("0101234567"));
            mvc.perform(json(post(BASE), VALID).with(business()))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.detail").value("Mã số thuế đã tồn tại: 0101234567"));
        }

        @Test
        void addressTooLongForDb_dataIntegrity_422() throws Exception {
            // address không có @Size ở API — DB chặn, handler dịch sang 422.
            when(manageProfile.create(any(), any())).thenThrow(new DataIntegrityViolationException("too long"));
            mvc.perform(json(post(BASE), "{\"companyName\":\"A\",\"address\":\"" + repeat('a', 5000) + "\"}")
                            .with(business()))
                    .andExpect(status().isUnprocessableEntity());
        }

        @Test
        void alreadyHasProfile_ruleViolation_422() throws Exception {
            when(manageProfile.create(any(), any())).thenThrow(new DomainRuleViolationException("đã có hồ sơ"));
            mvc.perform(json(post(BASE), VALID).with(business()))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.detail").value("đã có hồ sơ"));
        }

        @Test
        void jwtSubjectNotUuid_401() throws Exception {
            mvc.perform(json(post(BASE), VALID).with(business().jwt(j -> j.subject("not-a-uuid"))))
                    .andExpect(status().isUnauthorized());
            verifyNoInteractions(manageProfile);
        }

        @Test
        void jwtWithoutSubject_401() throws Exception {
            mvc.perform(json(post(BASE), VALID).with(business().jwt(j -> j.claims(c -> c.remove("sub")))))
                    .andExpect(status().isUnauthorized());
            verifyNoInteractions(manageProfile);
        }

        @Test
        void jwtBusinessProfileIdNotUuid_400() throws Exception {
            mvc.perform(json(post(BASE), VALID)
                            .with(business().jwt(j -> j.subject(USER_ID.toString())
                                    .claim("business_profile_id", "xyz"))))
                    .andExpect(status().isBadRequest());
        }

        /** Số hoặc boolean vào field chuỗi → 400, không tự đổi thành chuỗi (StrictJsonMvcConfig). */
        @ParameterizedTest
        @ValueSource(strings = {
                "{\"companyName\":\"A\",\"taxCode\":3123456789}",
                "{\"companyName\":12345,\"taxCode\":\"0101234567\"}",
                "{\"companyName\":\"A\",\"taxCode\":3123456789.5}",
                "{\"companyName\":true}",
                "{\"companyName\":\"A\",\"industry\":false}",
                "{\"companyName\":\"A\",\"address\":123}"
        })
        void numberOrBooleanIntoStringField_400(String body) throws Exception {
            mvc.perform(json(post(BASE), body).with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Body không đúng định dạng JSON hoặc sai kiểu dữ liệu"));
            verifyNoInteractions(manageProfile);
        }

        @Test
        void taxCodeAsString_stillAccepted_201() throws Exception {
            when(manageProfile.create(any(), any())).thenReturn(profile());
            mvc.perform(json(post(BASE), "{\"companyName\":\"12345\",\"taxCode\":\"3123456789\"}").with(business()))
                    .andExpect(status().isCreated());
            ArgumentCaptor<CreateCommand> cmd = ArgumentCaptor.forClass(CreateCommand.class);
            verify(manageProfile).create(any(), cmd.capture());
            assertThat(cmd.getValue().taxCode()).isEqualTo("3123456789");
            assertThat(cmd.getValue().companyName()).isEqualTo("12345");
        }

        /** MST sai định dạng: phải 10 số hoặc 10 số + "-" + 3 số chi nhánh (sau khi trim). */
        @ParameterizedTest
        @ValueSource(strings = {
                "abc", "12",
                "010123456",          // 9 số
                "01012345678",        // 11 số
                "010123456a",         // có chữ
                "MST0101234567",      // tiền tố chữ
                "0101234567-01",      // chi nhánh 2 số
                "0101234567-0001",    // chi nhánh 4 số
                "0101234567-",        // thiếu chi nhánh
                "0101234567-abc",     // chi nhánh có chữ
                "0101234567001",      // 13 số không gạch
                "0101234567 001",     // cách thay cho gạch
                "0101234567_001",     // sai ký tự nối
                "-0101234567",
                "0101 234 567",       // khoảng trắng giữa
                "0101234567-001-002",
                "０１０１２３４５６７"  // chữ số full-width (Unicode)
        })
        void taxCodeWrongFormat_400(String taxCode) throws Exception {
            mvc.perform(json(post(BASE), "{\"companyName\":\"A\",\"taxCode\":\"" + taxCode + "\"}")
                            .with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.taxCode").value(TAX_CODE_MSG));
            verifyNoInteractions(manageProfile);
        }

        @ParameterizedTest
        @ValueSource(strings = {"0101234567", "0101234567-001", "0000000000", "9999999999-999"})
        void taxCodeValidFormats_201(String taxCode) throws Exception {
            when(manageProfile.create(any(), any())).thenReturn(profile());
            mvc.perform(json(post(BASE), "{\"companyName\":\"A\",\"taxCode\":\"" + taxCode + "\"}")
                            .with(business()))
                    .andExpect(status().isCreated());
            ArgumentCaptor<CreateCommand> cmd = ArgumentCaptor.forClass(CreateCommand.class);
            verify(manageProfile).create(any(), cmd.capture());
            assertThat(cmd.getValue().taxCode()).isEqualTo(taxCode);
        }

        /** Trim trước khi kiểm: khoảng trắng/tab đầu cuối vẫn hợp lệ (domain tự trim khi lưu). */
        @ParameterizedTest
        @ValueSource(strings = {"  0101234567  ", "\\t0101234567-001\\n", " 0101234567-001"})
        void taxCodeSurroundingWhitespace_trimmed_201(String taxCode) throws Exception {
            when(manageProfile.create(any(), any())).thenReturn(profile());
            mvc.perform(json(post(BASE), "{\"companyName\":\"A\",\"taxCode\":\"" + taxCode + "\"}")
                            .with(business()))
                    .andExpect(status().isCreated());
        }

        /** MST không bắt buộc: không gửi, null, rỗng hoặc toàn khoảng trắng đều được nhận (= không có MST). */
        @ParameterizedTest
        @ValueSource(strings = {
                "{\"companyName\":\"A\"}",
                "{\"companyName\":\"A\",\"taxCode\":null}",
                "{\"companyName\":\"A\",\"taxCode\":\"\"}",
                "{\"companyName\":\"A\",\"taxCode\":\"   \"}"
        })
        void taxCodeAbsentOrBlank_201(String body) throws Exception {
            when(manageProfile.create(any(), any())).thenReturn(profile());
            mvc.perform(json(post(BASE), body).with(business())).andExpect(status().isCreated());
        }

        @Test
        void taxCodeWrongFormat_andOtherErrors_allReported() throws Exception {
            mvc.perform(json(post(BASE), "{\"companyName\":\"\",\"taxCode\":\"0101234567-01\"}")
                            .with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.companyName").exists())
                    .andExpect(jsonPath("$.errors.taxCode").value(TAX_CODE_MSG));
        }
    }

    @Nested
    class ListProfiles {

        @Test
        void admin_200_list() throws Exception {
            when(profileQuery.getAll()).thenReturn(List.of(profile()));
            mvc.perform(get(BASE).with(admin()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].code").value("BSN000001"));
        }

        @Test
        void moderator_byCode_200() throws Exception {
            when(profileQuery.getByCode("BSN000001")).thenReturn(profile());
            mvc.perform(get(BASE).param("code", "BSN000001").with(moderator()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1));
            verify(profileQuery, never()).getAll();
        }

        @Test
        void byCode_notFound_404() throws Exception {
            when(profileQuery.getByCode("NOPE")).thenThrow(new BusinessProfileNotFoundException(UUID.randomUUID()));
            mvc.perform(get(BASE).param("code", "NOPE").with(admin())).andExpect(status().isNotFound());
        }

        @Test
        void business_403() throws Exception {
            mvc.perform(get(BASE).with(business())).andExpect(status().isForbidden());
        }

        @Test
        void noToken_401() throws Exception {
            mvc.perform(get(BASE)).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    class Mine {

        @Test
        void getMine_200() throws Exception {
            when(profileQuery.getMine(any())).thenReturn(profile());
            mvc.perform(get(BASE + "/mine").with(business()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.companyName").value("Công ty A"));
        }

        @Test
        void getMine_noProfile_404() throws Exception {
            when(profileQuery.getMine(any())).thenThrow(new BusinessProfileNotFoundException(TENANT_ID));
            mvc.perform(get(BASE + "/mine").with(businessWithoutTenant())).andExpect(status().isNotFound());
        }

        @Test
        void getMine_koc_403() throws Exception {
            mvc.perform(get(BASE + "/mine").with(koc())).andExpect(status().isForbidden());
        }

        @Test
        void getMine_noToken_401() throws Exception {
            mvc.perform(get(BASE + "/mine")).andExpect(status().isUnauthorized());
        }

        @Test
        void updateMine_partial_200() throws Exception {
            when(manageProfile.updateMine(any(), any())).thenReturn(profile());
            mvc.perform(json(put(BASE + "/mine"), "{\"industry\":\"Thời trang\"}").with(business()))
                    .andExpect(status().isOk());
            ArgumentCaptor<UpdateCommand> cmd = ArgumentCaptor.forClass(UpdateCommand.class);
            verify(manageProfile).updateMine(any(), cmd.capture());
            assertThat(cmd.getValue().industry()).isEqualTo("Thời trang");
            assertThat(cmd.getValue().companyName()).isNull();
        }

        @Test
        void updateMine_emptyObject_200_noChange() throws Exception {
            when(manageProfile.updateMine(any(), any())).thenReturn(profile());
            mvc.perform(json(put(BASE + "/mine"), "{}").with(business())).andExpect(status().isOk());
        }

        @Test
        void updateMine_noBody_400() throws Exception {
            mvc.perform(put(BASE + "/mine").contentType(MediaType.APPLICATION_JSON).with(business()))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void updateMine_malformed_400() throws Exception {
            mvc.perform(json(put(BASE + "/mine"), "{\"industry\":").with(business()))
                    .andExpect(status().isBadRequest());
        }

        @ParameterizedTest
        @ValueSource(strings = {"{\"taxCode\":3123456789}", "{\"companyName\":true}", "{\"industry\":1.5}"})
        void updateMine_numberOrBooleanIntoString_400(String body) throws Exception {
            mvc.perform(json(put(BASE + "/mine"), body).with(business()))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(manageProfile);
        }

        @Test
        void updateMine_tooLong_400() throws Exception {
            mvc.perform(json(put(BASE + "/mine"), "{\"companyName\":\"" + repeat('a', 201) + "\"}")
                            .with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.companyName").exists());
            verifyNoInteractions(manageProfile);
        }

        @Test
        void updateMine_blankCompanyName_domain422() throws Exception {
            when(manageProfile.updateMine(any(), any()))
                    .thenThrow(new DomainRuleViolationException("companyName is required"));
            mvc.perform(json(put(BASE + "/mine"), "{\"companyName\":\"   \"}").with(business()))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.detail").value("companyName is required"));
        }

        @Test
        void updateMine_approvedProfile_403() throws Exception {
            when(manageProfile.updateMine(any(), any()))
                    .thenThrow(new OperationNotPermittedException("Hồ sơ đã duyệt"));
            mvc.perform(json(put(BASE + "/mine"), "{\"industry\":\"X\"}").with(business()))
                    .andExpect(status().isForbidden());
        }

        @Test
        void updateMine_optimisticLock_409() throws Exception {
            when(manageProfile.updateMine(any(), any()))
                    .thenThrow(new OptimisticLockingFailureException("stale"));
            mvc.perform(json(put(BASE + "/mine"), "{\"industry\":\"X\"}").with(business()))
                    .andExpect(status().isConflict());
        }

        @ParameterizedTest
        @ValueSource(strings = {"010123456", "01012345678", "010123456a", "0101234567-01", "0101 234 567"})
        void updateMine_taxCodeWrongFormat_400(String taxCode) throws Exception {
            mvc.perform(json(put(BASE + "/mine"), "{\"taxCode\":\"" + taxCode + "\"}").with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.taxCode").value(TAX_CODE_MSG));
            verifyNoInteractions(manageProfile);
        }

        @ParameterizedTest
        @ValueSource(strings = {"0101234567", "0101234567-001", " 0101234567-001 "})
        void updateMine_taxCodeValid_200(String taxCode) throws Exception {
            when(manageProfile.updateMine(any(), any())).thenReturn(profile());
            mvc.perform(json(put(BASE + "/mine"), "{\"taxCode\":\"" + taxCode + "\"}").with(business()))
                    .andExpect(status().isOk());
        }

        /** Patch không gửi taxCode thì không kiểm MST. */
        @Test
        void updateMine_withoutTaxCode_notValidated_200() throws Exception {
            when(manageProfile.updateMine(any(), any())).thenReturn(profile());
            mvc.perform(json(put(BASE + "/mine"), "{\"companyName\":\"B\",\"taxCode\":null}").with(business()))
                    .andExpect(status().isOk());
            ArgumentCaptor<UpdateCommand> cmd = ArgumentCaptor.forClass(UpdateCommand.class);
            verify(manageProfile).updateMine(any(), cmd.capture());
            assertThat(cmd.getValue().taxCode()).isNull();
        }

        @Test
        void updateMine_duplicateTaxCode_409() throws Exception {
            when(manageProfile.updateMine(any(), any())).thenThrow(new TaxCodeAlreadyUsedException("0101234567"));
            mvc.perform(json(put(BASE + "/mine"), "{\"taxCode\":\"0101234567\"}").with(business()))
                    .andExpect(status().isConflict());
        }

        @Test
        void updateMine_moderator_403() throws Exception {
            mvc.perform(json(put(BASE + "/mine"), "{}").with(moderator())).andExpect(status().isForbidden());
        }

        @Test
        void submitMine_200_noBodyNeeded() throws Exception {
            when(manageProfile.submitMine(any())).thenReturn(profile());
            mvc.perform(post(BASE + "/mine/submit").with(business()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.reviewStatus").value("PENDING"));
        }

        @Test
        void submitMine_notRejected_422() throws Exception {
            when(manageProfile.submitMine(any())).thenThrow(new DomainRuleViolationException("không ở REJECTED"));
            mvc.perform(post(BASE + "/mine/submit").with(business())).andExpect(status().isUnprocessableEntity());
        }

        @Test
        void submitMine_conflict_409() throws Exception {
            when(manageProfile.submitMine(any())).thenThrow(new ReviewStateConflictException("đổi trạng thái"));
            mvc.perform(post(BASE + "/mine/submit").with(business())).andExpect(status().isConflict());
        }

        @Test
        void submitMine_koc_403_noToken_401() throws Exception {
            mvc.perform(post(BASE + "/mine/submit").with(koc())).andExpect(status().isForbidden());
            mvc.perform(post(BASE + "/mine/submit")).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    class ById {

        @Test
        void getById_200() throws Exception {
            when(profileQuery.getById(PROFILE_ID)).thenReturn(profile());
            mvc.perform(get(BASE + "/" + PROFILE_ID).with(moderator()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(PROFILE_ID.toString()));
        }

        @ParameterizedTest
        @ValueSource(strings = {"abc", "123", "11111111-1111-1111-1111", "zzzzzzzz-zzzz-zzzz-zzzz-zzzzzzzzzzzz"})
        void getById_invalidUuid_400(String id) throws Exception {
            mvc.perform(get(BASE + "/" + id).with(admin())).andExpect(status().isBadRequest());
            verifyNoInteractions(profileQuery);
        }

        @Test
        void getById_notFound_404() throws Exception {
            UUID id = UUID.randomUUID();
            when(profileQuery.getById(id)).thenThrow(new BusinessProfileNotFoundException(id));
            mvc.perform(get(BASE + "/" + id).with(admin())).andExpect(status().isNotFound());
        }

        @Test
        void getById_business_403() throws Exception {
            mvc.perform(get(BASE + "/" + PROFILE_ID).with(business())).andExpect(status().isForbidden());
        }

        @Test
        void updateById_admin_200() throws Exception {
            when(manageProfile.update(any(), eq(PROFILE_ID), any())).thenReturn(profile());
            mvc.perform(json(put(BASE + "/" + PROFILE_ID), "{\"companyName\":\"B\"}").with(admin()))
                    .andExpect(status().isOk());
        }

        @Test
        void updateById_business_403_moderator_403() throws Exception {
            mvc.perform(json(put(BASE + "/" + PROFILE_ID), "{}").with(business())).andExpect(status().isForbidden());
            mvc.perform(json(put(BASE + "/" + PROFILE_ID), "{}").with(moderator())).andExpect(status().isForbidden());
            verifyNoInteractions(manageProfile);
        }

        @Test
        void updateById_invalidUuid_400() throws Exception {
            mvc.perform(json(put(BASE + "/not-uuid"), "{}").with(admin())).andExpect(status().isBadRequest());
        }

        @Test
        void updateById_tooLongTaxCode_400() throws Exception {
            mvc.perform(json(put(BASE + "/" + PROFILE_ID), "{\"taxCode\":\"" + repeat('9', 51) + "\"}")
                            .with(admin()))
                    .andExpect(status().isBadRequest());
        }

        @ParameterizedTest
        @ValueSource(strings = {"999999999", "0101234567-01", "0101234567x"})
        void updateById_taxCodeWrongFormat_400(String taxCode) throws Exception {
            mvc.perform(json(put(BASE + "/" + PROFILE_ID), "{\"taxCode\":\"" + taxCode + "\"}").with(admin()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.taxCode").value(TAX_CODE_MSG));
            verifyNoInteractions(manageProfile);
        }

        @Test
        void updateById_taxCodeBranch_200() throws Exception {
            when(manageProfile.update(any(), any(), any())).thenReturn(profile());
            mvc.perform(json(put(BASE + "/" + PROFILE_ID), "{\"taxCode\":\"0101234567-001\"}").with(admin()))
                    .andExpect(status().isOk());
        }

        @Test
        void updateById_notFound_404() throws Exception {
            when(manageProfile.update(any(), any(), any()))
                    .thenThrow(new BusinessProfileNotFoundException(PROFILE_ID));
            mvc.perform(json(put(BASE + "/" + PROFILE_ID), "{}").with(admin())).andExpect(status().isNotFound());
        }

        @Test
        void delete_admin_204() throws Exception {
            mvc.perform(delete(BASE + "/" + PROFILE_ID).with(admin())).andExpect(status().isNoContent());
            verify(manageProfile).delete(PROFILE_ID);
        }

        @Test
        void delete_invalidUuid_400() throws Exception {
            mvc.perform(delete(BASE + "/xyz").with(admin())).andExpect(status().isBadRequest());
        }

        @Test
        void delete_notFound_404() throws Exception {
            doThrow(new BusinessProfileNotFoundException(PROFILE_ID)).when(manageProfile).delete(PROFILE_ID);
            mvc.perform(delete(BASE + "/" + PROFILE_ID).with(admin())).andExpect(status().isNotFound());
        }

        @Test
        void delete_moderator_403_noToken_401() throws Exception {
            mvc.perform(delete(BASE + "/" + PROFILE_ID).with(moderator())).andExpect(status().isForbidden());
            mvc.perform(delete(BASE + "/" + PROFILE_ID)).andExpect(status().isUnauthorized());
            verifyNoInteractions(manageProfile);
        }
    }
}
