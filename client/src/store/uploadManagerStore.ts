import {makeAutoObservable, runInAction} from 'mobx';
import {v4 as uuidv4} from 'uuid';
import {MediaType} from '../api/api/index.defs';
import type {UploadEntries} from '../utils/collectUploadEntries';
import {createAssetUploadSession, createFolderTree, findResumableSession} from '../service/folderUploadService';
import {uploadService, type UploadProgress} from '../service/uploadService';
import i18n from '../i18n';

export type UploadJobStatus = 'QUEUED' | 'RUNNING' | 'DONE' | 'CANCELLED';

export interface UploadItem {
    file: File;
    folderPath: string;
    status: 'PENDING' | 'UPLOADING' | 'COMPLETED' | 'FAILED' | 'CANCELLED';
    error?: string;
}

/** Một đợt tải = một lần thả/chọn. */
export interface UploadJob {
    jobId: string;
    status: UploadJobStatus;
    projectId: string;
    parentFolderId?: string;
    folderPaths: string[];
    items: UploadItem[];
    currentProgress: UploadProgress | null;
    /** Lỗi của cả đợt (tạo cây folder thất bại). */
    error?: string;
    cancelRequested: boolean;
}

const inferMediaType = (mimeType: string): MediaType => {
    if (mimeType.startsWith('image/')) return MediaType.IMAGE;
    if (mimeType.startsWith('video/')) return MediaType.VIDEO;
    return MediaType.DESIGN;
};

// ưu tiên message của server thay vì "Request failed with status code 500" của axios
const errorText = (error: unknown) =>
    (error as {response?: {data?: {message?: string}}} | null)?.response?.data?.message
    ?? (error instanceof Error ? error.message : i18n.t('message:uploadManagerStore.uploadFailed'));

export class UploadManagerStore {
    jobs: UploadJob[] = [];
    /** Tăng mỗi khi một đợt kết thúc, để màn hình làm mới danh sách. */
    finishedCount = 0;
    // uploadService chỉ chạy được một file một lúc nên các đợt nối đuôi nhau
    private chain: Promise<void> = Promise.resolve();

    constructor() {
        makeAutoObservable(this);
    }

    get isBusy(): boolean {
        return this.jobs.some((job) => job.status === 'QUEUED' || job.status === 'RUNNING');
    }

    enqueue(entries: UploadEntries, context: {projectId: string; parentFolderId?: string}): void {
        this.jobs.push({
            jobId: uuidv4(),
            status: 'QUEUED',
            ...context,
            folderPaths: entries.folderPaths,
            items: entries.files.map(({file, folderPath}) => ({file, folderPath, status: 'PENDING'})),
            currentProgress: null,
            cancelRequested: false,
        });
        const job = this.jobs[this.jobs.length - 1];
        this.chain = this.chain.then(() => this.process(job));
    }

    cancel(jobId: string): void {
        const job = this.jobs.find((j) => j.jobId === jobId);
        if (!job) return;
        if (job.status === 'RUNNING') {
            job.cancelRequested = true;
            uploadService.cancelUpload();
        } else if (job.status === 'QUEUED') {
            job.status = 'CANCELLED';
        }
    }

    clearFinished(): void {
        this.jobs = this.jobs.filter((job) => job.status === 'QUEUED' || job.status === 'RUNNING');
    }

    private async process(job: UploadJob): Promise<void> {
        if (job.status !== 'QUEUED') return;
        runInAction(() => {
            job.status = 'RUNNING';
        });

        try {
            const folderIds = job.folderPaths.length
                ? await createFolderTree(job.projectId, job.parentFolderId, job.folderPaths)
                : new Map<string, string>();

            for (const item of job.items) {
                if (job.cancelRequested) break;
                await this.uploadItem(job, item, folderIds);
            }
        } catch (error) {
            runInAction(() => {
                job.error = errorText(error);
                job.items.forEach((item) => {
                    item.status = 'FAILED';
                });
            });
        }

        runInAction(() => {
            job.currentProgress = null;
            if (job.cancelRequested) {
                job.items.filter((i) => i.status === 'PENDING').forEach((i) => {
                    i.status = 'CANCELLED';
                });
            }
            job.status = job.cancelRequested ? 'CANCELLED' : 'DONE';
            this.finishedCount += 1;
        });
    }

    private async uploadItem(job: UploadJob, item: UploadItem, folderIds: Map<string, string>): Promise<void> {
        runInAction(() => {
            item.status = 'UPLOADING';
            job.currentProgress = null;
        });

        try {
            const folderId = item.folderPath ? folderIds.get(item.folderPath) : (job.parentFolderId ?? '');
            if (folderId === undefined) {
                throw new Error(i18n.t('message:folderUploadService.createFolderTreeFailed'));
            }
            const {file} = item;
            const mimeType = file.type || 'application/octet-stream';

            // Ưu tiên resume session dang dở để không sinh asset mồ côi
            const session = await findResumableSession(file, job.projectId, folderId)
                ?? await createAssetUploadSession({
                    projectId: job.projectId,
                    folderId,
                    fileName: file.name,
                    mimeType,
                    fileSize: file.size,
                    mediaType: inferMediaType(mimeType),
                }, file);

            // huỷ trong lúc đang tạo session: uploadFileWithSession sẽ reset cờ huỷ nên phải chặn ở đây
            if (!job.cancelRequested) {
                await uploadService.uploadFileWithSession(file, session, (progress) => {
                    runInAction(() => {
                        job.currentProgress = progress;
                    });
                });
            }

            runInAction(() => {
                item.status = job.cancelRequested ? 'CANCELLED' : 'COMPLETED';
                job.currentProgress = null;
            });
        } catch (error) {
            runInAction(() => {
                item.status = job.cancelRequested ? 'CANCELLED' : 'FAILED';
                item.error = errorText(error);
                job.currentProgress = null;
            });
        }
    }
}
