package org.example.filesharing.entities.dtos.folder;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Goc tai zip: folderId rong = ca project. */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FolderDownloadRequestDTO {
    private String projectId;
    private String folderId;
}
