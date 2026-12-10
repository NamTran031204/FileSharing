package com.file.service.filesharing.core.mail;

import com.file.service.filesharing.core.setting.RuntimeSettings;
import com.file.service.filesharing.core.setting.SettingKey;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import java.util.Properties;

/**
 * Dung JavaMailSender tu setting nhom MAIL moi lan goi (re), nen doi setting co hieu luc ngay.
 * Lop nay can spring-boot-starter-mail (optional trong core); chi duoc nap khi co lib (xem MailAutoConfiguration).
 */
public class MailSenderFactory {

    private final RuntimeSettings settings;

    public MailSenderFactory(RuntimeSettings settings) {
        this.settings = settings;
    }

    public JavaMailSenderImpl create() {
        String user = settings.string(SettingKey.MAIL_USERNAME);
        // chi doc mat khau khi co username
        String password = user.isBlank() ? null : settings.secret(SettingKey.MAIL_PASSWORD);
        return create(settings.string(SettingKey.MAIL_HOST), settings.intValue(SettingKey.MAIL_PORT),
                security(), user, password);
    }

    /** dung sender theo tham so truyen vao (gui thu chua luu); auth va timeout van lay tu setting */
    public JavaMailSenderImpl create(String host, int port, String security, String username, String password) {
        JavaMailSenderImpl s = new JavaMailSenderImpl();
        s.setHost(host);
        s.setPort(port);
        s.setDefaultEncoding("UTF-8");
        if (username != null && !username.isBlank()) {
            s.setUsername(username);
            s.setPassword(password);
        }
        Properties p = s.getJavaMailProperties();
        p.put("mail.smtp.auth", String.valueOf(settings.boolValue(SettingKey.MAIL_AUTH)));
        if ("SSL".equals(security)) {
            p.put("mail.smtp.ssl.enable", "true");
        } else if ("NONE".equals(security)) {
            p.put("mail.smtp.starttls.enable", "false");
        } else {
            // STARTTLS va moi gia tri la: bat buoc STARTTLS, khong ha ve plaintext
            p.put("mail.smtp.starttls.enable", "true");
            p.put("mail.smtp.starttls.required", "true");
        }
        p.put("mail.smtp.connectiontimeout", String.valueOf(settings.duration(SettingKey.MAIL_CONNECTION_TIMEOUT).toMillis()));
        p.put("mail.smtp.timeout", String.valueOf(settings.duration(SettingKey.MAIL_TIMEOUT).toMillis()));
        p.put("mail.smtp.writetimeout", String.valueOf(settings.duration(SettingKey.MAIL_WRITE_TIMEOUT).toMillis()));
        p.put("mail.smtp.ssl.checkserveridentity", "true");
        return s;
    }

    /** kieu bao mat hieu luc: override mail.security thang, khong co thi suy tu mail.starttls cu */
    public String security() {
        if (settings.isOverridden(SettingKey.MAIL_SECURITY)) return settings.string(SettingKey.MAIL_SECURITY);
        return settings.boolValue(SettingKey.MAIL_STARTTLS) ? "STARTTLS" : "NONE";
    }

    public boolean isEnabled() {
        return settings.boolValue(SettingKey.MAIL_ENABLED);
    }

    /** gioi han so email moi giay; gia tri < 1 thi dung mac dinh 5 */
    public int rateLimitPerSecond() {
        int v = settings.intValue(SettingKey.MAIL_RATE_LIMIT_PER_SECOND);
        return v < 1 ? 5 : v;
    }

    /** du de gui: co host, co dia chi gui, va co username khi bat auth */
    public boolean isConfigured() {
        if (settings.string(SettingKey.MAIL_HOST).isBlank() || fromAddress().isBlank()) return false;
        return !settings.boolValue(SettingKey.MAIL_AUTH) || !settings.string(SettingKey.MAIL_USERNAME).isBlank();
    }

    public String fromAddress() {
        return settings.string(SettingKey.MAIL_FROM_ADDRESS);
    }

    public String fromName() {
        return settings.string(SettingKey.MAIL_FROM_NAME);
    }
}
