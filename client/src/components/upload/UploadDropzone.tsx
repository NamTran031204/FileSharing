import {type DragEvent, useRef, useState} from 'react';
import {Alert, Button, Spin} from 'antd';
import {InboxOutlined} from '@ant-design/icons';
import {
    collectFromDataTransfer,
    collectFromFileList,
    hasEntries,
    type UploadEntries,
} from '../../utils/collectUploadEntries';
import i18n from '../../i18n';

interface UploadDropzoneProps {
    mode: 'files' | 'folder';
    onPicked: (entries: UploadEntries) => void;
}

const UploadDropzone = ({mode, onPicked}: UploadDropzoneProps) => {
    const inputRef = useRef<HTMLInputElement>(null);
    const [isDragOver, setIsDragOver] = useState(false);
    const [isReading, setIsReading] = useState(false);
    const [error, setError] = useState<string | null>(null);

    const pick = async (read: () => UploadEntries | Promise<UploadEntries>) => {
        setError(null);
        setIsReading(true);
        try {
            const entries = await read();
            if (hasEntries(entries)) onPicked(entries);
            else setError(i18n.t('folder:upload.nothingToUpload'));
        } catch {
            setError(i18n.t('folder:upload.readFailed'));
        } finally {
            setIsReading(false);
        }
    };

    const handleDrop = (event: DragEvent) => {
        event.preventDefault();
        setIsDragOver(false);
        void pick(() => collectFromDataTransfer(event.dataTransfer));
    };

    return (
        <Spin spinning={isReading}>
            <div
                data-testid="upload-dropzone"
                onDragOver={(event) => {
                    event.preventDefault();
                    setIsDragOver(true);
                }}
                onDragLeave={(event) => {
                    if (!event.currentTarget.contains(event.relatedTarget as Node | null)) setIsDragOver(false);
                }}
                onDrop={handleDrop}
                className={`flex flex-col items-center gap-4 rounded-2xl border-2 border-dashed p-10 text-center ${
                    isDragOver ? 'border-primary bg-primary/5' : 'border-border'}`}
            >
                <InboxOutlined className="text-4xl text-muted-foreground"/>
                <p className="text-lg font-medium text-foreground">
                    {i18n.t(mode === 'folder' ? 'folder:upload.dropFolder' : 'folder:upload.dropFiles')}
                </p>
                <Button type="primary" onClick={() => inputRef.current?.click()}>
                    {i18n.t(mode === 'folder' ? 'folder:upload.chooseFolder' : 'folder:upload.chooseFiles')}
                </Button>
                <input
                    ref={inputRef}
                    type="file"
                    multiple
                    hidden
                    {...(mode === 'folder' ? {webkitdirectory: ''} : {})}
                    onChange={(event) => {
                        const input = event.target;
                        if (input.files?.length) void pick(() => collectFromFileList(input.files!));
                    }}
                />
            </div>
            {error && <Alert type="error" showIcon title={error} className="mt-4"/>}
        </Spin>
    );
};

export default UploadDropzone;
