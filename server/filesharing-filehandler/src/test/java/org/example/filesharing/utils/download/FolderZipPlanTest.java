package org.example.filesharing.utils.download;

import com.file.service.filesharing.core.entity.models.AssetEntity;
import com.file.service.filesharing.core.entity.models.FolderEntity;
import com.file.service.filesharing.core.entity.models.MetadataEntity;
import com.file.service.filesharing.core.entity.models.ProjectEntity;
import com.file.service.filesharing.core.entity.models.access.AccessGrant;
import com.file.service.filesharing.core.entity.models.access.AccessSettings;
import com.file.service.filesharing.core.entity.models.project.ProjectCollaborator;
import com.file.service.filesharing.core.enums.ProjectStatus;
import com.file.service.filesharing.core.enums.access.AccessRole;
import org.example.filesharing.utils.download.FolderZipPlan.Reason;
import org.example.filesharing.utils.download.FolderZipPlan.Skipped;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** U3-U8: gom cay theo parentFolderId va quyen DOWNLOAD tung folder con. */
class FolderZipPlanTest {

    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");
    private static final String OWNER = "u-owner";
    private static final String VIEWER = "u-viewer";
    private static final String EDITOR = "u-editor";
    private static final String P = "p1";

    // ---------- tai nhieu muc da chon ----------

    @Test
    void chonFolderChaVaConCungFileBenTrongKhongGhiTrung() {
        Tree t = new Tree();
        FolderZipPlan plan = FolderZipPlan.buildSelection(project(), "Du an",
                List.of(List.of(t.r, t.b), List.of(t.r)), t.assets, t.folders, t.assets, t.versions, OWNER, NOW);

        assertEquals(List.of("Du an/", "Du an/R/", "Du an/R/B/", "Du an/R/B/C/", "Du an/R/Empty/"), plan.directories());
        assertEquals(3, plan.fileCount());
    }

    @Test
    void fileChonLeNamOGocZipVaTrungTenDuocDanhSo() {
        Tree t = new Tree();
        AssetEntity x = asset("x1", "x", null);
        AssetEntity y = asset("y1", "y", t.c);
        t.versions.put("x1", version("x1", "same.jpg", null, 1));
        t.versions.put("y1", version("y1", "same.jpg", null, 2));

        FolderZipPlan plan = FolderZipPlan.buildSelection(project(), "Du an", List.of(), List.of(x, y), t.folders,
                List.of(), t.versions, OWNER, NOW);

        assertEquals(List.of("Du an/"), plan.directories());
        assertEquals(2, plan.files().stream().map(FolderZipPlan.FileEntry::path).distinct().count());
        assertTrue(plan.files().stream().allMatch(f -> f.path().startsWith("Du an/same")));
    }

    // ---------- du lieu ----------

    private static ProjectEntity project(ProjectCollaborator... members) {
        return ProjectEntity.builder()
                .projectId(P).projectName("Du an").ownerId(OWNER).status(ProjectStatus.ACTIVE)
                .collaborators(new ArrayList<>(Arrays.asList(members)))
                .settings(AccessSettings.builder().viewersCanDownload(true).build())
                .build();
    }

    private static FolderEntity folder(String id, String name, FolderEntity parent, AccessGrant... grants) {
        FolderEntity f = FolderEntity.builder()
                .folderId(id).projectId(P).folderName(name)
                .parentFolderId(parent == null ? null : parent.getFolderId())
                .grants(new ArrayList<>(Arrays.asList(grants)))
                .build();
        f.setIsTrash(false);
        f.setIsActive(true);
        return f;
    }

    private static AccessGrant grant(String userId, AccessRole role) {
        return AccessGrant.builder().userId(userId).role(role).viaLink(false).build();
    }

    private static AssetEntity asset(String id, String name, FolderEntity folder) {
        return AssetEntity.builder().assetId(id).assetName(name).projectId(P)
                .folderId(folder == null ? null : folder.getFolderId()).build();
    }

    private static MetadataEntity version(String assetId, String fileName, String downloadFileName, long size) {
        return MetadataEntity.builder().assetId(assetId).objectName("obj-" + assetId)
                .fileName(fileName).downloadFileName(downloadFileName).fileSize(size).versionNumber(1).build();
    }

