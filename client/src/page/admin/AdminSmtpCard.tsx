import {useCallback, useEffect, useState} from 'react';
import {observer} from 'mobx-react-lite';
import {useTranslation} from 'react-i18next';
import {Button, Card, Checkbox, Col, Descriptions, Form, Input, InputNumber, Modal, Row, Select, Tag} from 'antd';
import type {FormInstance} from 'antd';
import {EditOutlined, MailOutlined} from '@ant-design/icons';
import {useSimpleFormModal} from '@plugin-core/modal/GlobalModalManager/hook/useSimpleFormModal';
import {OrdModalFooter} from '@plugin-core/modal/footer/OrdModalFooter';
import {OrdModalSaveButton} from '@plugin-core/modal/footer/buttons/OrdModalSaveButton';
import {checkPermissionUser} from '@plugin-core/auth/utils/auth.utils';
import {useSessionStore} from '@plugin-core/shared/store/useSessionStore';
import type {AdminSmtpConfigDto} from '../../api/api/index.defs';
import {adminApi, adminCall} from '../../api/adminApiResource';
import {ADMIN_PER} from '../../components/core/layout/sidebarMenu';
import uiUtils from '../../utils/uiUtils';

const MASK = '••••••••';
const SECURITIES = ['NONE', 'SSL', 'STARTTLS'] as const;
const FORM_FIELDS = ['enabled', 'host', 'port', 'security', 'username', 'fromAddress', 'rateLimitPerSecond', 'toEmail'];

type ApiError = {message?: string; response?: {data?: {code?: string; message?: string}}};

// Dat loi server len dung o cua form: 5817 -> o mat khau, 5804 kem ten truong -> o do; con lai toast
const applySmtpError = (err: unknown, form: FormInstance, t: (k: string) => string, testForm?: FormInstance) => {
    const e = err as ApiError;
    const code = e?.response?.data?.code;
    const message = e?.response?.data?.message ?? e?.message ?? '';
    if (code === '5817') {
        form.setFields([{name: 'password', errors: [t('setting.smtp.error.passwordRequired')]}]);
        return;
    }
    const field = message.split(': ').pop() ?? '';
    if (code === '5804' && FORM_FIELDS.includes(field)) {
        (field === 'toEmail' && testForm ? testForm : form)
            .setFields([{name: field, errors: [t(`setting.smtp.error.invalid.${field}`)]}]);
        return;
    }
    uiUtils.showError(message || t('common.error'));
};

