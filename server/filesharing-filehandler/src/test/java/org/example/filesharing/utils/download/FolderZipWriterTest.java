package org.example.filesharing.utils.download;

import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
import org.example.filesharing.utils.download.FolderZipPlan.FileEntry;
import org.example.filesharing.utils.download.FolderZipPlan.Reason;
import org.example.filesharing.utils.download.FolderZipPlan.Skipped;
import org.example.filesharing.utils.download.FolderZipWriter.Outcome;
import org.example.filesharing.utils.download.FolderZipWriter.Result;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.*;

/** U9-U13: ghi ZIP stream theo ke hoach va 3 nhanh loi. */
class FolderZipWriterTest {

    private static final byte[] A = "noi dung a".getBytes(StandardCharsets.UTF_8);
    private static final byte[] B = new byte[200_000];

    static {
        for (int i = 0; i < B.length; i++) {
            B[i] = (byte) (i * 31);
        }
    }

    private static FolderZipPlan plan(List<Skipped> skipped) {
        return new FolderZipPlan("R", List.of("R/", "R/Empty/"), List.of("R/Locked/"),
                List.of(new FileEntry("R/a.txt", "obj-a", A.length), new FileEntry("R/Ảnh/b.bin", "obj-b", B.length)),
                skipped);
    }

    private static Function<String, InputStream> opener(Map<String, byte[]> data) {
        return name -> {
            byte[] bytes = data.get(name);
            if (bytes == null) {
                throw new FileBusinessException(ErrorCode.FILE_NOT_FOUND);
            }
            return new ByteArrayInputStream(bytes);
        };
    }

    private static Map<String, byte[]> unzip(byte[] zip) throws IOException {
        Map<String, byte[]> out = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip), StandardCharsets.UTF_8)) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) {
                out.put(e.getName(), in.readAllBytes());
            }
        }
        return out;
    }

    private static boolean hasEndOfCentralDirectory(byte[] bytes) {
        for (int i = 0; i + 3 < bytes.length; i++) {
            if (bytes[i] == 'P' && bytes[i + 1] == 'K' && bytes[i + 2] == 5 && bytes[i + 3] == 6) {
                return true;
            }
        }
        return false;
    }

    // ---------- U9, U10 ----------

    @Test
    void ghiDuEntryVaThuMucRongKhongCoFileGhiChuVaFolderKhoa() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Result r = FolderZipWriter.write(plan(List.of()), opener(Map.of("obj-a", A, "obj-b", B)), out);

        assertEquals(Outcome.COMPLETED, r.outcome());
        assertTrue(r.skippedAtOpen().isEmpty());
        assertEquals(out.size(), r.bytesWritten());
        assertTrue(hasEndOfCentralDirectory(out.toByteArray()));

        Map<String, byte[]> entries = unzip(out.toByteArray());
        assertEquals(List.of("R/", "R/Empty/", "R/a.txt", "R/Ảnh/b.bin"), new ArrayList<>(entries.keySet()));
        assertArrayEquals(A, entries.get("R/a.txt"));
        assertArrayEquals(B, entries.get("R/Ảnh/b.bin"));
        assertFalse(entries.containsKey("R/_KHONG_TAI_DUOC.txt"));
    }

    // ---------- U11 ----------

    @Test
    void moObjectLoiThiBoFileKhongCoFileGhiChu() throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Skipped locked = new Skipped("R/Locked", Reason.NO_DOWNLOAD_PERMISSION);
        Result r = FolderZipWriter.write(plan(List.of(locked)), opener(Map.of("obj-a", A)), out);

        assertEquals(Outcome.COMPLETED, r.outcome());
        assertEquals(List.of(new Skipped("R/Ảnh/b.bin", Reason.STORAGE_READ_FAILED)), r.skippedAtOpen());

        Map<String, byte[]> entries = unzip(out.toByteArray());
        assertFalse(entries.containsKey("R/Ảnh/b.bin"));
        assertEquals(List.of("R/", "R/Empty/", "R/a.txt"), new ArrayList<>(entries.keySet()));
    }

    // ---------- U12 ----------

    @Test
    void docLoiGiuaFileThiNemLoiVaKhongDongZip() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Function<String, InputStream> broken = name -> new InputStream() {
            private int n;

            @Override
            public int read() throws IOException {
                if (n++ < 5) {
                    return 'x';
                }
                throw new IOException("mat ket noi MinIO");
            }
        };

        FileBusinessException e = assertThrows(FileBusinessException.class,
                () -> FolderZipWriter.write(plan(List.of()), broken, out));
        assertEquals(ErrorCode.FILE_READ_ERROR, e.getErrorCode());
        assertFalse(hasEndOfCentralDirectory(out.toByteArray()));
    }

    // ---------- U13 ----------

    @Test
    void clientNgatThiTraCancelledKhongNemLoi() {
        OutputStream closed = new OutputStream() {
            private int n;

            @Override
            public void write(int b) throws IOException {
                write(new byte[]{(byte) b}, 0, 1);
            }

            @Override
            public void write(byte[] b, int off, int len) throws IOException {
                n += len;
                if (n > 100) {
                    throw new IOException("client ngat ket noi");
                }
            }
        };

        Result r = FolderZipWriter.write(plan(List.of()), opener(Map.of("obj-a", A, "obj-b", B)), closed);
        assertEquals(Outcome.CANCELLED, r.outcome());
    }
}
