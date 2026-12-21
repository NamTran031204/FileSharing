import {useEffect} from 'react';
import {Button, Progress} from 'antd';
import {CloseOutlined} from '@ant-design/icons';
import {observer} from 'mobx-react-lite';
import {useStore} from '../../store';
import i18n from '../../i18n';

/** Khung tiến độ upload ở góc dưới phải, sống ngoài route nên đóng modal không mất. */
const UploadPanel = observer(() => {
    const {uploadManagerStore} = useStore();
    const {jobs, isBusy} = uploadManagerStore;

    useEffect(() => {
        if (!isBusy) return;
        const warn = (event: BeforeUnloadEvent) => event.preventDefault();
        window.addEventListener('beforeunload', warn);
        return () => window.removeEventListener('beforeunload', warn);
    }, [isBusy]);

    if (!jobs.length) return null;

    const items = jobs.flatMap((job) => job.items);
    const running = jobs.find((job) => job.status === 'RUNNING');
    const current = running?.items.find((item) => item.status === 'UPLOADING');
    const done = items.filter((item) => item.status === 'COMPLETED').length;
    const failed = items.filter((item) => item.status === 'FAILED');
    const totalBytes = items.reduce((sum, item) => sum + item.file.size, 0);
    const doneBytes = items.filter((item) => item.status === 'COMPLETED')
        .reduce((sum, item) => sum + item.file.size, running?.currentProgress?.uploadedBytes ?? 0);
    const percent = totalBytes ? Math.min(100, Math.round((doneBytes / totalBytes) * 100)) : (isBusy ? 0 : 100);
    const jobErrors = jobs.filter((job) => job.error);
    const hasError = failed.length > 0 || jobErrors.length > 0;

    return (
        <div
            data-testid="upload-panel"
            className="fixed bottom-4 right-4 z-[1100] w-80 max-w-[calc(100vw-2rem)] phone:bottom-20 rounded-xl border border-border bg-card p-4 shadow-lg"
        >
            <div className="flex items-center justify-between gap-2">
                <span className="font-semibold text-foreground">
                    {i18n.t(isBusy ? 'folder:upload.uploading' : 'folder:upload.finished', {done, total: items.length})}
                </span>
                {!isBusy && (
                    <Button
                        type="text"
                        size="small"
                        icon={<CloseOutlined/>}
                        aria-label={i18n.t('folder:upload.close')}
                        onClick={() => uploadManagerStore.clearFinished()}
                    />
                )}
            </div>
            <Progress percent={percent} status={isBusy ? 'active' : hasError ? 'exception' : 'success'}/>
            {running && (
                <div className="flex items-center justify-between gap-2">
                    <span className="min-w-0 truncate text-xs text-muted-foreground">
                        {current?.file.name ?? i18n.t('folder:upload.preparing')}
                    </span>
                    <Button size="small" danger onClick={() => uploadManagerStore.cancel(running.jobId)}>
                        {i18n.t('folder:upload.cancel')}
                    </Button>
                </div>
            )}
            {hasError && (
                <ul className="mt-2 max-h-32 overflow-auto text-xs text-destructive">
                    {jobErrors.map((job) => <li key={job.jobId}>{job.error}</li>)}
                    {failed.filter((item) => item.error).map((item, index) => (
                        <li key={index} className="break-words">{item.file.name}: {item.error}</li>
                    ))}
                </ul>
            )}
        </div>
    );
});

export default UploadPanel;
