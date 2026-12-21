package org.example.filesharing.entities.models;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/** Object khong con metadata nao tham chieu, cho StorageGcJob xoa sau thoi gian cho. */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "storage_gc")
public class StorageGcEntity {
    @Id
    private String objectName;
    private Instant markedAt;
}