    /** Cay: R -> B -> C, R -> Empty; moi folder co 1 asset tru Empty. */
    private static final class Tree {
        final FolderEntity r = folder("r", "R", null, grant(VIEWER, AccessRole.VIEWER));
        final FolderEntity b = folder("b", "B", r);
        final FolderEntity c = folder("c", "C", b);
        final FolderEntity empty = folder("e", "Empty", r);
        final List<FolderEntity> folders = List.of(r, b, c, empty);
        final List<AssetEntity> assets = new ArrayList<>(List.of(
                asset("a1", "a1", r), asset("b1", "b1", b), asset("c1", "c1", c)));
        final Map<String, MetadataEntity> versions = new HashMap<>(Map.of(
                "a1", version("a1", "a1.jpg", null, 10),
                "b1", version("b1", "b1.png", null, 20),
                "c1", version("c1", "c1.jpg", null, 30)));

        FolderZipPlan build(ProjectEntity project, String userId) {
            return FolderZipPlan.build(project, List.of(r), "R", folders, assets, versions, userId, NOW);
        }
    }

    private static List<String> paths(FolderZipPlan plan) {
        return plan.files().stream().map(FolderZipPlan.FileEntry::path).toList();
    }

    // ---------- U3 ----------

    @Test
    void cayBaCapGomDuThuMucKeCaFolderRong() {
        Tree t = new Tree();
        FolderZipPlan plan = t.build(project(), OWNER);

        assertEquals("R", plan.rootName());
        assertEquals(Set.of("R/", "R/B/", "R/B/C/", "R/Empty/"), Set.copyOf(plan.directories()));
        assertEquals(Set.of("R/a1.jpg", "R/B/b1.png", "R/B/C/c1.jpg"), Set.copyOf(paths(plan)));
        assertEquals(3, plan.fileCount());
        assertEquals(60, plan.totalBytes());
        assertTrue(plan.skipped().isEmpty());
        plan.files().forEach(f -> assertTrue(f.path().startsWith("R/")));
        FolderZipPlan.FileEntry c1 = plan.files().stream().filter(f -> f.path().endsWith("c1.jpg")).findFirst().orElseThrow();
        assertEquals("obj-c1", c1.objectName());
        assertEquals(30, c1.size());
    }

    // ---------- U4 ----------

    @Test
    void nhanhTrashHoacInactiveBiBoImLang() {
        Tree t = new Tree();
        t.b.setIsTrash(true);
        t.empty.setIsActive(false);
        FolderZipPlan plan = t.build(project(), OWNER);

        assertEquals(List.of("R/"), plan.directories());
        assertEquals(List.of("R/a1.jpg"), paths(plan));
        assertTrue(plan.skipped().isEmpty());
    }

    @Test
    void subtreeFolderIdsLoaiNhanhTrash() {
        Tree t = new Tree();
        t.b.setIsTrash(true);
        assertEquals(Set.of("r", "e"), FolderZipPlan.subtreeFolderIds("r", t.folders));
        assertEquals(Set.of("r", "b", "c", "e"), FolderZipPlan.subtreeFolderIds(null, new Tree().folders));
    }

    // ---------- U5 ----------

    @Test
    void viewerBiChanOFolderConThiBoCaNhanhVaGhiChu() {
        Tree t = new Tree();
        t.b.setSettings(AccessSettings.builder().viewersCanDownload(false).build());
        FolderZipPlan plan = t.build(project(), VIEWER);

        assertEquals(Set.of("R/", "R/Empty/"), Set.copyOf(plan.directories()));
        assertEquals(List.of("R/a1.jpg"), paths(plan));
        assertEquals(List.of(new Skipped("R/B", Reason.NO_DOWNLOAD_PERMISSION)), plan.skipped());
    }

    // ---------- U5b, U5c ----------

    @Test
    void folderBiChanNhungCoViewThiHienDangKhoaKhongCoCon() {
        Tree t = new Tree();
        t.b.setSettings(AccessSettings.builder().viewersCanDownload(false).build());
        FolderZipPlan plan = t.build(project(), VIEWER);

        assertEquals(List.of("R/B/"), plan.lockedDirectories());
        List<FolderZipPlan.Entry> entries = plan.entries();
        FolderZipPlan.Entry locked = entries.stream().filter(e -> e.path().equals("R/B/")).findFirst().orElseThrow();
        assertTrue(locked.locked());
        assertTrue(locked.directory());
        assertTrue(entries.stream().noneMatch(e -> e.path().startsWith("R/B/") && !e.path().equals("R/B/")));
    }

