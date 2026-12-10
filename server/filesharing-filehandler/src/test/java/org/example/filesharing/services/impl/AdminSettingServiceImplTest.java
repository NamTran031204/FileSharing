package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.AuditLogEntity;
import com.file.service.filesharing.core.entity.models.SystemSettingEntity;
import com.file.service.filesharing.core.enums.AuditAction;
import com.file.service.filesharing.core.enums.AuditActorType;
import com.file.service.filesharing.core.enums.AuditTargetType;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
import com.file.service.filesharing.core.mail.MailSenderFactory;
import com.file.service.filesharing.core.setting.RuntimeSettings;
import com.file.service.filesharing.core.setting.SettingCipher;
import com.file.service.filesharing.core.setting.SettingGroup;
import com.file.service.filesharing.core.setting.SettingKey;
import org.example.filesharing.entities.dtos.admin.AdminSettingGroupDto;
import org.example.filesharing.entities.dtos.admin.AdminSettingItemDto;
import org.example.filesharing.entities.dtos.admin.AdminSettingUpdateRequestDto;
import org.example.filesharing.entities.dtos.admin.AdminSmtpConfigDto;
import org.example.filesharing.entities.dtos.admin.AdminMailTestResultDto;
import org.example.filesharing.entities.dtos.admin.AdminSmtpTestDto;
import org.example.filesharing.entities.dtos.admin.AdminSmtpUpdateDto;
import org.example.filesharing.entities.models.UserEntity;
import org.example.filesharing.repositories.AuditLogRepo;
import org.example.filesharing.services.AuditService;
import org.jasypt.encryption.StringEncryptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.mock.env.MockEnvironment;

import java.time.Duration;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith({MockitoExtension.class, OutputCaptureExtension.class})
@MockitoSettings(strictness = Strictness.LENIENT)
class AdminSettingServiceImplTest {

    static final String ORIGIN = "http://localhost:5173";

    @Mock MongoTemplate mongo;
    @Mock AuditService auditService;
    @Mock AuditLogRepo auditLogRepo;

    // kho gia lap cua collection system_settings
    Map<String, SystemSettingEntity> db = new HashMap<>();
    boolean cipherBroken;
    RuntimeSettings settings;
    AdminSettingServiceImpl service;
    MailSenderFactory mailFactory;
    MockEnvironment env;

    @BeforeEach
    void setUp() {
        StringEncryptor enc = new StringEncryptor() {
            @Override
            public String encrypt(String m) {
                if (cipherBroken) throw new IllegalStateException("khoa sai, plaintext=" + m);
                return "c(" + m + ")";
            }

            @Override
            public String decrypt(String m) {
                if (cipherBroken) throw new IllegalStateException("khoa sai, cipher=" + m);
                return m.substring(2, m.length() - 1);
            }
        };
        SettingCipher cipher = new SettingCipher(enc);
        when(mongo.findAll(SystemSettingEntity.class)).thenAnswer(i -> new ArrayList<>(db.values()));
        when(mongo.save(any(SystemSettingEntity.class))).thenAnswer(i -> {
            SystemSettingEntity e = i.getArgument(0);
            db.put(e.getKey(), e);
            return e;
        });
        when(mongo.remove(any(Query.class), eq(SystemSettingEntity.class))).thenAnswer(i -> {
            Query q = i.getArgument(0);
            db.remove(q.getQueryObject().get("_id"));
            return null;
        });
        env = new MockEnvironment();
        settings = new RuntimeSettings(mongo, cipher, env, Duration.ofSeconds(10));
        settings.refresh();
        UserEntity actor = UserEntity.builder().userId("sa1").email("sa1@test.com").build();
        when(auditService.getCurrentUser()).thenReturn(actor);
        mailFactory = spy(new MailSenderFactory(settings));
        service = new AdminSettingServiceImpl(mongo, settings, cipher, auditService, auditLogRepo, mailFactory);
    }

    private AdminSettingUpdateRequestDto req(Map<String, String> values, String... clear) {
        return new AdminSettingUpdateRequestDto(values, List.of(clear));
    }

    private ErrorCode codeOf(Runnable r) {
        return assertThrows(FileBusinessException.class, r::run).getErrorCode();
    }

