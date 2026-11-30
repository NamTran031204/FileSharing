import { FileSearchOutlined } from '@ant-design/icons';
import { Button, Result } from 'antd';
import { useNavigate } from 'react-router-dom';
import CommonLayout from '../../layout/CommonLayout.tsx';
import i18n from '../../i18n';

/** Man "Tai nguyen khong ton tai", App hien khi API tra 5301 (khong phan biet da xoa hay khong co quyen xem) */
const NotFoundScreen = () => {
    const navigate = useNavigate();

    return (
        <CommonLayout>
            <main className="flex flex-1 items-center justify-center overflow-y-auto bg-background px-4">
                <Result
                    icon={<FileSearchOutlined className="text-primary" />}
                    title={i18n.t('access:notFound.title')}
                    subTitle={i18n.t('access:notFound.description')}
                    extra={
                        <Button type="primary" onClick={() => navigate('/projects')}>
                            {i18n.t('access:notFound.goProjects')}
                        </Button>
                    }
                />
            </main>
        </CommonLayout>
    );
};

export default NotFoundScreen;
