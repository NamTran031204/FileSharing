package com.file.service.filesharing.core.mail;

import com.file.service.filesharing.core.setting.RuntimeSettings;
import com.file.service.filesharing.core.setting.SettingKey;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MailSenderFactoryTest {

    // gia tri setting gia lap, doi map = doi setting ngay o lan goi ke tiep
    final Map<SettingKey, String> values = new HashMap<>();
    final RuntimeSettings settings = mock(RuntimeSettings.class);
    final MailSenderFactory factory = new MailSenderFactory(settings);

    @BeforeEach
    void setUp() {
        values.put(SettingKey.MAIL_ENABLED, "true");
        values.put(SettingKey.MAIL_RATE_LIMIT_PER_SECOND, "5");
        values.put(SettingKey.MAIL_HOST, "smtp.example.com");
        values.put(SettingKey.MAIL_PORT, "587");
        values.put(SettingKey.MAIL_USERNAME, "user@example.com");
        values.put(SettingKey.MAIL_PASSWORD, "pw");
        values.put(SettingKey.MAIL_AUTH, "true");
        values.put(SettingKey.MAIL_STARTTLS, "true");
        values.put(SettingKey.MAIL_FROM_ADDRESS, "noreply@example.com");
        when(settings.string(any())).thenAnswer(i -> values.get((SettingKey) i.getArgument(0)));
        when(settings.secret(any())).thenAnswer(i -> values.get((SettingKey) i.getArgument(0)));
        when(settings.boolValue(any())).thenAnswer(i -> Boolean.parseBoolean(values.get((SettingKey) i.getArgument(0))));
        when(settings.intValue(any())).thenAnswer(i -> Integer.parseInt(values.get((SettingKey) i.getArgument(0))));
        when(settings.duration(any())).thenReturn(Duration.ofSeconds(10));
    }

    @Test
    void doiSettingCoHieuLucOLanGoiKeTiep() {
        assertTrue(factory.isEnabled());
        assertEquals(5, factory.rateLimitPerSecond());

        values.put(SettingKey.MAIL_ENABLED, "false");
        values.put(SettingKey.MAIL_RATE_LIMIT_PER_SECOND, "2");

        assertFalse(factory.isEnabled());
        assertEquals(2, factory.rateLimitPerSecond());
    }

    @Test
    void rateLimitDuoiMotThiDungMacDinh() {
        values.put(SettingKey.MAIL_RATE_LIMIT_PER_SECOND, "0");
        assertEquals(5, factory.rateLimitPerSecond());
    }

    @Test
    void daCauHinh_khiDuHostDiaChiVaUsername() {
        assertTrue(factory.isConfigured());
    }

    @Test
    void chuaCauHinh_khiThieuHost() {
        values.put(SettingKey.MAIL_HOST, " ");
        assertFalse(factory.isConfigured());
    }

    @Test
    void chuaCauHinh_khiThieuDiaChiGui() {
        values.put(SettingKey.MAIL_FROM_ADDRESS, "");
        assertFalse(factory.isConfigured());
    }

    @Test
    void chuaCauHinh_khiAuthBatMaThieuUsername() {
        values.put(SettingKey.MAIL_USERNAME, "");
        assertFalse(factory.isConfigured());
    }

    @Test
    void daCauHinh_khiTatAuthVaThieuUsername() {
        values.put(SettingKey.MAIL_AUTH, "false");
        values.put(SettingKey.MAIL_USERNAME, "");
        assertTrue(factory.isConfigured());
    }

    private java.util.Properties propsWithSecurity(String security) {
        when(settings.isOverridden(SettingKey.MAIL_SECURITY)).thenReturn(true);
        values.put(SettingKey.MAIL_SECURITY, security);
        return factory.create().getJavaMailProperties();
    }

    @Test
    void security_SSL_batSslKhongBatStarttls() {
        var p = propsWithSecurity("SSL");
        assertEquals("true", p.getProperty("mail.smtp.ssl.enable"));
        assertNull(p.getProperty("mail.smtp.starttls.enable"));
        assertNull(p.getProperty("mail.smtp.starttls.required"));
    }

    @Test
    void security_STARTTLS_batBatBuoc() {
        var p = propsWithSecurity("STARTTLS");
        assertEquals("true", p.getProperty("mail.smtp.starttls.enable"));
        assertEquals("true", p.getProperty("mail.smtp.starttls.required"));
        assertNull(p.getProperty("mail.smtp.ssl.enable"));
    }

    @Test
    void security_NONE_khongBatMaHoa() {
        var p = propsWithSecurity("NONE");
        assertEquals("false", p.getProperty("mail.smtp.starttls.enable"));
        assertNull(p.getProperty("mail.smtp.starttls.required"));
        assertNull(p.getProperty("mail.smtp.ssl.enable"));
    }

    @Test
    void security_giaTriLa_khongHaVePlaintext() {
        var p = propsWithSecurity("TLS");
        assertEquals("true", p.getProperty("mail.smtp.starttls.required"));
    }

    @Test
    void security_khongOverride_suyTuStarttlsCu() {
        values.put(SettingKey.MAIL_STARTTLS, "true");
        assertEquals("STARTTLS", factory.security());
        values.put(SettingKey.MAIL_STARTTLS, "false");
        assertEquals("NONE", factory.security());
        assertEquals("false", factory.create().getJavaMailProperties().getProperty("mail.smtp.starttls.enable"));
    }

    @Test
    void createVoiThamSo_dungHostPortUserPassword() {
        var s = factory.create("h.example.org", 465, "SSL", "u@example.org", "secret");
        assertEquals("h.example.org", s.getHost());
        assertEquals(465, s.getPort());
        assertEquals("u@example.org", s.getUsername());
        assertEquals("secret", s.getPassword());
        assertEquals("true", s.getJavaMailProperties().getProperty("mail.smtp.ssl.enable"));
    }

    @Test
    void create_batKiemTraTenMayChu() {
        assertEquals("true", factory.create().getJavaMailProperties().getProperty("mail.smtp.ssl.checkserveridentity"));
    }
}
