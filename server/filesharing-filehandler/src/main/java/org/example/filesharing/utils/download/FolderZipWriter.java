package org.example.filesharing.utils.download;

import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
import lombok.extern.slf4j.Slf4j;
import org.example.filesharing.utils.download.FolderZipPlan.FileEntry;
import org.example.filesharing.utils.download.FolderZipPlan.Reason;
import org.example.filesharing.utils.download.FolderZipPlan.Skipped;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Ghi ZIP stream theo ke hoach: khong nen (media da nen san), ZIP64 tu bat khi can, ten UTF-8.
 * Loi doc giua file thi nem loi va khong dong zip de client nhan ban tai hong thay vi zip thieu du lieu.
 */
@Slf4j
public final class FolderZipWriter {

    private static final int BUFFER = 64 * 1024;

    public enum Outcome { COMPLETED, CANCELLED }

    public record Result(Outcome outcome, long bytesWritten, List<Skipped> skippedAtOpen) {
    }

    private FolderZipWriter() {
    }

    public static Result write(FolderZipPlan plan, Function<String, InputStream> opener, OutputStream out) {
        CountingOutputStream counting = new CountingOutputStream(out);
        ZipOutputStream zip = new ZipOutputStream(counting, StandardCharsets.UTF_8);
        zip.setMethod(ZipOutputStream.DEFLATED);
        zip.setLevel(Deflater.NO_COMPRESSION);
        List<Skipped> skippedAtOpen = new ArrayList<>();
        try {
            for (String dir : plan.directories()) {
                zip.putNextEntry(new ZipEntry(dir));
                zip.closeEntry();
            }
            byte[] buf = new byte[BUFFER];
            for (FileEntry file : plan.files()) {
                InputStream in;
                try {
                    in = opener.apply(file.objectName());
                } catch (RuntimeException e) {
                    log.warn("[folder-zip] bo file khong mo duoc objectName={} loi={}", file.objectName(),
                            e.getClass().getSimpleName());
                    skippedAtOpen.add(new Skipped(file.path(), Reason.STORAGE_READ_FAILED));
                    continue;
                }
                try (in) {
                    zip.putNextEntry(new ZipEntry(file.path()));
                    copy(in, zip, buf, file);
                    zip.closeEntry();
                }
            }
            zip.finish();
            return new Result(Outcome.COMPLETED, counting.count, skippedAtOpen);
        } catch (IOException e) {
            if (counting.failed) {
                return new Result(Outcome.CANCELLED, counting.count, skippedAtOpen);
            }
            throw new FileBusinessException(ErrorCode.FILE_READ_ERROR, "Failed to read stored file");
        }
    }

    // loi doc input nem FILE_READ_ERROR ngay, loi ghi output de nguyen IOException cho nhanh CANCELLED
    private static void copy(InputStream in, OutputStream zip, byte[] buf, FileEntry file) throws IOException {
        while (true) {
            int n;
            try {
                n = in.read(buf);
            } catch (IOException e) {
                log.error("[folder-zip] loi doc giua file objectName={} loi={}", file.objectName(), e.getMessage());
                throw new FileBusinessException(ErrorCode.FILE_READ_ERROR, "Failed to read stored file");
            }
            if (n < 0) {
                return;
            }
            zip.write(buf, 0, n);
        }
    }

    // dem byte da gui va danh dau loi ghi ra client de phan biet voi loi doc MinIO
    private static final class CountingOutputStream extends FilterOutputStream {
        private long count;
        private boolean failed;

        private CountingOutputStream(OutputStream out) {
            super(out);
        }

        @Override
        public void write(int b) throws IOException {
            try {
                out.write(b);
                count++;
            } catch (IOException e) {
                failed = true;
                throw e;
            }
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            try {
                out.write(b, off, len);
                count += len;
            } catch (IOException e) {
                failed = true;
                throw e;
            }
        }

        @Override
        public void flush() throws IOException {
            try {
                out.flush();
            } catch (IOException e) {
                failed = true;
                throw e;
            }
        }
    }
}
