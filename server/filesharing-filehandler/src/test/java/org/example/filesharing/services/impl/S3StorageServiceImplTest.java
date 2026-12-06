package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.setting.RuntimeSettings;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.http.Abortable;
import software.amazon.awssdk.http.AbortableInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** openObject: dong truoc EOF phai abort ket noi (khong xa phan con lai cua object), doc het thi khong abort. */
class S3StorageServiceImplTest {

    private S3Client downloadClient;
    private Abortable abortable;
    private S3StorageServiceImpl service;

    @BeforeEach
    void setUp() {
        downloadClient = mock(S3Client.class);
        abortable = mock(Abortable.class);
        service = new S3StorageServiceImpl(mock(S3Client.class), downloadClient, mock(S3Presigner.class),
                mock(S3Presigner.class), mock(RuntimeSettings.class));
        ReflectionTestUtils.setField(service, "bucketName", "file-sharing");
        when(downloadClient.getObject(any(GetObjectRequest.class))).thenAnswer(inv -> new ResponseInputStream<>(
                GetObjectResponse.builder().build(),
                AbortableInputStream.create(new ByteArrayInputStream(new byte[100_000]), abortable)));
    }

    @Test
    void dongTruocEofThiAbort() throws Exception {
        InputStream in = service.openObject("obj");
        assertEquals(1000, in.read(new byte[1000]));
        in.close();
        verify(abortable).abort();
    }

    @Test
    void docHetRoiDongThiKhongAbort() throws Exception {
        InputStream in = service.openObject("obj");
        in.readAllBytes();
        in.close();
        verify(abortable, never()).abort();
    }
}