    @Test
    void khongCoViewThiKhongLoTenFolderChiTinhVaoSkipped() {
        Tree t = new Tree();
        FolderZipPlan plan = t.build(project(), "u-stranger");

        assertTrue(plan.lockedDirectories().isEmpty());
        assertEquals(2, plan.skipped().size());
        assertTrue(plan.entries().stream().noneMatch(e -> e.path().equals("R/B/") || e.path().equals("R/Empty/")));
    }

    // ---------- U19 ----------

    @Test
    void entriesTheoThuTuThuMucKhoaRoiFileVaKhopKeHoach() {
        Tree t = new Tree();
        t.empty.setSettings(AccessSettings.builder().viewersCanDownload(false).build());
        FolderZipPlan plan = t.build(project(), VIEWER);

        List<FolderZipPlan.Entry> entries = plan.entries();
        List<String> expected = new ArrayList<>(plan.directories());
        expected.addAll(plan.lockedDirectories());
        expected.addAll(paths(plan));
        assertEquals(expected, entries.stream().map(FolderZipPlan.Entry::path).toList());
        assertEquals(20, entries.stream().filter(e -> e.path().equals("R/B/b1.png")).findFirst().orElseThrow().size());
        assertTrue(entries.stream().filter(FolderZipPlan.Entry::directory).allMatch(e -> e.size() == 0));
        assertEquals(1, entries.stream().filter(FolderZipPlan.Entry::locked).count());
    }

    // ---------- U6 ----------

    @Test
    void editorKhongBiBoNhanhNao() {
        Tree t = new Tree();
        t.b.setSettings(AccessSettings.builder().viewersCanDownload(false).build());
        FolderZipPlan plan = t.build(project(ProjectCollaborator.builder().userId(EDITOR).role(AccessRole.EDITOR).build()),
                EDITOR);

        assertEquals(3, plan.fileCount());
        assertTrue(plan.skipped().isEmpty());
    }

    // ---------- U7 ----------

    @Test
    void assetChuaCoPhienBanHoanTatDuocGhiChu() {
        Tree t = new Tree();
        t.assets.add(asset("p1", "pending.jpg", t.r));
        FolderZipPlan plan = t.build(project(), OWNER);

        assertEquals(List.of(new Skipped("R/pending.jpg", Reason.NO_COMPLETED_VERSION)), plan.skipped());
        assertFalse(paths(plan).contains("R/pending.jpg"));
    }

    // ---------- U8 ----------

    @Test
    void gocProjectGomAssetGocVaChonTenTheoThuTu() {
        Tree t = new Tree();
        t.assets.add(asset("g1", "goc-asset", null));
        t.assets.add(asset("g2", "ten-asset", null));
        t.assets.add(asset("g3", "khac", null));
        t.versions.put("g1", version("g1", "goc.jpg", "tai-ve.jpg", 1));
        t.versions.put("g2", version("g2", null, " ", 1));
        t.versions.put("g3", version("g3", "file-goc.png", null, 1));

        FolderZipPlan plan = FolderZipPlan.build(project(), List.of(), "Du an", t.folders, t.assets, t.versions,
                OWNER, NOW);

        assertEquals("Du an", plan.rootName());
        assertTrue(plan.directories().contains("Du an/"));
        assertTrue(plan.directories().contains("Du an/R/B/C/"));
        List<String> p = paths(plan);
        assertTrue(p.contains("Du an/tai-ve.jpg"));
        assertTrue(p.contains("Du an/ten-asset"));
        assertTrue(p.contains("Du an/file-goc.png"));
        assertTrue(p.contains("Du an/R/B/C/c1.jpg"));
    }

    @Test
    void tenTrungVaKyTuCamDuocXuLy() {
        Tree t = new Tree();
        t.assets.add(asset("d1", "dup", t.r));
        t.assets.add(asset("d2", "dup", t.r));
        t.versions.put("d1", version("d1", "dup.jpg", null, 1));
        t.versions.put("d2", version("d2", "dup.jpg", null, 1));
        t.versions.put("a1", version("a1", "a1.jpg", "x:y?.jpg", 10));
        FolderZipPlan plan = t.build(project(), OWNER);

        List<String> p = paths(plan);
        assertTrue(p.contains("R/dup.jpg"));
        assertTrue(p.contains("R/dup (2).jpg"));
        assertTrue(p.contains("R/xy.jpg"));
    }
}
