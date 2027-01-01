package com.influencer.business.api.web.request;

import com.influencer.business.core.application.port.out.UploadFilePort.AttachedFile;
import com.influencer.business.core.domain.exception.CertificateNotFoundException;
import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.exception.ReviewStateConflictException;
import com.influencer.business.core.domain.exception.UpstreamServiceException;
import com.influencer.business.core.domain.model.BusinessCertificate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.io.FileNotFoundException;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Dữ liệu request đầu vào cho /api/v1/businesses/certificates.
 * ManageCertificateUseCase là CertificateService thật; FileStoragePort/UploadFilePort/repository mock
 * → không ghi file ra đĩa, không gọi upload-service/Cloudinary.
 */
class CertificateControllerRequestTest extends RequestTestBase {

    private static final String BASE = "/api/v1/businesses/certificates";
    private static final int MAX_BYTES = 5 * 1024 * 1024;
    private static final UUID CERT_ID = UUID.fromString("33333333-3333-3333-3333-333333333333");
    private static final UUID FILE_ID = UUID.fromString("44444444-4444-4444-4444-444444444444");
    private static final UUID NEW_FILE_ID = UUID.fromString("55555555-5555-5555-5555-555555555555");

    @BeforeEach
    void stubPorts() {
        when(certificateRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(fileStorage.getSignedUrl(anyString(), any(Duration.class))).thenReturn("http://storage.test/signed");
        when(uploadFiles.signedUrl(any(), any(Duration.class))).thenReturn("http://upload.test/signed");
    }

    private static BusinessCertificate cert(UUID tenant, String status) {
        return BusinessCertificate.restore(CERT_ID, tenant, "Giấy ĐKKD", "application/pdf", null, FILE_ID,
                1000L, status, NOW, null, null);
    }

    private static MockMultipartFile file(String filename, String contentType, int size) {
        return new MockMultipartFile("file", filename, contentType, new byte[size]);
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder b, String body) {
        return b.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Nested
    class MultipartUpload {

        @Test
        void happy_pdf_201_savedViaPortOnly() throws Exception {
            mvc.perform(multipart(BASE).file(file("dkkd.pdf", "application/pdf", 1024))
                            .param("name", "Giấy ĐKKD").with(business()))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.name").value("Giấy ĐKKD"))
                    .andExpect(jsonPath("$.fileType").value("application/pdf"))
                    .andExpect(jsonPath("$.status").value("PENDING"))
                    .andExpect(jsonPath("$.fileSize").value(1024))
                    .andExpect(jsonPath("$.fileUrl").value("http://storage.test/signed"));

            ArgumentCaptor<String> path = ArgumentCaptor.forClass(String.class);
            verify(fileStorage).save(path.capture(), any(InputStream.class), eq(1024L));
            assertThat(path.getValue()).startsWith(TENANT_ID + "/").endsWith("/dkkd.pdf");
        }

        @Test
        void nameIsTrimmed() throws Exception {
            mvc.perform(multipart(BASE).file(file("a.pdf", "application/pdf", 10))
                            .param("name", "  Giấy A  ").with(business()))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.name").value("Giấy A"));
        }

        @Test
        void exactly5MB_201() throws Exception {
            mvc.perform(multipart(BASE).file(file("big.pdf", "application/pdf", MAX_BYTES))
                            .param("name", "A").with(business()))
                    .andExpect(status().isCreated());
        }

        @Test
        void over5MB_byOneByte_400() throws Exception {
            mvc.perform(multipart(BASE).file(file("big.pdf", "application/pdf", MAX_BYTES + 1))
                            .param("name", "A").with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("File tối đa 5MB"));
            verify(fileStorage, never()).save(anyString(), any(), anyLong());
        }

        @Test
        void emptyFile_400() throws Exception {
            mvc.perform(multipart(BASE).file(file("empty.pdf", "application/pdf", 0))
                            .param("name", "A").with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("file is required"));
            verify(fileStorage, never()).save(anyString(), any(), anyLong());
        }

        @Test
        void missingFilePart_400() throws Exception {
            mvc.perform(multipart(BASE).param("name", "A").with(business()))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(fileStorage);
        }

        @Test
        void filePartWithWrongFieldName_400() throws Exception {
            mvc.perform(multipart(BASE)
                            .file(new MockMultipartFile("document", "a.pdf", "application/pdf", new byte[10]))
                            .param("name", "A").with(business()))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void missingName_400() throws Exception {
            mvc.perform(multipart(BASE).file(file("a.pdf", "application/pdf", 10)).with(business()))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(fileStorage);
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "   ", "\t"})
        void blankName_400(String name) throws Exception {
            mvc.perform(multipart(BASE).file(file("a.pdf", "application/pdf", 10))
                            .param("name", name).with(business()))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(fileStorage);
        }

        @Test
        void partWithoutContentType_400() throws Exception {
            // Không có content-type → không kiểm được loại file → từ chối (whitelist kiểm cả content-type lẫn đuôi).
            mvc.perform(multipart(BASE).file(new MockMultipartFile("file", "a.pdf", null, new byte[10]))
                            .param("name", "A").with(business()))
                    .andExpect(status().isBadRequest());
            verify(fileStorage, never()).save(anyString(), any(), anyLong());
        }

        @ParameterizedTest
        @CsvSource({
                "a.pdf, application/pdf, application/pdf",
                "a.PDF, application/pdf, application/pdf",
                "a.jpg, image/jpeg, image/jpeg",
                "a.jpeg, IMAGE/JPEG, image/jpeg",
                "a.png, image/png, image/png",
                "a.webp, image/webp; charset=binary, image/webp"
        })
        void allowedFileType_201_normalizedContentType(String filename, String contentType, String stored)
                throws Exception {
            mvc.perform(multipart(BASE).file(file(filename, contentType, 10))
                            .param("name", "A").with(business()))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.fileType").value(stored));
        }

        @ParameterizedTest
        @CsvSource({
                "virus.exe, application/pdf",          // đuôi lạ, content-type hợp lệ
                "a.pdf, text/html",                    // đuôi hợp lệ, content-type lạ
                "a.png, application/pdf",              // cả hai hợp lệ nhưng không khớp cặp
                "noextension, application/pdf",
                "a.pdf, application/octet-stream",
                "a.pdf.exe, application/pdf"
        })
        void contentTypeAndExtensionMustBothMatch_400(String filename, String contentType) throws Exception {
            mvc.perform(multipart(BASE).file(file(filename, contentType, 10))
                            .param("name", "A").with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Chỉ nhận file PDF, JPG, PNG hoặc WEBP"));
            verify(fileStorage, never()).save(anyString(), any(), anyLong());
        }

        @Test
        void veryLongFilename_truncatedKeepingExtension_201() throws Exception {
            mvc.perform(multipart(BASE).file(file(repeat('f', 300) + ".pdf", "application/pdf", 10))
                            .param("name", "A").with(business()))
                    .andExpect(status().isCreated());
            ArgumentCaptor<String> path = ArgumentCaptor.forClass(String.class);
            verify(fileStorage).save(path.capture(), any(InputStream.class), eq(10L));
            String stored = path.getValue().substring(path.getValue().lastIndexOf('/') + 1);
            assertThat(stored).hasSize(100).endsWith(".pdf");
        }

        @Test
        void nameExactly200_201() throws Exception {
            mvc.perform(multipart(BASE).file(file("a.pdf", "application/pdf", 10))
                            .param("name", repeat('n', 200)).with(business()))
                    .andExpect(status().isCreated());
        }

        @ParameterizedTest
        @ValueSource(strings = {"../../etc/passwd.pdf", "..\\..\\windows\\win.pdf", "/abs/path/x.pdf"})
        void pathTraversalFilename_sanitized(String filename) throws Exception {
            mvc.perform(multipart(BASE).file(file(filename, "application/pdf", 10))
                            .param("name", "A").with(business()))
                    .andExpect(status().isCreated());
            ArgumentCaptor<String> path = ArgumentCaptor.forClass(String.class);
            verify(fileStorage).save(path.capture(), any(InputStream.class), eq(10L));
            assertThat(path.getValue()).startsWith(TENANT_ID + "/").doesNotContain("..").doesNotContain("\\");
            assertThat(path.getValue().split("/")).hasSize(3);
        }

        @Test
        void notMultipartRequest_400() throws Exception {
            mvc.perform(post(BASE).param("name", "A").contentType(MediaType.APPLICATION_JSON).content("{}")
                            .with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Request phải là multipart/form-data"));
            verifyNoInteractions(fileStorage);
        }

        @Test
        void accountWithoutTenant_403() throws Exception {
            mvc.perform(multipart(BASE).file(file("a.pdf", "application/pdf", 10))
                            .param("name", "A").with(businessWithoutTenant()))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(fileStorage);
        }

        @Test
        void koc_moderator_403_noToken_401() throws Exception {
            mvc.perform(multipart(BASE).file(file("a.pdf", "application/pdf", 10)).param("name", "A").with(koc()))
                    .andExpect(status().isForbidden());
            mvc.perform(multipart(BASE).file(file("a.pdf", "application/pdf", 10)).param("name", "A")
                            .with(moderator()))
                    .andExpect(status().isForbidden());
            mvc.perform(multipart(BASE).file(file("a.pdf", "application/pdf", 10)).param("name", "A"))
                    .andExpect(status().isUnauthorized());
            verifyNoInteractions(fileStorage);
        }

        @ParameterizedTest
        @CsvSource({
                "virus.exe, application/x-msdownload",
                "page.html, text/html",
                "script.js, application/javascript",
                "archive.zip, application/zip"
        })
        void disallowedFileType_shouldBeRejected(String filename, String contentType) throws Exception {
            mvc.perform(multipart(BASE).file(file(filename, contentType, 10))
                            .param("name", "A").with(business()))
                    .andExpect(status().is4xxClientError());
            verify(fileStorage, never()).save(anyString(), any(), anyLong());
        }

        @Test
        void nameTooLong_shouldBe400() throws Exception {
            mvc.perform(multipart(BASE).file(file("a.pdf", "application/pdf", 10))
                            .param("name", repeat('n', 201)).with(business()))
                    .andExpect(status().isBadRequest());
            verify(fileStorage, never()).save(anyString(), any(), anyLong());
        }
    }

    @Nested
    class FromUpload {

        @BeforeEach
        void stubAttach() {
            when(uploadFiles.attachCertificate(eq(FILE_ID), eq(USER_ID), any()))
                    .thenReturn(new AttachedFile(FILE_ID, "application/pdf", 2048L));
        }

        @Test
        void happy_201() throws Exception {
            mvc.perform(json(post(BASE + "/from-upload"), "{\"name\":\"Giấy ĐKKD\",\"fileId\":\"" + FILE_ID + "\"}")
                            .with(business()))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.fileId").value(FILE_ID.toString()))
                    .andExpect(jsonPath("$.fileType").value("application/pdf"))
                    .andExpect(jsonPath("$.fileSize").value(2048))
                    .andExpect(jsonPath("$.fileUrl").value("http://upload.test/signed"))
                    .andExpect(jsonPath("$.status").value("PENDING"));
            verifyNoInteractions(fileStorage);
        }

        @Test
        void emptyObject_400_bothFields() throws Exception {
            mvc.perform(json(post(BASE + "/from-upload"), "{}").with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.name").exists())
                    .andExpect(jsonPath("$.errors.fileId").exists());
            verifyNoInteractions(uploadFiles);
        }

        @Test
        void noBody_400() throws Exception {
            mvc.perform(post(BASE + "/from-upload").contentType(MediaType.APPLICATION_JSON).with(business()))
                    .andExpect(status().isBadRequest());
        }

        @ParameterizedTest
        @ValueSource(strings = {"null", "\"\"", "\"   \""})
        void nameMissingOrBlank_400(String name) throws Exception {
            mvc.perform(json(post(BASE + "/from-upload"), "{\"name\":" + name + ",\"fileId\":\"" + FILE_ID + "\"}")
                            .with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.name").exists());
        }

        @Test
        void fileIdNull_400() throws Exception {
            mvc.perform(json(post(BASE + "/from-upload"), "{\"name\":\"A\",\"fileId\":null}").with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.fileId").exists());
        }

        @ParameterizedTest
        @ValueSource(strings = {"\"abc\"", "\"\"", "123", "true", "\"44444444-4444-4444-4444\"", "[]", "{}"})
        void fileIdWrongFormat_400(String fileId) throws Exception {
            mvc.perform(json(post(BASE + "/from-upload"), "{\"name\":\"A\",\"fileId\":" + fileId + "}")
                            .with(business()))
                    .andExpect(status().isBadRequest());
            verifyNoInteractions(uploadFiles);
        }

        @Test
        void name200_ok_201_400() throws Exception {
            mvc.perform(json(post(BASE + "/from-upload"),
                            "{\"name\":\"" + repeat('n', 200) + "\",\"fileId\":\"" + FILE_ID + "\"}").with(business()))
                    .andExpect(status().isCreated());
            mvc.perform(json(post(BASE + "/from-upload"),
                            "{\"name\":\"" + repeat('n', 201) + "\",\"fileId\":\"" + FILE_ID + "\"}").with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.name").exists());
        }

        @Test
        void malformedJson_400() throws Exception {
            mvc.perform(json(post(BASE + "/from-upload"), "{\"name\":\"A\",").with(business()))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void fileNotOwned_403() throws Exception {
            when(uploadFiles.attachCertificate(eq(FILE_ID), any(), any()))
                    .thenThrow(new OperationNotPermittedException("File không thuộc người gọi"));
            mvc.perform(json(post(BASE + "/from-upload"), "{\"name\":\"A\",\"fileId\":\"" + FILE_ID + "\"}")
                            .with(business()))
                    .andExpect(status().isForbidden());
        }

        @Test
        void fileNotExist_400() throws Exception {
            when(uploadFiles.attachCertificate(eq(FILE_ID), any(), any()))
                    .thenThrow(new IllegalArgumentException("Không có file"));
            mvc.perform(json(post(BASE + "/from-upload"), "{\"name\":\"A\",\"fileId\":\"" + FILE_ID + "\"}")
                            .with(business()))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void fileNotReady_422() throws Exception {
            when(uploadFiles.attachCertificate(eq(FILE_ID), any(), any()))
                    .thenThrow(new DomainRuleViolationException("File chưa sẵn sàng"));
            mvc.perform(json(post(BASE + "/from-upload"), "{\"name\":\"A\",\"fileId\":\"" + FILE_ID + "\"}")
                            .with(business()))
                    .andExpect(status().isUnprocessableEntity());
        }

        @Test
        void uploadServiceDown_502() throws Exception {
            when(uploadFiles.attachCertificate(eq(FILE_ID), any(), any()))
                    .thenThrow(new UpstreamServiceException("upload-service lỗi"));
            mvc.perform(json(post(BASE + "/from-upload"), "{\"name\":\"A\",\"fileId\":\"" + FILE_ID + "\"}")
                            .with(business()))
                    .andExpect(status().isBadGateway());
        }

        @Test
        void saveFails_attachedFileDeleted_422() throws Exception {
            when(certificateRepository.save(any()))
                    .thenThrow(new org.springframework.dao.DataIntegrityViolationException("x"));
            mvc.perform(json(post(BASE + "/from-upload"), "{\"name\":\"A\",\"fileId\":\"" + FILE_ID + "\"}")
                            .with(business()))
                    .andExpect(status().isUnprocessableEntity());
            verify(uploadFiles).delete(FILE_ID);
        }

        @Test
        void noTenant_403_koc_403_noToken_401() throws Exception {
            String body = "{\"name\":\"A\",\"fileId\":\"" + FILE_ID + "\"}";
            mvc.perform(json(post(BASE + "/from-upload"), body).with(businessWithoutTenant()))
                    .andExpect(status().isForbidden());
            mvc.perform(json(post(BASE + "/from-upload"), body).with(koc())).andExpect(status().isForbidden());
            mvc.perform(json(post(BASE + "/from-upload"), body)).andExpect(status().isUnauthorized());
            verify(uploadFiles, never()).attachCertificate(any(), any(), any());
        }
    }

    @Nested
    class ReplaceFile {

        private String url() {
            return BASE + "/" + CERT_ID + "/file";
        }

        @Test
        void happy_200() throws Exception {
            when(certificateRepository.findById(CERT_ID)).thenReturn(Optional.of(cert(TENANT_ID, "REJECTED")));
            when(uploadFiles.attachCertificate(NEW_FILE_ID, USER_ID, CERT_ID))
                    .thenReturn(new AttachedFile(NEW_FILE_ID, "image/png", 3000L));
            when(certificateRepository.saveFileReplacement(any(), any(), any(), any()))
                    .thenAnswer(inv -> inv.getArgument(0));

            mvc.perform(json(put(url()), "{\"fileId\":\"" + NEW_FILE_ID + "\"}").with(business()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.fileId").value(NEW_FILE_ID.toString()))
                    .andExpect(jsonPath("$.status").value("PENDING"));
        }

        @Test
        void fileIdMissing_400() throws Exception {
            mvc.perform(json(put(url()), "{}").with(business()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.fileId").exists());
        }

        @ParameterizedTest
        @ValueSource(strings = {"\"nope\"", "1", "false"})
        void fileIdWrongFormat_400(String fileId) throws Exception {
            mvc.perform(json(put(url()), "{\"fileId\":" + fileId + "}").with(business()))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void pathIdInvalid_400() throws Exception {
            mvc.perform(json(put(BASE + "/not-uuid/file"), "{\"fileId\":\"" + NEW_FILE_ID + "\"}").with(business()))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void certNotFound_404() throws Exception {
            when(certificateRepository.findById(CERT_ID)).thenReturn(Optional.empty());
            mvc.perform(json(put(url()), "{\"fileId\":\"" + NEW_FILE_ID + "\"}").with(business()))
                    .andExpect(status().isNotFound());
        }

        @Test
        void certOfOtherTenant_404() throws Exception {
            when(certificateRepository.findById(CERT_ID)).thenReturn(Optional.of(cert(UUID.randomUUID(), "PENDING")));
            mvc.perform(json(put(url()), "{\"fileId\":\"" + NEW_FILE_ID + "\"}").with(business()))
                    .andExpect(status().isNotFound());
            verify(uploadFiles, never()).attachCertificate(any(), any(), any());
        }

        @Test
        void approvedCert_422() throws Exception {
            when(certificateRepository.findById(CERT_ID)).thenReturn(Optional.of(cert(TENANT_ID, "APPROVED")));
            mvc.perform(json(put(url()), "{\"fileId\":\"" + NEW_FILE_ID + "\"}").with(business()))
                    .andExpect(status().isUnprocessableEntity());
        }

        @Test
        void concurrentChange_409() throws Exception {
            when(certificateRepository.findById(CERT_ID)).thenReturn(Optional.of(cert(TENANT_ID, "PENDING")));
            when(uploadFiles.attachCertificate(any(), any(), any()))
                    .thenReturn(new AttachedFile(NEW_FILE_ID, "image/png", 3000L));
            when(certificateRepository.saveFileReplacement(any(), any(), any(), any()))
                    .thenThrow(new ReviewStateConflictException("đã bị đổi"));
            mvc.perform(json(put(url()), "{\"fileId\":\"" + NEW_FILE_ID + "\"}").with(business()))
                    .andExpect(status().isConflict());
        }

        @Test
        void koc_403_noToken_401() throws Exception {
            mvc.perform(json(put(url()), "{\"fileId\":\"" + NEW_FILE_ID + "\"}").with(koc()))
                    .andExpect(status().isForbidden());
            mvc.perform(json(put(url()), "{\"fileId\":\"" + NEW_FILE_ID + "\"}")).andExpect(status().isUnauthorized());
        }
    }

    @Nested
    class Listing {

        @Test
        void listMine_200() throws Exception {
            when(certificateRepository.findByBusinessProfileId(TENANT_ID))
                    .thenReturn(List.of(cert(TENANT_ID, "PENDING")));
            mvc.perform(get(BASE).with(business()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].id").value(CERT_ID.toString()))
                    .andExpect(jsonPath("$[0].fileUrl").value("http://upload.test/signed"));
        }

        @Test
        void listMine_signedUrlFails_stillOk_nullUrl() throws Exception {
            when(certificateRepository.findByBusinessProfileId(TENANT_ID))
                    .thenReturn(List.of(cert(TENANT_ID, "PENDING")));
            when(uploadFiles.signedUrl(any(), any())).thenThrow(new UpstreamServiceException("down"));
            mvc.perform(get(BASE).with(business()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].fileUrl").value(org.hamcrest.Matchers.nullValue()));
        }

        @Test
        void listMine_noTenant_403_koc_403() throws Exception {
            mvc.perform(get(BASE).with(businessWithoutTenant())).andExpect(status().isForbidden());
            mvc.perform(get(BASE).with(koc())).andExpect(status().isForbidden());
        }

        @Test
        void approved_trueFalse() throws Exception {
            when(certificateRepository.existsApprovedByBusinessProfileId(TENANT_ID)).thenReturn(true);
            mvc.perform(get(BASE + "/approved").with(business()))
                    .andExpect(status().isOk())
                    .andExpect(content().string("true"));
            when(certificateRepository.existsApprovedByBusinessProfileId(TENANT_ID)).thenReturn(false);
            mvc.perform(get(BASE + "/approved").with(business()))
                    .andExpect(content().string("false"));
        }

        @Test
        void approved_noTenant_403_noToken_401() throws Exception {
            mvc.perform(get(BASE + "/approved").with(businessWithoutTenant())).andExpect(status().isForbidden());
            mvc.perform(get(BASE + "/approved")).andExpect(status().isUnauthorized());
        }

        @Test
        void byBusiness_adminOrModerator_200() throws Exception {
            when(certificateRepository.findByBusinessProfileId(TENANT_ID))
                    .thenReturn(List.of(cert(TENANT_ID, "PENDING")));
            mvc.perform(get(BASE + "/business/" + TENANT_ID).with(admin())).andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1));
            mvc.perform(get(BASE + "/business/" + TENANT_ID).with(moderator())).andExpect(status().isOk());
        }

        @Test
        void byBusiness_business_403_invalidUuid_400() throws Exception {
            mvc.perform(get(BASE + "/business/" + TENANT_ID).with(business())).andExpect(status().isForbidden());
            mvc.perform(get(BASE + "/business/abc").with(admin())).andExpect(status().isBadRequest());
        }
    }

    @Nested
    class Review {

        private String url() {
            return BASE + "/" + CERT_ID + "/review";
        }

        @Test
        void admin_approve_200() throws Exception {
            when(reviewCertificate.review(any(), eq(CERT_ID), eq("APPROVED"), eq("ok"), eq(NOW)))
                    .thenReturn(cert(TENANT_ID, "APPROVED"));
            mvc.perform(json(put(url()), "{\"status\":\"APPROVED\",\"notes\":\"ok\"}").with(admin()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("APPROVED"));
        }

        @Test
        void notesOptional_200() throws Exception {
            when(reviewCertificate.review(any(), any(), any(), any(), any())).thenReturn(cert(TENANT_ID, "REJECTED"));
            mvc.perform(json(put(url()), "{\"status\":\"REJECTED\"}").with(admin())).andExpect(status().isOk());
        }

        @ParameterizedTest
        @ValueSource(strings = {"{}", "{\"status\":null}", "{\"status\":\"\"}", "{\"status\":\"  \"}"})
        void statusMissingOrBlank_400(String body) throws Exception {
            mvc.perform(json(put(url()), body).with(admin()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.status").value("status is required"));
            verifyNoInteractions(reviewCertificate);
        }

        @Test
        void unknownStatus_fromDomain_400() throws Exception {
            when(reviewCertificate.review(any(), any(), eq("MAYBE"), any(), any()))
                    .thenThrow(new IllegalArgumentException("Trạng thái duyệt phải là APPROVED hoặc REJECTED"));
            mvc.perform(json(put(url()), "{\"status\":\"MAYBE\"}").with(admin()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Trạng thái duyệt phải là APPROVED hoặc REJECTED"));
        }

        @Test
        void notes500_ok_501_400() throws Exception {
            when(reviewCertificate.review(any(), any(), any(), any(), any())).thenReturn(cert(TENANT_ID, "REJECTED"));
            mvc.perform(json(put(url()), "{\"status\":\"REJECTED\",\"notes\":\"" + repeat('n', 500) + "\"}")
                            .with(admin()))
                    .andExpect(status().isOk());
            mvc.perform(json(put(url()), "{\"status\":\"REJECTED\",\"notes\":\"" + repeat('n', 501) + "\"}")
                            .with(admin()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.errors.notes").exists());
        }

        @Test
        void alreadyReviewed_422() throws Exception {
            when(reviewCertificate.review(any(), any(), any(), any(), any()))
                    .thenThrow(new DomainRuleViolationException("Giấy chứng nhận đã được xử lý trước đó"));
            mvc.perform(json(put(url()), "{\"status\":\"APPROVED\"}").with(admin()))
                    .andExpect(status().isUnprocessableEntity());
        }

        @Test
        void notFound_404() throws Exception {
            when(reviewCertificate.review(any(), any(), any(), any(), any()))
                    .thenThrow(new CertificateNotFoundException("Không tìm thấy giấy chứng nhận"));
            mvc.perform(json(put(url()), "{\"status\":\"APPROVED\"}").with(admin())).andExpect(status().isNotFound());
        }

        @Test
        void invalidPathId_400_malformed_400() throws Exception {
            mvc.perform(json(put(BASE + "/x/review"), "{\"status\":\"APPROVED\"}").with(admin()))
                    .andExpect(status().isBadRequest());
            mvc.perform(json(put(url()), "{\"status\":").with(admin())).andExpect(status().isBadRequest());
        }

        @Test
        void business_moderator_403() throws Exception {
            mvc.perform(json(put(url()), "{\"status\":\"APPROVED\"}").with(business())).andExpect(status().isForbidden());
            mvc.perform(json(put(url()), "{\"status\":\"APPROVED\"}").with(moderator()))
                    .andExpect(status().isForbidden());
            verifyNoInteractions(reviewCertificate);
        }
    }

    @Nested
    class Download {

        private static final String PATH = TENANT_ID + "/" + CERT_ID + "/dkkd.pdf";

        @Test
        void validSignature_200_attachment() throws Exception {
            when(fileStorage.verifySignedUrl(eq(PATH), any(), eq("good"))).thenReturn(true);
            when(fileStorage.open(PATH)).thenReturn(new ByteArrayInputStream(new byte[]{1, 2, 3}));
            mvc.perform(get(BASE + "/file").param("path", PATH).param("exp", "1893456000").param("sig", "good")
                            .with(business()))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"dkkd.pdf\""));
        }

        @Test
        void badSignature_403() throws Exception {
            when(fileStorage.verifySignedUrl(any(), any(), any())).thenReturn(false);
            mvc.perform(get(BASE + "/file").param("path", PATH).param("exp", "1893456000").param("sig", "bad")
                            .with(business()))
                    .andExpect(status().isForbidden());
            verify(fileStorage, never()).open(any());
        }

        @ParameterizedTest
        @ValueSource(strings = {"abc", "1.5", "99999999999999999999"})
        void expNotLong_400(String exp) throws Exception {
            mvc.perform(get(BASE + "/file").param("path", PATH).param("exp", exp).param("sig", "s").with(business()))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void missingParams_400() throws Exception {
            mvc.perform(get(BASE + "/file").param("exp", "1").param("sig", "s").with(business()))
                    .andExpect(status().isBadRequest());
            mvc.perform(get(BASE + "/file").param("path", PATH).param("sig", "s").with(business()))
                    .andExpect(status().isBadRequest());
            mvc.perform(get(BASE + "/file").param("path", PATH).param("exp", "1").with(business()))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void validSignature_withoutJwt_shouldBe200() throws Exception {
            when(fileStorage.verifySignedUrl(eq(PATH), any(), eq("good"))).thenReturn(true);
            when(fileStorage.open(PATH)).thenReturn(new ByteArrayInputStream(new byte[]{1}));
            mvc.perform(get(BASE + "/file").param("path", PATH).param("exp", "1893456000").param("sig", "good"))
                    .andExpect(status().isOk());
        }

        @Test
        void badSignature_withoutJwt_stillForbidden() throws Exception {
            when(fileStorage.verifySignedUrl(any(), any(), any())).thenReturn(false);
            mvc.perform(get(BASE + "/file").param("path", PATH).param("exp", "1893456000").param("sig", "bad"))
                    .andExpect(status().isForbidden());
            verify(fileStorage, never()).open(any());
        }

        @Test
        void missingSig_withoutJwt_400() throws Exception {
            mvc.perform(get(BASE + "/file").param("path", PATH).param("exp", "1893456000"))
                    .andExpect(status().isBadRequest());
            verify(fileStorage, never()).open(any());
        }

        @Test
        void otherIoError_notTreatedAs404() throws Exception {
            when(fileStorage.verifySignedUrl(any(), any(), any())).thenReturn(true);
            when(fileStorage.open(PATH)).thenThrow(new UncheckedIOException(new java.io.IOException("disk")));
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> mvc.perform(get(BASE + "/file")
                            .param("path", PATH).param("exp", "1893456000").param("sig", "good")))
                    .hasRootCauseInstanceOf(java.io.IOException.class);
        }

        @Test
        void fileMissing_shouldBe404() throws Exception {
            when(fileStorage.verifySignedUrl(any(), any(), any())).thenReturn(true);
            when(fileStorage.open(PATH)).thenThrow(new UncheckedIOException(new FileNotFoundException(PATH)));
            mvc.perform(get(BASE + "/file").param("path", PATH).param("exp", "1893456000").param("sig", "good")
                            .with(business()))
                    .andExpect(status().isNotFound());
        }
    }
}
