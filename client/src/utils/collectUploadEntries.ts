export interface PickedFile {
    file: File;
    /** Đường dẫn folder chứa file, rỗng là file lẻ. */
    folderPath: string;
}

export interface UploadEntries {
    /** Mọi folder cần tạo, gồm cả folder cha và folder rỗng. */
    folderPaths: string[];
    files: PickedFile[];
}

export const hasEntries = (entries: UploadEntries) => entries.files.length > 0 || entries.folderPaths.length > 0;

const readDirectory = async (directory: FileSystemDirectoryEntry): Promise<FileSystemEntry[]> => {
    const reader = directory.createReader();
    const all: FileSystemEntry[] = [];
    // readEntries trả từng lô (Chrome: 100), phải đọc đến khi rỗng
    for (;;) {
        const batch = await new Promise<FileSystemEntry[]>((resolve, reject) => reader.readEntries(resolve, reject));
        if (!batch.length) return all;
        all.push(...batch);
    }
};

export const collectFromDataTransfer = async (data: DataTransfer): Promise<UploadEntries> => {
    // webkitGetAsEntry chỉ dùng được trước await đầu tiên
    const roots = Array.from(data.items)
        .filter((item) => item.kind === 'file')
        .map((item) => item.webkitGetAsEntry())
        .filter((entry): entry is FileSystemEntry => entry !== null);

    const folderPaths = new Set<string>();
    const files: PickedFile[] = [];

    const walk = async (entry: FileSystemEntry, parentPath: string): Promise<void> => {
        if (entry.isFile) {
            const file = await new Promise<File>((resolve, reject) =>
                (entry as FileSystemFileEntry).file(resolve, reject));
            files.push({file, folderPath: parentPath});
            return;
        }
        const path = parentPath ? `${parentPath}/${entry.name}` : entry.name;
        folderPaths.add(path);
        for (const child of await readDirectory(entry as FileSystemDirectoryEntry)) {
            await walk(child, path);
        }
    };

    for (const root of roots) {
        await walk(root, '');
    }
    return {folderPaths: Array.from(folderPaths), files};
};

/** Cho input chọn file và input webkitdirectory (không thấy được folder rỗng). */
export const collectFromFileList = (list: FileList): UploadEntries => {
    const folderPaths = new Set<string>();
    const files = Array.from(list).map((file) => {
        const segments = file.webkitRelativePath.split('/').slice(0, -1);
        segments.forEach((_, index) => folderPaths.add(segments.slice(0, index + 1).join('/')));
        return {file, folderPath: segments.join('/')};
    });
    return {folderPaths: Array.from(folderPaths), files};
};
