package org.example.filesharing.utils;

import com.file.service.filesharing.core.enums.ProcessingStatus;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;

import java.util.Collection;

/** Dieu kien tim item trung ten: chi tinh item dang hoat dong va khong nam trong thung rac. */
public final class LiveItems {

    private LiveItems() {
    }

    public static Query assetNamed(String projectId, String folderId, String assetName) {
        return Query.query(live(Criteria.where("projectId").is(projectId)
                .and("folderId").is(folderId)
                .and("assetName").is(assetName)));
    }

    public static Query folderNamed(String projectId, String parentFolderId, String folderName) {
        return Query.query(live(Criteria.where("projectId").is(projectId)
                .and("parentFolderId").is(parentFolderId)
                .and("folderName").is(folderName)));
    }

    /** Version dang hoat dong con cho hoac dang xu ly: asset do chua duoc move, copy. */
    public static Query processingVersions(Collection<String> assetIds) {
        return Query.query(live(Criteria.where("assetId").in(assetIds)
                .and("processingStatus").in(ProcessingStatus.PENDING, ProcessingStatus.PROCESSING)));
    }

    private static Criteria live(Criteria criteria) {
        return criteria.and("isActive").ne(false).and("isTrash").ne(true);
    }
}
