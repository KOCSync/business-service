package com.influencer.business.api.web.request;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lỗi request chung của Spring MVC được map ra ProblemDetail đúng mã (không rơi về 500). */
class ErrorMappingRequestTest extends RequestTestBase {

    private static final String CERTS = "/api/v1/businesses/certificates";

    @Test
    void methodNotSupported_405() throws Exception {
        mvc.perform(put(CERTS + "/approved").with(business()))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.status").value(405));
    }

    @Test
    void unknownPath_404() throws Exception {
        mvc.perform(get("/api/v1/businesses/khong-ton-tai/abc/xyz").with(business()))
                .andExpect(status().isNotFound());
    }

    @Test
    void malformedJson_400_problemDetail() throws Exception {
        mvc.perform(post(CERTS + "/from-upload").contentType(MediaType.APPLICATION_JSON).content("{\"name\":")
                        .with(business()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Body không đúng định dạng JSON hoặc sai kiểu dữ liệu"));
    }

    @Test
    void jsonEndpoint_wrongContentType_415_notServerError() throws Exception {
        mvc.perform(post(CERTS + "/from-upload").contentType(MediaType.TEXT_PLAIN).content("x").with(business()))
                .andExpect(status().isUnsupportedMediaType());
    }
}
