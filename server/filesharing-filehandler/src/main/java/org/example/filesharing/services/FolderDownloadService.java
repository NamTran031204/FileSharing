package org.example.filesharing.services;

import org.example.filesharing.entities.dtos.folder.FolderDownloadCheckDTO;
import org.example.filesharing.entities.dtos.folder.FolderDownloadRequestDTO;
import org.example.filesharing.entities.dtos.folder.SelectionDownloadRequestDTO;
import org.example.filesharing.utils.download.FolderZipPlan;

import java.io.OutputStream;

/** Tai ca folder (hoac project) kem folder con dang zip, filehandler stream truc tiep. */
public interface FolderDownloadService {

    /** Kiem quyen, gom ke hoach va ap tran; khong giu cho, khong ghi audit. */
    FolderDownloadCheckDTO check(FolderDownloadRequestDTO request);

    /** Nhu check, them giu cho dong thoi va ghi audit DOWNLOAD; nguoi goi phai close() de tra cho. */
    Prepared prepare(String projectId, String folderId);

    /** Kiem quyen DOWNLOAD tung muc da chon, mot muc sai thi tu choi ca yeu cau. */
    FolderDownloadCheckDTO checkSelection(SelectionDownloadRequestDTO request);

    /** Nhu checkSelection, them giu cho dong thoi va ghi audit nhu prepare. */
    Prepared prepareSelection(SelectionDownloadRequestDTO request);

    /** Ghi zip ra out; loi doc giua file thi nem FILE_READ_ERROR. */
    void stream(Prepared prepared, OutputStream out);

    /** rootType: FOLDER hoac PROJECT; release tra cho dong thoi, goi nhieu lan chi tra mot lan. */
    record Prepared(FolderZipPlan plan, String rootType, String rootId, Runnable release) implements AutoCloseable {
        @Override
        public void close() {
            release.run();
        }
    }
}
