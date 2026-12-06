package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
import com.file.service.filesharing.core.setting.RuntimeSettings;
import com.file.service.filesharing.core.setting.SettingKey;
import lombok.extern.slf4j.Slf4j;
import org.example.filesharing.services.StorageService;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.AbortMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CompleteMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.CompletedMultipartUpload;
import software.amazon.awssdk.services.s3.model.CompletedPart;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadRequest;
import software.amazon.awssdk.services.s3.model.CreateMultipartUploadResponse;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.ListMultipartUploadsRequest;
import software.amazon.awssdk.services.s3.model.ListMultipartUploadsResponse;
import software.amazon.awssdk.services.s3.model.ListPartsRequest;
import software.amazon.awssdk.services.s3.model.ListPartsResponse;
import software.amazon.awssdk.services.s3.model.MultipartUpload;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.Part;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.UploadPartRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
public class S3StorageServiceImpl implements StorageService {

    private static final String NO_SUCH_UPLOAD_ERROR_CODE = "NoSuchUpload";

    private final S3Client s3Client;
    private final S3Client downloadS3Client;
    private final S3Presigner uploadPresigner;
    private final S3Presigner downloadPresigner;

    @Value("${minio.buckets.files}")
    private String bucketName;

    private final RuntimeSettings settings;

    public S3StorageServiceImpl(S3Client s3Client,
                                 @Qualifier("downloadS3Client") S3Client downloadS3Client,
                                 @Qualifier("uploadPresigner") S3Presigner uploadPresigner,
                                 @Qualifier("downloadPresigner") S3Presigner downloadPresigner,
                                 RuntimeSettings settings) {
        this.settings = settings;
        this.s3Client = s3Client;
        this.downloadS3Client = downloadS3Client;
        this.uploadPresigner = uploadPresigner;
        this.downloadPresigner = downloadPresigner;
    }

    @Override
    public String createMultipartUpload(String objectName) {
        try {
            CreateMultipartUploadResponse response = s3Client.createMultipartUpload(
                    CreateMultipartUploadRequest.builder()
                            .bucket(bucketName)
                            .key(objectName)
                            .build());
            return response.uploadId();
        } catch (SdkException e) {
            log.error("Failed to create multipart upload for object: {}", objectName, e);
            throw new FileBusinessException(ErrorCode.FILE_ERROR, "Failed to initiate multipart upload");
        }
    }

    @Override
    public String presignUploadPart(String objectName, String uploadId, int partNumber) {
        try {
            if (uploadId == null || uploadId.isBlank()) {
                PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                        .bucket(bucketName)
                        .key(objectName)
                        .build();
                var presigned = uploadPresigner.presignPutObject(b -> b
                        .signatureDuration(settings.duration(SettingKey.UPLOAD_PART_URL_TTL))
                        .putObjectRequest(putObjectRequest));
                return presigned.url().toString();
            }

            UploadPartRequest uploadPartRequest = UploadPartRequest.builder()
                    .bucket(bucketName)
                    .key(objectName)
                    .uploadId(uploadId)
                    .partNumber(partNumber)
                    .build();
            var presigned = uploadPresigner.presignUploadPart(b -> b
                    .signatureDuration(settings.duration(SettingKey.UPLOAD_PART_URL_TTL))
                    .uploadPartRequest(uploadPartRequest));
            return presigned.url().toString();
        } catch (SdkException e) {
            log.error("Failed to presign part {} for object: {}", partNumber, objectName, e);
            throw new FileBusinessException(ErrorCode.FILE_ERROR, "Failed to presign part url");
        }
    }

    @Override
    public List<PartSummary> listParts(String objectName, String uploadId) {
        try {
            List<PartSummary> result = new ArrayList<>();
            Integer partNumberMarker = null;
            boolean truncated = true;

            while (truncated) {
                ListPartsRequest request = ListPartsRequest.builder()
                        .bucket(bucketName)
                        .key(objectName)
                        .uploadId(uploadId)
                        .partNumberMarker(partNumberMarker)
                        .build();
                ListPartsResponse response = s3Client.listParts(request);
                for (Part part : response.parts()) {
                    result.add(new PartSummary(part.partNumber(), part.size(), stripQuotes(part.eTag())));
                }
                truncated = Boolean.TRUE.equals(response.isTruncated());
                partNumberMarker = response.nextPartNumberMarker();
                if (partNumberMarker == null) {
                    truncated = false;
                }
            }
            return result;
        } catch (S3Exception e) {
            if (isNoSuchUpload(e)) {
                return List.of();
            }
            log.error("Failed to list parts for object: {}", objectName, e);
            throw new FileBusinessException(ErrorCode.FILE_ERROR, "Failed to list uploaded parts");
        } catch (SdkException e) {
            log.error("Failed to list parts for object: {}", objectName, e);
            throw new FileBusinessException(ErrorCode.FILE_ERROR, "Failed to list uploaded parts");
        }
    }

    @Override
    public String completeMultipartUpload(String objectName, String uploadId, List<CompletedPartSpec> parts) {
        try {
            List<CompletedPart> completedParts = parts.stream()
                    .map(p -> CompletedPart.builder().partNumber(p.partNumber()).eTag(p.etag()).build())
                    .toList();

            CompleteMultipartUploadResponse response = s3Client.completeMultipartUpload(
                    CompleteMultipartUploadRequest.builder()
                            .bucket(bucketName)
                            .key(objectName)
                            .uploadId(uploadId)
                            .multipartUpload(CompletedMultipartUpload.builder().parts(completedParts).build())
                            .build());
            return stripQuotes(response.eTag());
        } catch (SdkException e) {
            log.error("Failed to complete multipart upload for object: {}", objectName, e);
            throw new FileBusinessException(ErrorCode.FILE_ERROR, "Failed to complete multipart upload");
        }
    }

