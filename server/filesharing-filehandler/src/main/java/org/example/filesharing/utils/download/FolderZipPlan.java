package org.example.filesharing.utils.download;

import com.file.service.filesharing.core.entity.models.AssetEntity;
import com.file.service.filesharing.core.entity.models.FolderEntity;
import com.file.service.filesharing.core.entity.models.MetadataEntity;
import com.file.service.filesharing.core.entity.models.ProjectEntity;
import com.file.service.filesharing.core.utils.StringUtils;
import org.example.filesharing.utils.access.AccessContext;
import org.example.filesharing.utils.access.AccessResolver;
import org.example.filesharing.utils.access.Action;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Ke hoach zip cua mot lan tai folder/project: thu muc, file va cac muc bi bo.
 * Ham thuan, khong Spring/Mongo: moi du lieu di qua tham so.
 */
public record FolderZipPlan(String rootName, List<String> directories, List<String> lockedDirectories,
                            List<FileEntry> files, List<Skipped> skipped) {

    // khoa cua asset/folder nam o goc project
    private static final String ROOT_KEY = "";

    public record FileEntry(String path, String objectName, long size) {
    }

    public record Skipped(String path, Reason reason) {
    }

    /** Muc xem truoc: thu muc, folder khoa (khong nam trong zip) hoac file; size = 0 voi thu muc. */
    public record Entry(String path, boolean directory, boolean locked, long size) {
    }

    public enum Reason {
        NO_DOWNLOAD_PERMISSION,
        NO_COMPLETED_VERSION,
        STORAGE_READ_FAILED
    }

    public int fileCount() {
        return files.size();
    }

    public long totalBytes() {
        return files.stream().mapToLong(FileEntry::size).sum();
    }

    /** Danh sach xem truoc theo thu tu ghi vao zip: thu muc, folder khoa, roi file. */
    public List<Entry> entries() {
        List<Entry> out = new ArrayList<>();
        directories.forEach(d -> out.add(new Entry(d, true, false, 0L)));
        lockedDirectories.forEach(d -> out.add(new Entry(d, true, true, 0L)));
        files.forEach(f -> out.add(new Entry(f.path(), false, false, f.size())));
        return out;
    }

    /**
     * Id cac folder di toi duoc tu goc theo parentFolderId, gom ca goc.
     * rootFolderId null = goc project. Folder khong active hoac trong thung rac bi loai ca nhanh.
     */
    public static Set<String> subtreeFolderIds(String rootFolderId, List<FolderEntity> projectFolders) {
        Map<String, List<FolderEntity>> children = childrenByParent(projectFolders);
        Set<String> ids = new LinkedHashSet<>();
        Deque<String> queue = new ArrayDeque<>();
        if (rootFolderId != null) {
            ids.add(rootFolderId);
        }
        queue.add(key(rootFolderId));
        while (!queue.isEmpty()) {
            for (FolderEntity child : children.getOrDefault(queue.poll(), List.of())) {
                if (usable(child) && ids.add(child.getFolderId())) {
                    queue.add(child.getFolderId());
                }
            }
        }
        return ids;
    }

    /**
     * rootChain: chain goc -> folder goc (rong = goc project). Folder con bi tu choi DOWNLOAD thi bo ca nhanh
     * va ghi chu; folder trash/khong active bo im lang; asset khong co trong latestByAssetId duoc ghi chu.
     */
    public static FolderZipPlan build(ProjectEntity project, List<FolderEntity> rootChain, String rootName,
                                      List<FolderEntity> projectFolders, List<AssetEntity> assets,
                                      Map<String, MetadataEntity> latestByAssetId, String userId, Instant now) {
        Builder b = new Builder(project, userId, now, childrenByParent(projectFolders),
                assetsByFolder(assets), latestByAssetId);
        String root = ZipEntryNames.sanitize(rootName);
        String rootDir = root + "/";
        b.directories.add(rootDir);

        String rootFolderId = rootChain.isEmpty() ? null : rootChain.get(rootChain.size() - 1).getFolderId();
        if (rootFolderId != null) {
            b.seen.add(rootFolderId);
        }
        b.addAssets(key(rootFolderId), rootDir);
        b.walk(rootFolderId, rootChain, rootDir);
        return new FolderZipPlan(root, List.copyOf(b.directories), List.copyOf(b.lockedDirectories),
                List.copyOf(b.files), List.copyOf(b.skipped));
    }

    /**
     * Ke hoach cho nhieu muc da chon (nguoi goi da kiem quyen tung muc). folderChains: chain goc -> folder duoc chon.
     * Folder va file nam trong folder cha da chon chi ghi mot lan; file chon le nam ngay duoi goc zip.
     */
    public static FolderZipPlan buildSelection(ProjectEntity project, String rootName,
                                               List<List<FolderEntity>> folderChains, List<AssetEntity> selectedAssets,
                                               List<FolderEntity> projectFolders, List<AssetEntity> subtreeAssets,
                                               Map<String, MetadataEntity> latestByAssetId, String userId, Instant now) {
        Builder b = new Builder(project, userId, now, childrenByParent(projectFolders),
                assetsByFolder(subtreeAssets), latestByAssetId);
        String root = ZipEntryNames.sanitize(rootName);
        String rootDir = root + "/";
        b.directories.add(rootDir);

        // cha truoc con de con da nam trong cha thi bo qua
        for (List<FolderEntity> chain : folderChains.stream().sorted(Comparator.comparingInt(List::size)).toList()) {
            FolderEntity folder = chain.get(chain.size() - 1);
            if (!b.seen.add(folder.getFolderId())) {
                continue;
            }
            String dir = rootDir + b.names.claim(rootDir, folder.getFolderName()) + "/";
            b.directories.add(dir);
            b.addAssets(folder.getFolderId(), dir);
            b.walk(folder.getFolderId(), chain, dir);
        }
        selectedAssets.stream()
                .filter(a -> !b.seen.contains(key(a.getFolderId())))
                .forEach(a -> b.addAsset(a, rootDir));
        return new FolderZipPlan(root, List.copyOf(b.directories), List.copyOf(b.lockedDirectories),
                List.copyOf(b.files), List.copyOf(b.skipped));
    }

    // ---------- noi bo ----------

    private static String key(String folderId) {
        return StringUtils.isNullOrBlank(folderId) ? ROOT_KEY : folderId;
    }

    private static boolean usable(FolderEntity f) {
        return Boolean.TRUE.equals(f.getIsActive()) && !Boolean.TRUE.equals(f.getIsTrash());
    }

    private static Map<String, List<FolderEntity>> childrenByParent(List<FolderEntity> folders) {
        Map<String, List<FolderEntity>> map = new HashMap<>();
        for (FolderEntity f : folders) {
            map.computeIfAbsent(key(f.getParentFolderId()), k -> new ArrayList<>()).add(f);
        }
        return map;
    }

    private static Map<String, List<AssetEntity>> assetsByFolder(List<AssetEntity> assets) {
        Map<String, List<AssetEntity>> map = new HashMap<>();
        for (AssetEntity a : assets) {
            map.computeIfAbsent(key(a.getFolderId()), k -> new ArrayList<>()).add(a);
        }
        return map;
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (StringUtils.isNotNullOrBlank(v)) {
                return v;
            }
        }
        return null;
    }

    private static final class Builder {
        private final ProjectEntity project;
        private final String userId;
        private final Instant now;
        private final Map<String, List<FolderEntity>> children;
        private final Map<String, List<AssetEntity>> assets;
        private final Map<String, MetadataEntity> versions;
        private final ZipEntryNames names = new ZipEntryNames();
        private final Set<String> seen = new HashSet<>();
        private final List<String> directories = new ArrayList<>();
        private final List<String> lockedDirectories = new ArrayList<>();
        private final List<FileEntry> files = new ArrayList<>();
        private final List<Skipped> skipped = new ArrayList<>();

        private Builder(ProjectEntity project, String userId, Instant now, Map<String, List<FolderEntity>> children,
                        Map<String, List<AssetEntity>> assets, Map<String, MetadataEntity> versions) {
            this.project = project;
            this.userId = userId;
            this.now = now;
            this.children = children;
            this.assets = assets;
            this.versions = versions;
        }

        private void addAssets(String folderKey, String dir) {
            List<AssetEntity> list = new ArrayList<>(assets.getOrDefault(folderKey, List.of()));
            list.sort(Comparator.comparing(AssetEntity::getAssetName, Comparator.nullsLast(Comparator.naturalOrder())));
            list.forEach(a -> addAsset(a, dir));
        }

        private void addAsset(AssetEntity a, String dir) {
            MetadataEntity v = versions.get(a.getAssetId());
            if (v == null) {
                skipped.add(new Skipped(dir + names.claim(dir, a.getAssetName()), Reason.NO_COMPLETED_VERSION));
                return;
            }
            String name = names.claim(dir, firstNonBlank(v.getDownloadFileName(), v.getFileName(), a.getAssetName()));
            files.add(new FileEntry(dir + name, v.getObjectName(), v.getFileSize() == null ? 0L : v.getFileSize()));
        }

        private void walk(String parentId, List<FolderEntity> chain, String dir) {
            List<FolderEntity> list = new ArrayList<>(children.getOrDefault(key(parentId), List.of()));
            list.sort(Comparator.comparing(FolderEntity::getFolderName, Comparator.nullsLast(Comparator.naturalOrder())));
            for (FolderEntity child : list) {
                if (!usable(child) || !seen.add(child.getFolderId())
                        || !Objects.equals(project.getProjectId(), child.getProjectId())) {
                    continue;
                }
                String path = dir + names.claim(dir, child.getFolderName());
                List<FolderEntity> childChain = new ArrayList<>(chain);
                childChain.add(child);
                AccessContext ctx = AccessResolver.resolve(project, childChain, userId, now);
                if (!AccessResolver.can(ctx, Action.DOWNLOAD)) {
                    skipped.add(new Skipped(path, Reason.NO_DOWNLOAD_PERMISSION));
                    // chi hien ten folder khoa khi nguoi dung co VIEW, khong thi chi tinh vao skipped
                    if (AccessResolver.can(ctx, Action.VIEW)) {
                        lockedDirectories.add(path + "/");
                    }
                    continue;
                }
                String childDir = path + "/";
                directories.add(childDir);
                addAssets(child.getFolderId(), childDir);
                walk(child.getFolderId(), childChain, childDir);
            }
        }
    }
}
