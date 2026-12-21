package org.example.filesharing.services.impl;

import io.minio.ListObjectsArgs;
import io.minio.MinioClient;
import io.minio.RemoveObjectArgs;
import io.minio.Result;
import io.minio.messages.Item;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Noi duy nhat biet mot objectName nam o nhung dau trong MinIO. */
@Slf4j
@Component
public class StorageObjectCleaner {

    public record Key(String bucket, String name) {
    }

    private final MinioClient minio;
    private final String filesBucket;
    private final String thumbnailBucket;
    private final String previewBucket;
    private final String hlsBucket;

    public StorageObjectCleaner(MinioClient minio,
                                @Value("${minio.buckets.files}") String filesBucket,
                                @Value("${minio.buckets.thumbnails}") String thumbnailBucket,
                                @Value("${minio.buckets.image-preview}") String previewBucket,
                                @Value("${minio.buckets.hls}") String hlsBucket) {
        this.minio = minio;
        this.filesBucket = filesBucket;
        this.thumbnailBucket = thumbnailBucket;
        this.previewBucket = previewBucket;
        this.hlsBucket = hlsBucket;
    }

    public List<Key> keysOf(String objectName) throws Exception {
        List<Key> keys = new ArrayList<>();
        keys.add(new Key(filesBucket, objectName));
        keys.add(new Key(thumbnailBucket, objectName));
        keys.add(new Key(previewBucket, objectName));
        keys.add(new Key(previewBucket, objectName + ".exif.json"));
        for (Result<Item> r : minio.listObjects(ListObjectsArgs.builder()
                .bucket(hlsBucket).prefix(objectName + "/").recursive(true).build())) {
            keys.add(new Key(hlsBucket, r.get().objectName()));
        }
        return keys;
    }

    /** false khi xoa loi, da log. */
    public boolean remove(Key key) {
        try {
            minio.removeObject(RemoveObjectArgs.builder().bucket(key.bucket()).object(key.name()).build());
            return true;
        } catch (Exception e) {
            log.warn("Remove object failed: bucket={}, object={}: {}", key.bucket(), key.name(), e.getMessage());
            return false;
        }
    }
}