    @Override
    public void abortMultipartUpload(String objectName, String uploadId) {
        try {
            s3Client.abortMultipartUpload(AbortMultipartUploadRequest.builder()
                    .bucket(bucketName)
                    .key(objectName)
                    .uploadId(uploadId)
                    .build());
        } catch (S3Exception e) {
            if (!isNoSuchUpload(e)) {
                log.error("Failed to abort multipart upload for object: {}", objectName, e);
                throw new FileBusinessException(ErrorCode.FILE_ERROR, "Failed to abort multipart upload");
            }
        } catch (SdkException e) {
            log.error("Failed to abort multipart upload for object: {}", objectName, e);
            throw new FileBusinessException(ErrorCode.FILE_ERROR, "Failed to abort multipart upload");
        }
    }

    @Override
    public HeadObjectResult headObject(String objectName) {
        try {
            HeadObjectResponse response = s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(bucketName)
                    .key(objectName)
                    .build());
            return new HeadObjectResult(response.contentLength(), stripQuotes(response.eTag()), response.contentType());
        } catch (NoSuchKeyException e) {
            throw new FileBusinessException(ErrorCode.FILE_ERROR, "Object not found after commit");
        } catch (SdkException e) {
            log.error("Failed to head object: {}", objectName, e);
            throw new FileBusinessException(ErrorCode.FILE_ERROR, "Failed to read object metadata");
        }
    }

    @Override
    public InputStream openObject(String objectName) {
        try {
            ResponseInputStream<GetObjectResponse> object = downloadS3Client.getObject(GetObjectRequest.builder()
                    .bucket(bucketName)
                    .key(objectName)
                    .build());
            return abortIfClosedEarly(object);
        } catch (NoSuchKeyException e) {
            throw new FileBusinessException(ErrorCode.FILE_NOT_FOUND, "Object not found");
        } catch (SdkException e) {
            log.error("Failed to open object: {}", objectName, e);
            throw new FileBusinessException(ErrorCode.FILE_READ_ERROR, "Failed to open object");
        }
    }

    // close() cua SDK doc xa phan con lai de tai dung ket noi; client tai zip ngat giua chung thi
    // phai abort, neu khong se doc het object (co the hang GB) moi tra luong
    private static InputStream abortIfClosedEarly(ResponseInputStream<GetObjectResponse> object) {
        return new FilterInputStream(object) {
            private boolean eof;

            @Override
            public int read() throws IOException {
                int b = super.read();
                eof |= b < 0;
                return b;
            }

            @Override
            public int read(byte[] b, int off, int len) throws IOException {
                int n = super.read(b, off, len);
                eof |= n < 0;
                return n;
            }

            @Override
            public void close() throws IOException {
                if (!eof) {
                    object.abort();
                }
                super.close();
            }
        };
    }

    @Override
    public String presignGetObject(String objectName, String downloadFileName, long fileSize) {
        try {
            long ttlSeconds = Math.max(settings.duration(SettingKey.DOWNLOAD_URL_TTL_MIN).toSeconds(),
                    Math.min(settings.duration(SettingKey.DOWNLOAD_URL_TTL_MAX).toSeconds(), fileSize / 1_000_000L));

            GetObjectRequest.Builder getObjectRequestBuilder = GetObjectRequest.builder()
                    .bucket(bucketName)
                    .key(objectName);
            if (downloadFileName != null && !downloadFileName.isBlank()) {
                getObjectRequestBuilder.responseContentDisposition("attachment; filename=\"" + downloadFileName + "\"");
            }
            GetObjectRequest getObjectRequest = getObjectRequestBuilder.build();

            var presigned = downloadPresigner.presignGetObject(b -> b
                    .signatureDuration(Duration.ofSeconds(ttlSeconds))
                    .getObjectRequest(getObjectRequest));
            return presigned.url().toString();
        } catch (SdkException e) {
            log.error("Failed to presign download url for object: {}", objectName, e);
            throw new FileBusinessException(ErrorCode.FILE_ERROR, "Failed to presign download url");
        }
    }

    @Override
    public List<MultipartUploadSummary> listMultipartUploads() {
        try {
            List<MultipartUploadSummary> result = new ArrayList<>();
            String keyMarker = null;
            String uploadIdMarker = null;
            boolean truncated = true;

            while (truncated) {
                ListMultipartUploadsRequest request = ListMultipartUploadsRequest.builder()
                        .bucket(bucketName)
                        .keyMarker(keyMarker)
                        .uploadIdMarker(uploadIdMarker)
                        .build();
                ListMultipartUploadsResponse response = s3Client.listMultipartUploads(request);
                for (MultipartUpload upload : response.uploads()) {
                    result.add(new MultipartUploadSummary(upload.key(), upload.uploadId(), upload.initiated()));
                }
                truncated = Boolean.TRUE.equals(response.isTruncated());
                keyMarker = response.nextKeyMarker();
                uploadIdMarker = response.nextUploadIdMarker();
                if (keyMarker == null && uploadIdMarker == null) {
                    truncated = false;
                }
            }
            return result;
        } catch (SdkException e) {
            log.error("Failed to list multipart uploads on bucket: {}", bucketName, e);
            throw new FileBusinessException(ErrorCode.FILE_ERROR, "Failed to list multipart uploads");
        }
    }

    private boolean isNoSuchUpload(S3Exception e) {
        return e.awsErrorDetails() != null && NO_SUCH_UPLOAD_ERROR_CODE.equals(e.awsErrorDetails().errorCode());
    }

    private String stripQuotes(String etag) {
        return etag == null ? null : etag.replace("\"", "");
    }
}
