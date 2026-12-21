package org.example.filesharing.entities.dtos.folder;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Cac muc duoc chon de tai thanh mot zip, tong so id tu 1 den 100. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SelectionDownloadRequestDTO {
    private String projectId;
    private List<String> assetIds;
    private List<String> folderIds;
}
