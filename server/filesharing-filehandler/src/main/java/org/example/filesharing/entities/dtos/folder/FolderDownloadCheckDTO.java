package org.example.filesharing.entities.dtos.folder;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Ket qua kiem tra truoc khi tai zip: so file/byte se tai va so muc bi bo qua. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FolderDownloadCheckDTO {
    private String rootName;
    private int fileCount;
    private long totalBytes;
    private int skippedCount;
    // danh sach xem truoc theo thu tu ghi vao zip, gom ca folder khoa (khong nam trong zip)
    private List<Entry> entries;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Entry {
        private String path;
        private boolean directory;
        private boolean locked;
        // null voi thu muc
        private Long size;
    }
}
