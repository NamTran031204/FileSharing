package org.example.filesharing.utils.download;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** U1, U2: lam sach ten entry va chong trung ten trong cung thu muc. */
class ZipEntryNamesTest {

    @Test
    void sanitizeBoKyTuCamVaDoanNguyHiem() {
        assertEquals("abc.jpg", ZipEntryNames.sanitize("ab:c?.jpg"));
        assertEquals("abc", ZipEntryNames.sanitize("a/b\\c"));
        assertEquals("ab", ZipEntryNames.sanitize("a\u0001b\u007f"));
        assertEquals("_", ZipEntryNames.sanitize(".."));
        assertEquals("_", ZipEntryNames.sanitize("."));
        assertEquals("_", ZipEntryNames.sanitize(""));
        assertEquals("_", ZipEntryNames.sanitize(null));
        assertEquals("x", ZipEntryNames.sanitize("x. "));
        assertEquals("_", ZipEntryNames.sanitize("<>|*"));
    }

    @Test
    void sanitizeGiuNguyenTiengViet() {
        assertEquals("Ảnh cưới.jpg", ZipEntryNames.sanitize("Ảnh cưới.jpg"));
    }

    @Test
    void claimChongTrungKhongPhanBietHoaThuong() {
        ZipEntryNames names = new ZipEntryNames();
        assertEquals("a.jpg", names.claim("R/", "a.jpg"));
        assertEquals("A (2).JPG", names.claim("R/", "A.JPG"));
        assertEquals("a (3).jpg", names.claim("R/", "a.jpg"));
        // thu muc khac khong dung chung ten
        assertEquals("a.jpg", names.claim("R/B/", "a.jpg"));
    }

    @Test
    void claimFileVaFolderDungChungKhongGianTen() {
        ZipEntryNames names = new ZipEntryNames();
        assertEquals("B", names.claim("R/", "B"));
        assertEquals("b (2)", names.claim("R/", "b"));
    }

    @Test
    void tenKhongConGiuChoChoFileGhiChu() {
        ZipEntryNames names = new ZipEntryNames();
        assertEquals("_KHONG_TAI_DUOC.txt", names.claim("R/", "_KHONG_TAI_DUOC.txt"));
    }

    @Test
    void claimLamSachTruocKhiSoTrung() {
        ZipEntryNames names = new ZipEntryNames();
        assertEquals("xy.jpg", names.claim("R/", "x:y?.jpg"));
        assertEquals("xy (2).jpg", names.claim("R/", "xy.jpg"));
    }
}