// Card chi doc cau hinh SMTP hieu luc; mat khau khong bao gio co gia tri, chi co chip an
const AdminSmtpCard = observer(() => {
    const {t} = useTranslation('admin');
    const [cfg, setCfg] = useState<AdminSmtpConfigDto | null>(null);
    const [loading, setLoading] = useState(false);
    const appSession = useSessionStore((st) => st.appSession);
    const canUpdate = checkPermissionUser(appSession, ADMIN_PER.Setting.Update);
    const canTestMail = checkPermissionUser(appSession, ADMIN_PER.Setting.TestMail);
    // gia tri dang nhap tai thoi diem bam Gui thu + form cau hinh de dat loi len dung o
    const [testCtx, setTestCtx] = useState<{values: Record<string, unknown>; form: FormInstance} | null>(null);
    const [sending, setSending] = useState(false);
    const [testForm] = Form.useForm();

    const load = useCallback(async () => {
        setLoading(true);
        const r = await adminCall(() => adminApi.settings.smtpGet());
        setLoading(false);
        if (r.ok && r.data) setCfg(r.data);
    }, []);

    useEffect(() => {
        load();
    }, [load]);

    const {openFormModal} = useSimpleFormModal({
        title: t('setting.smtp.modalTitle'),
        modalProps: {width: 720},
        formFields: (
            <>
                <Form.Item name="enabled" valuePropName="checked" className="mb-3">
                    <Checkbox>{t('setting.smtp.enabled')}</Checkbox>
                </Form.Item>
                <Row gutter={16}>
                    <Col span={12}>
                        <Form.Item name="host" label={t('setting.smtp.host')} rules={[{required: true}]}>
                            <Input autoComplete="off"/>
                        </Form.Item>
                    </Col>
                    <Col span={12}>
                        <Form.Item name="security" label={t('setting.smtp.security')} rules={[{required: true}]}>
                            <Select options={SECURITIES.map((v) => ({value: v, label: t(`setting.smtp.securityOption.${v}`)}))}/>
                        </Form.Item>
                    </Col>
                    <Col span={12}>
                        <Form.Item name="port" label={t('setting.smtp.port')} rules={[{required: true}]}
                                   extra={t('setting.smtp.portHint')}>
                            <InputNumber className="w-full" min={1} max={65535} precision={0}/>
                        </Form.Item>
                    </Col>
                    <Col span={12}>
                        <Form.Item name="username" label={t('setting.smtp.username')} rules={[{required: true}]}>
                            <Input autoComplete="off"/>
                        </Form.Item>
                    </Col>
                    <Col span={12}>
                        <Form.Item name="password" label={t('setting.smtp.password')}>
                            <Input.Password autoComplete="new-password" placeholder={t('setting.secretKeepHint')}/>
                        </Form.Item>
                    </Col>
                    <Col span={12}>
                        <Form.Item name="fromAddress" label={t('setting.smtp.fromAddress')}
                                   rules={[{required: true}, {type: 'email'}]}>
                            <Input autoComplete="off"/>
                        </Form.Item>
                    </Col>
                    <Col span={12}>
                        <Form.Item name="fromDisplayName" label={t('setting.smtp.fromDisplayName')}>
                            <Input autoComplete="off"/>
                        </Form.Item>
                    </Col>
                    <Col span={12}>
                        <Form.Item name="rateLimitPerSecond" label={t('setting.smtp.rateLimitUnit')} rules={[{required: true}]}>
                            <InputNumber className="w-full" min={1} max={1000} precision={0}/>
                        </Form.Item>
                    </Col>
                </Row>
            </>
        ),
    });

    const onOpenTest = async (form: FormInstance) => {
        const valid = await form.validateFields(['host', 'port', 'security', 'username', 'fromAddress'])
            .then(() => true).catch(() => false);
        if (!valid) return;
        testForm.setFieldsValue({toEmail: appSession.user?.email ?? ''});
        setTestCtx({values: form.getFieldsValue(), form});
    };

    const onSend = async () => {
        if (!testCtx) return;
        const {toEmail} = await testForm.validateFields().catch(() => ({toEmail: undefined}));
        if (!toEmail) return;
        const v = testCtx.values as Record<string, string | number | undefined>;
        setSending(true);
        try {
            const res = await adminApi.settings.smtpTest({
                body: {
                    host: v.host as string, port: v.port as number, security: v.security as string,
                    username: v.username as string, password: (v.password as string) || '',
                    fromAddress: v.fromAddress as string, fromDisplayName: (v.fromDisplayName as string) ?? '',
                    toEmail,
                },
            });
            if (res?.isSuccessful === false) uiUtils.showError(res.message || t('common.error'));
            else if (res?.data?.ok) {
                uiUtils.showSuccess(t('setting.smtp.testOk', {ms: res.data.latencyMs ?? '?'}));
                setTestCtx(null);
            } else uiUtils.showError(t('setting.smtp.testFailed', {error: res?.data?.error ?? ''}));
        } catch (err) {
            applySmtpError(err, testCtx.form, t as (k: string) => string, testForm);
        } finally {
            setSending(false);
        }
    };

    const onEdit = () => {
        if (!cfg) return;
        openFormModal(
            {...cfg, password: ''},
            async (values, form) => {
                try {
                    const res = await adminApi.settings.smtpUpdate({
                        body: {
                            enabled: !!values.enabled, host: values.host, port: values.port, security: values.security,
                            username: values.username, password: values.password || '',
                            fromAddress: values.fromAddress, fromDisplayName: values.fromDisplayName ?? '',
                            rateLimitPerSecond: values.rateLimitPerSecond,
                        },
                    });
                    if (res?.isSuccessful === false) {
                        uiUtils.showError(res.message || t('common.error'));
                        return {mustCloseModal: false};
                    }
                    uiUtils.showSuccess(t('setting.savedOk'));
                    load();
                    return {mustCloseModal: true};
                } catch (err) {
                    applySmtpError(err, form, t as (k: string) => string);
                    return {mustCloseModal: false};
                }
            },
            (onClose, internalForm) => (
                <OrdModalFooter
                    onClose={onClose}
                    left={canTestMail && (
                        <Button onClick={() => onOpenTest(internalForm)}>{t('setting.smtp.testButton')}</Button>
                    )}
                    right={[<OrdModalSaveButton key="save" onSubmit={() => internalForm.submit()}/>]}
                />
            ),
        );
    };

    const passwordCell = cfg?.passwordUnreadable
        ? <Tag color="var(--color-warning)">{t('setting.smtp.passwordUnreadable')}</Tag>
        : cfg?.hasPassword
            ? <Tag>{MASK}</Tag>
            : <span className="text-muted-foreground">{t('setting.smtp.notSet')}</span>;

    const rows: {key: string; label: string; value: React.ReactNode}[] = [
        {
            key: 'enabled', label: t('setting.smtp.enabled'),
            value: cfg?.enabled
                ? <Tag color="var(--color-success)">{t('setting.smtp.on')}</Tag>
                : <Tag color="var(--color-muted-foreground)">{t('setting.smtp.off')}</Tag>,
        },
        {key: 'host', label: t('setting.smtp.host'), value: cfg?.host},
        {key: 'port', label: t('setting.smtp.port'), value: cfg?.port},
        {
            key: 'security', label: t('setting.smtp.security'),
            value: cfg?.security ? t(`setting.smtp.securityOption.${cfg.security}`, {defaultValue: cfg.security}) : '',
        },
        {key: 'username', label: t('setting.smtp.username'), value: cfg?.username},
        {key: 'password', label: t('setting.smtp.password'), value: passwordCell},
        {key: 'fromAddress', label: t('setting.smtp.fromAddress'), value: cfg?.fromAddress},
        {key: 'fromDisplayName', label: t('setting.smtp.fromDisplayName'), value: cfg?.fromDisplayName},
        {
            key: 'rateLimit', label: t('setting.smtp.rateLimit'),
            value: cfg ? t('setting.smtp.rateValue', {n: cfg.rateLimitPerSecond}) : '',
        },
    ];

    return (
        <Card loading={loading} size="small"
              title={<span><MailOutlined className="mr-2"/>{t('setting.smtp.title')}</span>}
              extra={canUpdate && (
                  <Button size="small" type="primary" icon={<EditOutlined/>} disabled={!cfg} onClick={onEdit}>
                      {t('common.edit')}
                  </Button>
              )}>
            <Descriptions bordered column={1} size="small" styles={{label: {width: '40%', background: 'var(--color-background)'}}}>
                {rows.map((r) => <Descriptions.Item key={r.key} label={r.label}>{r.value}</Descriptions.Item>)}
            </Descriptions>
            <Modal open={!!testCtx} title={t('setting.smtp.testTitle')} width={420} destroyOnHidden
                   onCancel={() => setTestCtx(null)}
                   footer={[
                       <Button key="close" onClick={() => setTestCtx(null)}>{t('common.cancel')}</Button>,
                       <Button key="send" type="primary" loading={sending} onClick={onSend}>{t('setting.smtp.send')}</Button>,
                   ]}>
                <Form form={testForm} layout="vertical" autoComplete="off">
                    <Form.Item name="toEmail" label={t('setting.smtp.toEmail')} rules={[{required: true}, {type: 'email'}]}>
                        <Input autoComplete="off" disabled={sending}/>
                    </Form.Item>
                </Form>
            </Modal>
        </Card>
    );
});

export default AdminSmtpCard;
