package com.influencer.business.infra.upload;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.influencer.business.core.application.port.out.UploadFilePort.AttachedFile;
import com.influencer.business.core.domain.exception.DomainRuleViolationException;
import com.influencer.business.core.domain.exception.OperationNotPermittedException;
import com.influencer.business.core.domain.exception.UpstreamServiceException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UploadServiceAdapterTest {

    @Test
    void parsesInternalFileResponseAndPrefersVerifiedFormat() throws Exception {
        UUID id = UUID.randomUUID();
        String json = """
                {"fileId":"%s","ownerUserId":"%s","purpose":"BUSINESS_CERTIFICATE","status":"ATTACHED",
                 "originalFilename":"giay.png","contentType":"image/png","format":"pdf","bytes":81920,
                 "entityType":"certificate","entityId":"%s"}
                """.formatted(id, UUID.randomUUID(), UUID.randomUUID());

        UploadServiceAdapter.FileResponse r = new ObjectMapper().readValue(json, UploadServiceAdapter.FileResponse.class);
        AttachedFile f = UploadServiceAdapter.toAttached(id, r);

        assertThat(f.fileId()).isEqualTo(id);
        assertThat(f.bytes()).isEqualTo(81920);
        assertThat(f.contentType()).isEqualTo("application/pdf");
    }

    @Test
    void mapsUpstreamErrors() {
        assertThat(UploadServiceAdapter.mapError("x", 403)).isInstanceOf(OperationNotPermittedException.class);
        assertThat(UploadServiceAdapter.mapError("x", 404)).isInstanceOf(IllegalArgumentException.class);
        assertThat(UploadServiceAdapter.mapError("x", 409)).isInstanceOf(DomainRuleViolationException.class);
        assertThat(UploadServiceAdapter.mapError("x", 503)).isInstanceOf(UpstreamServiceException.class);
    }

    @Test
    void notConfigured_failsWith502() {
        UploadServiceAdapter adapter = new UploadServiceAdapter(new UploadProperties("http://localhost:1", ""));

        assertThatThrownBy(() -> adapter.attachCertificate(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID()))
                .isInstanceOf(UpstreamServiceException.class);
    }
}
