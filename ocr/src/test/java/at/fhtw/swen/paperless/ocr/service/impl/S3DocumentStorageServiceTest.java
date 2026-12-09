package at.fhtw.swen.paperless.ocr.service.impl;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.Resource;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.ResponseTransformer;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class S3DocumentStorageServiceTest {

    @Mock
    private S3Client s3;

    @Test
    @SuppressWarnings("unchecked")
    void load_shouldRequestBucketAndKeyAndReturnContentAsFile() throws IOException {
        UUID id = UUID.randomUUID();
        when(s3.getObject(any(GetObjectRequest.class), any(ResponseTransformer.class)))
                .thenReturn(ResponseBytes.fromByteArray(
                        GetObjectResponse.builder().build(),
                        "pdf bytes".getBytes(StandardCharsets.UTF_8)));

        Resource resource = new S3DocumentStorageService(s3, "my-bucket").load(id);

        ArgumentCaptor<GetObjectRequest> request =
                ArgumentCaptor.forClass(GetObjectRequest.class);
        verify(s3).getObject(request.capture(), any(ResponseTransformer.class));
        assertThat(request.getValue().bucket()).isEqualTo("my-bucket");
        assertThat(request.getValue().key()).isEqualTo(id.toString());
        assertThat(resource.getContentAsString(StandardCharsets.UTF_8))
                .isEqualTo("pdf bytes");
        resource.getFile().delete();
    }

    @Test
    @SuppressWarnings("unchecked")
    void load_whenS3Fails_shouldThrowIllegalStateExceptionWithCause() {
        UUID id = UUID.randomUUID();
        NoSuchKeyException missing = NoSuchKeyException.builder().message("no key").build();
        when(s3.getObject(any(GetObjectRequest.class), any(ResponseTransformer.class)))
                .thenThrow(missing);

        assertThatThrownBy(() -> new S3DocumentStorageService(s3, "my-bucket").load(id))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Failed to load document from S3: " + id)
                .hasCause(missing);
    }
}
