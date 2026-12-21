package com.file.service.filesharing.core.entity.models;

import com.file.service.filesharing.core.entity.models.annotation.AnnotationBody;
import com.file.service.filesharing.core.entity.models.annotation.AnnotationTimeCode;
import com.file.service.filesharing.core.entity.models.annotation.ShapeInfo;
import com.file.service.filesharing.core.entity.models.base.EntityAuditBase;
import com.file.service.filesharing.core.enums.AnnotationStatus;
import com.file.service.filesharing.core.enums.MediaType;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;


@Document(collection = "annotations")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class AnnotationsEntity extends EntityAuditBase {
    @Id
    private String annotationId;
    private String assetId;
    private Integer versionNumber;

    private AnnotationBody commentBody;
    private String authorId;

    private MediaType mediaType;

    // danh rieng cho video
    private AnnotationTimeCode timeCode;
    private Integer frameNumber;

    private List<ShapeInfo> region;
    // he toa do cua region video: null = pixel man hinh nguoi ve (du lieu cu), FRAME_1920 = khung rong 1920
    private String coordSpace;

    // status
    private AnnotationStatus status;
    private Instant resolvedAt;
    private String resolvedBy;

    private String threadId;
    private String parentCommentId;      // null = root
    private String threadRootId; // = null neu la root

    private Integer replyCount;

    @org.springframework.data.annotation.Transient
    private String authorName;

}