import {useState} from 'react';
import {Alert, Input, Modal} from 'antd';
import {FolderControllerService} from '../../api/api/FolderControllerService';
import i18n from '../../i18n';

interface CreateFolderModalProps {
    projectId: string;
    parentFolderId?: string;
    onClose: () => void;
    onCreated: () => void;
}

/** Chỉ mount khi đang mở, nên state tự reset sau mỗi lần đóng. */
const CreateFolderModal = ({projectId, parentFolderId, onClose, onCreated}: CreateFolderModalProps) => {
    const [name, setName] = useState('');
    const [error, setError] = useState<string | null>(null);
    const [saving, setSaving] = useState(false);

    const folderName = name.trim();
    const invalid = /[/\\]/.test(folderName);

    const submit = async () => {
        if (!folderName || invalid || saving) return;
        setSaving(true);
        setError(null);
        try {
            const response = await FolderControllerService.createNew({body: {projectId, parentFolderId, folderName}});
            if (!response?.isSuccessful) throw new Error(response?.message);
            onCreated();
            onClose();
        } catch (e) {
            const serverMessage = (e as {response?: {data?: {message?: string}}}).response?.data?.message
                ?? (e as Error).message;
            setError(serverMessage || i18n.t('folder:createFolder.failed'));
            setSaving(false);
        }
    };

    return (
        <Modal
            open
            title={i18n.t('folder:createFolder.title')}
            okText={i18n.t('folder:createFolder.create')}
            cancelText={i18n.t('folder:createFolder.cancel')}
            okButtonProps={{disabled: !folderName || invalid}}
            confirmLoading={saving}
            onOk={submit}
            onCancel={onClose}
        >
            <Input
                autoFocus
                maxLength={255}
                value={name}
                placeholder={i18n.t('folder:createFolder.placeholder')}
                status={invalid ? 'error' : undefined}
                onChange={(event) => {
                    setName(event.target.value);
                    setError(null);
                }}
                onPressEnter={submit}
            />
            {invalid && <p className="mt-2 text-xs text-destructive">{i18n.t('folder:createFolder.invalidName')}</p>}
            {error && <Alert type="error" showIcon title={error} className="mt-3"/>}
        </Modal>
    );
};

export default CreateFolderModal;