    @Test
    void doiGiaTri_luuOverrideVaAudit() {
        service.updateGroup("MAIL", req(Map.of("mail.port", "2525")), ORIGIN);
        assertEquals("2525", db.get("mail.port").getValue());
        assertEquals(2525, settings.intValue(SettingKey.MAIL_PORT));

        ArgumentCaptor<AuditLogEntity> cap = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLogRepo).save(cap.capture());
        AuditLogEntity a = cap.getValue();
        assertEquals(AuditAction.SETTING_UPDATED, a.getAction());
        assertEquals(AuditActorType.ADMIN, a.getActorType());
        assertEquals(AuditTargetType.SETTING, a.getTargetType());
        assertNull(a.getProjectId());
        // key map trong Mongo khong duoc chua dau cham, neu khong luu audit se loi 500
        assertTrue(a.getChanges().getBefore().keySet().stream().noneMatch(k -> k.contains(".")));
        assertTrue(a.getChanges().getAfter().keySet().stream().noneMatch(k -> k.contains(".")));
    }

    @Test
    void giaTriBangMacDinh_xoaOverride() {
        service.updateGroup("MAIL", req(Map.of("mail.port", "2525")), ORIGIN);
        service.updateGroup("MAIL", req(Map.of("mail.port", "587")), ORIGIN);
        assertFalse(db.containsKey("mail.port"));
        assertFalse(settings.isOverridden(SettingKey.MAIL_PORT));
    }

    @Test
    void secret_luuFsenc1_getKhongPlaintext_vaAuditKhongChua() {
        service.updateGroup("MAIL", req(Map.of("mail.password", "p4ss-w0rd")), ORIGIN);
        String stored = db.get("mail.password").getValue();
        assertTrue(stored.startsWith("FSENC1:"));
        assertFalse(stored.contains("p4ss-w0rd") && !stored.startsWith("FSENC1:"));

        AdminSettingItemDto item = service.getAll().stream().filter(g -> g.getGroup().equals("MAIL"))
                .flatMap(g -> g.getItems().stream()).filter(i -> i.getKey().equals("mail.password")).findFirst().orElseThrow();
        assertTrue(item.isMaskedSet());
        assertNull(item.getValue());
        assertNull(item.getDefaultValue());
        String all = service.getAll().toString();
        assertFalse(all.contains("p4ss-w0rd"));
        assertFalse(all.contains("FSENC1"));

        ArgumentCaptor<AuditLogEntity> cap = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLogRepo).save(cap.capture());
        assertFalse(cap.getValue().getChanges().toString().contains("p4ss-w0rd"));
        assertFalse(cap.getValue().getChanges().toString().contains("FSENC1"));
    }

    @Test
    void secretTrong_giuNguyen_clear_xoa() {
        service.updateGroup("MAIL", req(Map.of("mail.password", "p4ss")), ORIGIN);
        String stored = db.get("mail.password").getValue();

        service.updateGroup("MAIL", req(Map.of("mail.password", "", "mail.host", "smtp.x.com")), ORIGIN);
        assertEquals(stored, db.get("mail.password").getValue());

        service.updateGroup("MAIL", req(Map.of(), "mail.password"), ORIGIN);
        assertFalse(db.containsKey("mail.password"));
    }

    @Test
    void keyLa_vaKeyKhacNhom_unknownKey() {
        assertEquals(ErrorCode.SETTING_UNKNOWN_KEY, codeOf(() ->
                service.updateGroup("MAIL", req(Map.of("khong.ton.tai", "1")), ORIGIN)));
        assertEquals(ErrorCode.SETTING_UNKNOWN_KEY, codeOf(() ->
                service.updateGroup("MAIL", req(Map.of("upload.max-file-size", "x")), ORIGIN)));
        assertEquals(ErrorCode.SETTING_UNKNOWN_KEY, codeOf(() ->
                service.updateGroup("NOPE", req(Map.of()), ORIGIN)));
        assertEquals(ErrorCode.SETTING_UNKNOWN_KEY, codeOf(() -> service.reset("khong.ton.tai", ORIGIN)));
        assertTrue(db.isEmpty());
    }

    @Test
    void saiKieuMinMax_invalidValueKemKey() {
        for (String v : new String[]{"abc", "-1", "70000"}) {
            FileBusinessException e = assertThrows(FileBusinessException.class, () ->
                    service.updateGroup("MAIL", req(Map.of("mail.port", v)), ORIGIN));
            assertEquals(ErrorCode.SETTING_INVALID_VALUE, e.getErrorCode());
            assertTrue(e.getMessage().contains("mail.port"));
        }
        assertTrue(db.isEmpty());
    }

    @Test
    void reset_xoaOverrideVaAuditReset() {
        service.updateGroup("MAIL", req(Map.of("mail.port", "2525")), ORIGIN);
        AdminSettingItemDto item = service.reset("mail.port", ORIGIN);
        assertFalse(item.isOverridden());
        assertEquals("587", item.getValue());
        ArgumentCaptor<AuditLogEntity> cap = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLogRepo, times(2)).save(cap.capture());
        assertEquals(AuditAction.SETTING_RESET, cap.getAllValues().get(1).getAction());
    }

    @Test
    void nhomKhoa_ghiVaResetBiTuChoi_khongGhiDbKhongAudit() {
        for (SettingGroup g : SettingGroup.values()) {
            if (!g.isFixed()) continue;
            assertEquals(ErrorCode.SETTING_READ_ONLY, codeOf(() ->
                    service.updateGroup(g.name(), req(Map.of("upload.max-file-size", "1B")), ORIGIN)), g.name());
        }
        for (SettingKey k : SettingKey.values()) {
            if (!k.group().isFixed()) continue;
            assertEquals(ErrorCode.SETTING_READ_ONLY, codeOf(() -> service.reset(k.key(), ORIGIN)), k.key());
        }
        assertTrue(db.isEmpty());
        verify(mongo, never()).save(any(SystemSettingEntity.class));
        verify(mongo, never()).remove(any(Query.class), eq(SystemSettingEntity.class));
        verify(auditLogRepo, never()).save(any());
    }

    @Test
    void getAll_nhomKhoaReadOnly_giaTriTuRecord_boQuaMongo() {
        db.put("upload.max-file-size", SystemSettingEntity.builder().key("upload.max-file-size").value("1B").build());
        settings.refresh();
        for (AdminSettingGroupDto g : service.getAll()) {
            assertEquals(SettingGroup.valueOf(g.getGroup()).isFixed(), g.isReadOnly(), g.getGroup());
            if (!g.isReadOnly()) continue;
            for (AdminSettingItemDto i : g.getItems()) {
                assertFalse(i.isOverridden(), i.getKey());
                if (i.getKey().equals("upload.max-file-size")) assertEquals("50GB", i.getValue());
            }
        }
    }

    @Test
    void cipherLoi_cipherFailed_khongLoPlaintextHayCause(CapturedOutput out) {
        cipherBroken = true;
        FileBusinessException e = assertThrows(FileBusinessException.class, () ->
                service.updateGroup("MAIL", req(Map.of("mail.password", "p4ss-w0rd")), ORIGIN));
        assertEquals(ErrorCode.SETTING_CIPHER_FAILED, e.getErrorCode());
        assertNull(e.getCause());
        assertFalse(String.valueOf(e.getMessage()).contains("p4ss-w0rd"));
        assertFalse(out.getAll().contains("p4ss-w0rd"));
        assertTrue(db.isEmpty());
    }

    @Test
    void cipherLoiKhiGiaiMa_khongLoCipher(CapturedOutput out) {
        db.put("mail.password", SystemSettingEntity.builder().key("mail.password").value("FSENC1:c(abc)").build());
        settings.refresh();
        cipherBroken = true;
        FileBusinessException e = assertThrows(FileBusinessException.class,
                () -> settings.secret(SettingKey.MAIL_PASSWORD));
        assertEquals(ErrorCode.SETTING_CIPHER_FAILED, e.getErrorCode());
        assertNull(e.getCause());
        assertFalse(out.getAll().contains("c(abc)"));
        // GET van chay duoc, khong can giai ma
        List<AdminSettingGroupDto> all = service.getAll();
        assertFalse(all.isEmpty());
    }

    // ---- getSmtp ----

    @Test
    void getSmtp_chuaCoMatKhau() {
        AdminSmtpConfigDto d = service.getSmtp();
        assertFalse(d.isHasPassword());
        assertFalse(d.isPasswordUnreadable());
        assertEquals("smtp.gmail.com", d.getHost());
    }

    @Test
    void getSmtp_coOverrideMatKhau() {
        service.updateGroup("MAIL", req(Map.of("mail.password", "pw1")), ORIGIN);
        AdminSmtpConfigDto d = service.getSmtp();
        assertTrue(d.isHasPassword());
        assertFalse(d.isPasswordUnreadable());
    }

    @Test
    void getSmtp_chiCoEnvDuPhong() {
        env.setProperty("GMAIL_APP_PASSWORD", "envpw");
        assertTrue(service.getSmtp().isHasPassword());
    }

    @Test
    void getSmtp_matKhauKhongGiaiMaDuoc() {
        service.updateGroup("MAIL", req(Map.of("mail.password", "pw1")), ORIGIN);
        cipherBroken = true;
        AdminSmtpConfigDto d = service.getSmtp();
        assertTrue(d.isPasswordUnreadable());
        assertFalse(d.isHasPassword());
    }

    @Test
    void getSmtp_khongCoMailSecurity_suyTuStarttlsCu() {
        service.updateGroup("MAIL", req(Map.of("mail.starttls", "false")), ORIGIN);
        assertEquals("NONE", service.getSmtp().getSecurity());
    }

    // ---- updateSmtp ----

    private AdminSmtpUpdateDto smtp(String password) {
        return new AdminSmtpUpdateDto(true, "smtp.example.org", 587, "STARTTLS", "user@example.org", password,
                "noreply@example.org", "Ten Hien Thi", 7);
    }

    private void seedPassword() {
        service.updateGroup("MAIL", req(Map.of("mail.password", "old-pw")), ORIGIN);
        clearInvocations(auditLogRepo);
    }

    private String invalidMessage(AdminSmtpUpdateDto dto) {
        FileBusinessException e = assertThrows(FileBusinessException.class, () -> service.updateSmtp(dto));
        assertEquals(ErrorCode.SETTING_INVALID_VALUE, e.getErrorCode());
        return e.getMessage();
    }

    @Test
    void updateSmtp_hopLe_ghiDu9KhoaVaAuditKhongLoMatKhau() {
        AdminSmtpConfigDto out = service.updateSmtp(smtp("new-pw"));
        for (String k : List.of("mail.enabled", "mail.host", "mail.port", "mail.security", "mail.username",
                "mail.password", "mail.from-address", "mail.from-name", "mail.rate-limit-per-second")) {
            assertTrue(db.containsKey(k), k);
        }
        assertFalse(db.containsKey("mail.starttls"));
        assertTrue(db.get("mail.password").getValue().startsWith("FSENC1:"));
        assertEquals("7", db.get("mail.rate-limit-per-second").getValue());
        assertEquals("STARTTLS", out.getSecurity());
        assertTrue(out.isHasPassword());

        ArgumentCaptor<AuditLogEntity> cap = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(auditLogRepo).save(cap.capture());
        AuditLogEntity a = cap.getValue();
        assertEquals(AuditAction.SETTING_UPDATED, a.getAction());
        assertEquals("changed", a.getChanges().getAfter().get("mail_password"));
        assertFalse(a.getChanges().getAfter().toString().contains("new-pw"));
        assertFalse(a.getChanges().getBefore().toString().contains("new-pw"));
    }

    @Test
    void updateSmtp_matKhauTrong_giuNguyenMatKhauDaLuu() {
        seedPassword();
        String before = db.get("mail.password").getValue();
        service.updateSmtp(smtp(""));
        assertEquals(before, db.get("mail.password").getValue());
        assertEquals("smtp.example.org", db.get("mail.host").getValue());
    }

    @Test
    void updateSmtp_chuaCoMatKhau_nemPasswordRequiredVaKhongGhiGi() {
        FileBusinessException e = assertThrows(FileBusinessException.class, () -> service.updateSmtp(smtp(null)));
        assertEquals(ErrorCode.SMTP_PASSWORD_REQUIRED, e.getErrorCode());
        assertTrue(db.isEmpty());
        verify(auditLogRepo, never()).save(any());
    }

    @Test
    void updateSmtp_matKhauChiCoEnvDuPhong_duocGiuNguyen() {
        env.setProperty("GMAIL_APP_PASSWORD", "envpw");
        service.updateSmtp(smtp(""));
        assertFalse(db.containsKey("mail.password"));
        assertEquals("smtp.example.org", db.get("mail.host").getValue());
    }

    @Test
    void updateSmtp_matKhauDaLuuKhongGiaiMaDuoc_nemPasswordRequiredVaKhongGhiGi() {
        seedPassword();
        cipherBroken = true;
        Map<String, SystemSettingEntity> snapshot = new HashMap<>(db);
        FileBusinessException e = assertThrows(FileBusinessException.class, () -> service.updateSmtp(smtp("")));
        assertEquals(ErrorCode.SMTP_PASSWORD_REQUIRED, e.getErrorCode());
        assertEquals(snapshot, db);
        verify(auditLogRepo, never()).save(any());
    }

    @Test
    void updateSmtp_giaTriSai_loiGanTenTruongVaKhongGhiGi() {
        seedPassword();
        Map<String, SystemSettingEntity> snapshot = new HashMap<>(db);
        record Case(String field, java.util.function.Consumer<AdminSmtpUpdateDto> mutate) {}
        List<Case> cases = List.of(
                new Case("host", d -> d.setHost("")),
                new Case("host", d -> d.setHost("a b")),
                new Case("host", d -> d.setHost("a".repeat(256))),
                new Case("port", d -> d.setPort(null)),
                new Case("port", d -> d.setPort(0)),
                new Case("port", d -> d.setPort(65536)),
                new Case("security", d -> d.setSecurity("TLS")),
                new Case("security", d -> d.setSecurity(null)),
                new Case("username", d -> d.setUsername(" ")),
                new Case("fromAddress", d -> d.setFromAddress("")),
                new Case("fromAddress", d -> d.setFromAddress("abc")),
                new Case("rateLimitPerSecond", d -> d.setRateLimitPerSecond(null)),
                new Case("rateLimitPerSecond", d -> d.setRateLimitPerSecond(0)),
                new Case("rateLimitPerSecond", d -> d.setRateLimitPerSecond(1001)),
                new Case("enabled", d -> d.setEnabled(null)));
        for (Case c : cases) {
            AdminSmtpUpdateDto dto = smtp("");
            c.mutate().accept(dto);
            assertTrue(invalidMessage(dto).endsWith(": " + c.field()), c.field());
        }
        assertEquals(snapshot, db);
        verify(auditLogRepo, never()).save(any());
    }

    @Test
    void updateSmtp_tenNguoiGuiTrong_xoaOverrideDungMacDinh() {
        service.updateGroup("MAIL", req(Map.of("mail.from-name", "Cu")), ORIGIN);
        AdminSmtpUpdateDto dto = smtp("pw");
        dto.setFromDisplayName(" ");
        AdminSmtpConfigDto out = service.updateSmtp(dto);
        assertFalse(db.containsKey("mail.from-name"));
        assertEquals("File Sharing Service", out.getFromDisplayName());
    }

    @Test
    void updateSmtp_cauHinhCuChiCoStarttls_luuMoiGhiMailSecurity() {
        service.updateGroup("MAIL", req(Map.of("mail.starttls", "false")), ORIGIN);
        assertEquals("NONE", service.getSmtp().getSecurity());
        AdminSmtpConfigDto out = service.updateSmtp(smtp("pw"));
        assertEquals("STARTTLS", db.get("mail.security").getValue());
        assertEquals("STARTTLS", out.getSecurity());
        assertEquals("false", db.get("mail.starttls").getValue());
    }

    // ---- testSmtp ----

    // sender gia: khong cham mang, ghi lai thu hoac nem loi co chua host va mat khau
    static class FakeSender extends org.springframework.mail.javamail.JavaMailSenderImpl {
        jakarta.mail.internet.MimeMessage sent;
        RuntimeException fail;

        @Override
        protected void doSend(jakarta.mail.internet.MimeMessage[] msgs, Object[] originals) {
            if (fail != null) throw fail;
            sent = msgs[0];
        }
    }

    private AdminSmtpTestDto smtpTest(String password, String to) {
        return new AdminSmtpTestDto("smtp.example.org", 465, "SSL", "user@example.org", password,
                "noreply@example.org", "Ten Hien Thi", to);
    }

    private FakeSender stubSender() {
        FakeSender s = new FakeSender();
        doReturn(s).when(mailFactory).create(any(), anyInt(), any(), any(), any());
        return s;
    }

    @Test
    void testSmtp_thanhCong_khongGhiDbVaKhongAudit() throws Exception {
        FakeSender s = stubSender();
        AdminMailTestResultDto r = service.testSmtp(smtpTest("typed-pw", "to@example.org"));
        assertTrue(r.isOk());
        assertNull(r.getError());
        assertEquals("SMTP test", s.sent.getSubject());
        assertTrue(db.isEmpty());
        verify(mongo, never()).save(any(SystemSettingEntity.class));
        verify(auditLogRepo, never()).save(any());
        ArgumentCaptor<String> pw = ArgumentCaptor.forClass(String.class);
        verify(mailFactory).create(eq("smtp.example.org"), eq(465), eq("SSL"), eq("user@example.org"), pw.capture());
        assertEquals("typed-pw", pw.getValue());
    }

    @Test
    void testSmtp_matKhauTrong_dungMatKhauDaLuu() {
        seedPassword();
        stubSender();
        assertTrue(service.testSmtp(smtpTest("", "to@example.org")).isOk());
        ArgumentCaptor<String> pw = ArgumentCaptor.forClass(String.class);
        verify(mailFactory).create(any(), anyInt(), any(), any(), pw.capture());
        assertEquals("old-pw", pw.getValue());
    }

    @Test
    void testSmtp_chayDuocKhiMailEnabledTat() {
        service.updateGroup("MAIL", req(Map.of("mail.enabled", "false")), ORIGIN);
        stubSender();
        assertTrue(service.testSmtp(smtpTest("pw", "to@example.org")).isOk());
    }

    @Test
    void testSmtp_emailNhanSaiHoacHostSai_nemTruocKhiGoiSmtp() {
        stubSender();
        FileBusinessException e1 = assertThrows(FileBusinessException.class, () -> service.testSmtp(smtpTest("pw", "abc")));
        assertTrue(e1.getMessage().endsWith(": toEmail"));
        FileBusinessException e2 = assertThrows(FileBusinessException.class, () -> service.testSmtp(smtpTest("pw", "")));
        assertTrue(e2.getMessage().endsWith(": toEmail"));
        AdminSmtpTestDto bad = smtpTest("pw", "to@example.org");
        bad.setHost("a b");
        FileBusinessException e3 = assertThrows(FileBusinessException.class, () -> service.testSmtp(bad));
        assertTrue(e3.getMessage().endsWith(": host"));
        verify(mailFactory, never()).create(any(), anyInt(), any(), any(), any());
    }

    @Test
    void testSmtp_smtpLoi_errorChiCoTenLopKhongLoMatKhauHayHost() {
        FakeSender s = stubSender();
        s.fail = new org.springframework.mail.MailSendException("auth fail host smtp.example.org pw typed-pw");
        AdminMailTestResultDto r = service.testSmtp(smtpTest("typed-pw", "to@example.org"));
        assertFalse(r.isOk());
        assertEquals("MAIL_TEST_FAILED: MailSendException", r.getError());
        assertFalse(r.getError().contains("typed-pw"));
        assertFalse(r.getError().contains("smtp.example.org"));
        assertTrue(db.isEmpty());
    }

    @Test
    void testSmtp_matKhauDaLuuKhongGiaiMaDuoc_okFalseVoiMaLoi() {
        seedPassword();
        cipherBroken = true;
        stubSender();
        AdminMailTestResultDto r = service.testSmtp(smtpTest("", "to@example.org"));
        assertFalse(r.isOk());
        assertEquals("SETTING_CIPHER_FAILED", r.getError());
    }
}
