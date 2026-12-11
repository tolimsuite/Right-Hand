package cn.tolim.righthand.infra.asset;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.awscore.exception.AwsServiceException;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class S3ObjectStorageTest {

    private static final S3ObjectStorageConfig CONFIG = new S3ObjectStorageConfig(
            "http://localhost:9000", "us-east-1", "canvas-assets", "access-key", "secret-key", true);
    private static final Duration TTL = Duration.ofMinutes(10);

    private final S3Client client = mock(S3Client.class);
    private final S3Presigner presigner = mock(S3Presigner.class);
    private final S3ObjectStorage storage = new S3ObjectStorage(CONFIG, client, presigner);

    @Test
    void putUploadsContentAndReturnsS3Uri() {
        byte[] content = "pixels 像素".getBytes(StandardCharsets.UTF_8);

        String uri = storage.put(content, "image/png");

        ArgumentCaptor<PutObjectRequest> request = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(client).putObject(request.capture(), any(RequestBody.class));
        assertEquals(CONFIG.bucket(), request.getValue().bucket());
        assertEquals("image/png", request.getValue().contentType());
        String key = request.getValue().key();
        assertTrue(key.endsWith(".bin"));
        UUID.fromString(key.substring(0, key.length() - ".bin".length()));
        assertEquals("s3://canvas-assets/" + key, uri);
    }

    @Test
    void assignsUniqueKeyPerPut() {
        String first = storage.put(new byte[]{1}, "image/png");
        String second = storage.put(new byte[]{1}, "image/png");

        assertNotEquals(first, second);
    }

    @Test
    void getReturnsStoredBytes() {
        byte[] content = "pixels 像素".getBytes(StandardCharsets.UTF_8);
        when(client.getObjectAsBytes(any(GetObjectRequest.class)))
                .thenReturn(ResponseBytes.fromByteArray(GetObjectResponse.builder().build(), content));

        Optional<byte[]> loaded = storage.get("s3://canvas-assets/object.bin");

        assertArrayEquals(content, loaded.orElseThrow());
        ArgumentCaptor<GetObjectRequest> request = ArgumentCaptor.forClass(GetObjectRequest.class);
        verify(client).getObjectAsBytes(request.capture());
        assertEquals(CONFIG.bucket(), request.getValue().bucket());
        assertEquals("object.bin", request.getValue().key());
    }

    @Test
    void getReturnsEmptyWhenObjectIsMissing() {
        when(client.getObjectAsBytes(any(GetObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().message("missing").build());

        assertEquals(Optional.empty(), storage.get("s3://canvas-assets/missing.bin"));
    }

    @Test
    void getRangeAsksForTheRequestedByteRange() {
        byte[] content = "234".getBytes(StandardCharsets.UTF_8);
        when(client.getObjectAsBytes(any(GetObjectRequest.class)))
                .thenReturn(ResponseBytes.fromByteArray(GetObjectResponse.builder().build(), content));

        Optional<byte[]> loaded = storage.getRange("s3://canvas-assets/object.bin", 2, 3);

        assertArrayEquals(content, loaded.orElseThrow());
        ArgumentCaptor<GetObjectRequest> request = ArgumentCaptor.forClass(GetObjectRequest.class);
        verify(client).getObjectAsBytes(request.capture());
        assertEquals("bytes=2-4", request.getValue().range());
        assertEquals("object.bin", request.getValue().key());
    }

    @Test
    void getRangeReturnsEmptyWhenObjectIsMissing() {
        when(client.getObjectAsBytes(any(GetObjectRequest.class)))
                .thenThrow(NoSuchKeyException.builder().message("missing").build());

        assertEquals(Optional.empty(), storage.getRange("s3://canvas-assets/missing.bin", 0, 1));
    }

    @Test
    void getRangeRejectsNonPositiveLengthAndNegativeOffset() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> storage.getRange("s3://canvas-assets/object.bin", 0, 0)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> storage.getRange("s3://canvas-assets/object.bin", -1, 1)).errorCode());
        verifyNoInteractions(client);
    }

    @Test
    void deleteSendsTheDeleteRequest() {
        assertTrue(storage.delete("s3://canvas-assets/object.bin"));

        ArgumentCaptor<DeleteObjectRequest> request = ArgumentCaptor.forClass(DeleteObjectRequest.class);
        verify(client).deleteObject(request.capture());
        assertEquals(CONFIG.bucket(), request.getValue().bucket());
        assertEquals("object.bin", request.getValue().key());
    }

    @Test
    void deleteTranslatesSdkFailureToServiceUnavailable() {
        AwsServiceException failure = AwsServiceException.builder().message("throttled").build();
        when(client.deleteObject(any(DeleteObjectRequest.class))).thenThrow(failure);

        BizException thrown = assertThrows(BizException.class,
                () -> storage.delete("s3://canvas-assets/object.bin"));

        assertEquals(CommunalErrorCode.SERVICE_UNAVAILABLE, thrown.errorCode());
        assertSame(failure, thrown.getCause());
    }

    @Test
    void presignReturnsASignedGetUrlWithTheRequestedTtl() throws Exception {
        PresignedGetObjectRequest presigned = mock(PresignedGetObjectRequest.class);
        when(presigned.url()).thenReturn(URI.create("https://canvas-assets.example/object.bin?sig=abc").toURL());
        when(presigner.presignGetObject(any(GetObjectPresignRequest.class))).thenReturn(presigned);

        Optional<String> url = storage.presign("s3://canvas-assets/object.bin", TTL);

        assertEquals(Optional.of("https://canvas-assets.example/object.bin?sig=abc"), url);
        ArgumentCaptor<GetObjectPresignRequest> request = ArgumentCaptor.forClass(GetObjectPresignRequest.class);
        verify(presigner).presignGetObject(request.capture());
        assertEquals(TTL, request.getValue().signatureDuration());
        assertEquals(CONFIG.bucket(), request.getValue().getObjectRequest().bucket());
        assertEquals("object.bin", request.getValue().getObjectRequest().key());
        verifyNoInteractions(client);
    }

    @Test
    void presignRejectsANonPositiveTtl() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> storage.presign("s3://canvas-assets/object.bin", Duration.ZERO)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class,
                        () -> storage.presign("s3://canvas-assets/object.bin", null)).errorCode());
        verifyNoInteractions(presigner);
    }

    @Test
    void presignTranslatesSdkFailureToServiceUnavailable() {
        SdkClientException failure = SdkClientException.create("signing failed");
        when(presigner.presignGetObject(any(GetObjectPresignRequest.class))).thenThrow(failure);

        BizException thrown = assertThrows(BizException.class,
                () -> storage.presign("s3://canvas-assets/object.bin", TTL));

        assertEquals(CommunalErrorCode.SERVICE_UNAVAILABLE, thrown.errorCode());
        assertSame(failure, thrown.getCause());
    }

    @Test
    void getRejectsForeignBucket() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.get("s3://other-bucket/object.bin")).errorCode());
        verifyNoInteractions(client);
    }

    @Test
    void getRejectsNonS3Scheme() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.get("https://canvas-assets/object.bin")).errorCode());
        verifyNoInteractions(client);
    }

    @Test
    void getRejectsMalformedOrKeylessUri() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.get("not a valid uri")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.get("s3://canvas-assets")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.get("s3://canvas-assets/")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.get(" ")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.get(null)).errorCode());
        verifyNoInteractions(client);
    }

    @Test
    void putTranslatesSdkFailureToServiceUnavailable() {
        SdkClientException failure = SdkClientException.create("endpoint unreachable");
        when(client.putObject(any(PutObjectRequest.class), any(RequestBody.class))).thenThrow(failure);

        BizException thrown = assertThrows(BizException.class, () -> storage.put(new byte[]{1}, "image/png"));

        assertEquals(CommunalErrorCode.SERVICE_UNAVAILABLE, thrown.errorCode());
        assertSame(failure, thrown.getCause());
    }

    @Test
    void getTranslatesSdkFailureToServiceUnavailable() {
        AwsServiceException failure = AwsServiceException.builder().message("throttled").build();
        when(client.getObjectAsBytes(any(GetObjectRequest.class))).thenThrow(failure);

        BizException thrown = assertThrows(BizException.class,
                () -> storage.get("s3://canvas-assets/object.bin"));

        assertEquals(CommunalErrorCode.SERVICE_UNAVAILABLE, thrown.errorCode());
        assertSame(failure, thrown.getCause());
    }

    @Test
    void getRangeTranslatesSdkFailureToServiceUnavailable() {
        AwsServiceException failure = AwsServiceException.builder().message("throttled").build();
        when(client.getObjectAsBytes(any(GetObjectRequest.class))).thenThrow(failure);

        BizException thrown = assertThrows(BizException.class,
                () -> storage.getRange("s3://canvas-assets/object.bin", 0, 1));

        assertEquals(CommunalErrorCode.SERVICE_UNAVAILABLE, thrown.errorCode());
        assertSame(failure, thrown.getCause());
        assertFalse(thrown.getMessage().isBlank());
    }

    @Test
    void putRejectsMissingContentOrMediaType() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.put(null, "image/png")).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> storage.put(new byte[]{1}, " ")).errorCode());
        verifyNoInteractions(client);
    }
}
