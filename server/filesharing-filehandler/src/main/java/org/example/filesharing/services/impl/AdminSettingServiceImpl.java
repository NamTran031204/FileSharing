package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.AuditLogEntity;
import com.file.service.filesharing.core.entity.models.SystemSettingEntity;
import com.file.service.filesharing.core.entity.models.auditlog.AuditChanges;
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
import com.file.service.filesharing.core.setting.SettingValidator;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import org.example.filesharing.entities.dtos.admin.AdminMailTestResultDto;
import org.example.filesharing.entities.dtos.admin.AdminSettingGroupDto;
import org.example.filesharing.entities.dtos.admin.AdminSettingItemDto;
import org.example.filesharing.entities.dtos.admin.AdminSettingUpdateRequestDto;
import org.example.filesharing.entities.dtos.admin.AdminSmtpConfigDto;
import org.example.filesharing.entities.dtos.admin.AdminSmtpTestDto;
import org.example.filesharing.entities.dtos.admin.AdminSmtpUpdateDto;
import org.example.filesharing.entities.models.UserEntity;
import org.example.filesharing.repositories.AuditLogRepo;
import org.example.filesharing.services.AdminSettingService;
import org.example.filesharing.services.AuditService;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminSettingServiceImpl implements AdminSettingService {

    private static final Pattern SMTP_HOST = Pattern.compile(
            "[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?)*");

    private final MongoTemplate mongoTemplate;
    private final RuntimeSettings runtimeSettings;
    private final SettingCipher settingCipher;
    private final AuditService auditService;
    private final AuditLogRepo auditLogRepo;
    private final MailSenderFactory mailSenderFactory;

    @Override
    public List<AdminSettingGroupDto> getAll() {
        Map<String, SystemSettingEntity> meta = loadMeta();
        List<AdminSettingGroupDto> out = new ArrayList<>();
        for (SettingGroup g : SettingGroup.values()) {
            out.add(AdminSettingGroupDto.builder().group(g.name()).readOnly(g.isFixed()).items(items(g, meta)).build());
        }
        return out;
    }

    @Override
    public List<AdminSettingItemDto> updateGroup(String group, AdminSettingUpdateRequestDto request, String requestOrigin) {
        SettingGroup g = parseGroup(group);
        requireWritable(g, g.name());
        Map<String, String> values = request == null || request.getValues() == null ? Map.of() : request.getValues();
        List<String> clear = request == null || request.getClear() == null ? List.of() : request.getClear();

        // gom thay doi truoc, loi thi chua ghi gi (value null = xoa override)
        Map<SettingKey, String> stored = new LinkedHashMap<>();
        Map<SettingKey, String> effective = new HashMap<>();
        for (String k : clear) {
            SettingKey key = keyInGroup(k, g);
            stored.put(key, null);
            if (!key.secret()) effective.put(key, key.defaultValue());
        }
        for (Map.Entry<String, String> e : values.entrySet()) {
            SettingKey key = keyInGroup(e.getKey(), g);
            if (key.secret()) {
                // de trong = giu nguyen; xoa chi qua clear
                if (e.getValue() == null || e.getValue().isBlank() || stored.containsKey(key)) continue;
                stored.put(key, settingCipher.encrypt(e.getValue()));
            } else {
                String v = SettingValidator.validate(key, e.getValue());
                stored.put(key, v.equals(key.defaultValue()) ? null : v);
                effective.put(key, v);
            }
        }
        checkCors(effective, requestOrigin);
        SettingValidator.validateCross(k -> k.secret() ? null : effective.getOrDefault(k, runtimeSettings.raw(k)));

        apply(stored, AuditAction.SETTING_UPDATED, g.name());
        return items(g, loadMeta());
    }

    @Override
    public AdminSettingItemDto reset(String key, String requestOrigin) {
        SettingKey k = SettingKey.of(key);
        if (k == null) throw unknown();
        requireWritable(k.group(), k.key());
        checkCors(Map.of(k, k.defaultValue()), requestOrigin);
        Map<SettingKey, String> stored = new LinkedHashMap<>();
        stored.put(k, null);
        apply(stored, AuditAction.SETTING_RESET, k.key());
        return toItem(k, loadMeta().get(k.key()));
    }

    @Override
    public AdminSmtpConfigDto getSmtp() {
        boolean hasPassword;
        boolean unreadable = false;
        try {
            hasPassword = !runtimeSettings.secret(SettingKey.MAIL_PASSWORD).isBlank();
        } catch (FileBusinessException e) {
            // khong giai ma duoc: chi bao co loi, khong tra gi khac
            hasPassword = false;
            unreadable = true;
        }
        return AdminSmtpConfigDto.builder()
                .enabled(runtimeSettings.boolValue(SettingKey.MAIL_ENABLED))
                .host(runtimeSettings.string(SettingKey.MAIL_HOST))
                .port(runtimeSettings.intValue(SettingKey.MAIL_PORT))
                .security(mailSenderFactory.security())
                .username(runtimeSettings.string(SettingKey.MAIL_USERNAME))
                .hasPassword(hasPassword)
                .passwordUnreadable(unreadable)
                .fromAddress(runtimeSettings.string(SettingKey.MAIL_FROM_ADDRESS))
                .fromDisplayName(runtimeSettings.string(SettingKey.MAIL_FROM_NAME))
                .rateLimitPerSecond(runtimeSettings.intValue(SettingKey.MAIL_RATE_LIMIT_PER_SECOND))
                .build();
    }

    @Override
    public AdminSmtpConfigDto updateSmtp(AdminSmtpUpdateDto request) {
        if (request == null) throw invalidField("host");
        if (request.getEnabled() == null) throw invalidField("enabled");
        String host = trim(request.getHost());
        String security = trim(request.getSecurity());
        String username = trim(request.getUsername());
        String fromAddress = trim(request.getFromAddress());
        checkSmtpConnection(host, request.getPort(), security, username, fromAddress);
        Integer rate = request.getRateLimitPerSecond();
        if (rate == null || rate < SettingKey.MAIL_RATE_LIMIT_PER_SECOND.min()
                || rate > SettingKey.MAIL_RATE_LIMIT_PER_SECOND.max()) {
            throw invalidField("rateLimitPerSecond");
        }
        String newPassword = request.getPassword();
        String encrypted = null;
        if (newPassword == null || newPassword.isBlank()) {
            // de trong = giu nguyen; chi bat buoc khi chua co mat khau hieu luc hoac mat khau da luu khong doc duoc
            boolean hasEffective;
            try {
                hasEffective = !runtimeSettings.secret(SettingKey.MAIL_PASSWORD).isBlank();
            } catch (FileBusinessException e) {
                hasEffective = false;
            }
            if (!hasEffective) throw new FileBusinessException(ErrorCode.SMTP_PASSWORD_REQUIRED);
        } else {
            encrypted = settingCipher.encrypt(newPassword);
        }
        String fromName = trim(request.getFromDisplayName());

        // moi kiem tra da xong, tu day moi gom thay doi; luon ghi mail.security, khong ghi mail.starttls
        Map<SettingKey, String> stored = new LinkedHashMap<>();
        stored.put(SettingKey.MAIL_ENABLED, String.valueOf(request.getEnabled()));
        stored.put(SettingKey.MAIL_HOST, host);
        stored.put(SettingKey.MAIL_PORT, String.valueOf(request.getPort()));
        stored.put(SettingKey.MAIL_SECURITY, security);
        stored.put(SettingKey.MAIL_USERNAME, username);
        if (encrypted != null) stored.put(SettingKey.MAIL_PASSWORD, encrypted);
        stored.put(SettingKey.MAIL_FROM_ADDRESS, fromAddress);
        stored.put(SettingKey.MAIL_FROM_NAME, fromName.isEmpty() ? null : fromName);
        stored.put(SettingKey.MAIL_RATE_LIMIT_PER_SECOND, String.valueOf(rate));
        apply(stored, AuditAction.SETTING_UPDATED, SettingGroup.MAIL.name());
        return getSmtp();
    }

    @Override
    public AdminMailTestResultDto testSmtp(AdminSmtpTestDto request) {
        if (request == null) throw invalidField("host");
        String host = trim(request.getHost());
        String security = trim(request.getSecurity());
        String username = trim(request.getUsername());
        String fromAddress = trim(request.getFromAddress());
        // kiem het truoc khi cham SMTP
        checkSmtpConnection(host, request.getPort(), security, username, fromAddress);
        String to = checkEmail(trim(request.getToEmail()), "toEmail");
        String fromName = trim(request.getFromDisplayName());
        if (fromName.isEmpty()) fromName = SettingKey.MAIL_FROM_NAME.defaultValue();

        long start = System.nanoTime();
        try {
            String password = request.getPassword();
            if (password == null || password.isBlank()) password = runtimeSettings.secret(SettingKey.MAIL_PASSWORD);
            JavaMailSenderImpl sender = mailSenderFactory.create(host, request.getPort(), security, username, password);
            MimeMessage m = sender.createMimeMessage();
            MimeMessageHelper h = new MimeMessageHelper(m, true, "UTF-8");
            h.setFrom(new InternetAddress(fromAddress, fromName, "UTF-8"));
            h.setTo(to);
            // thu co dinh, khong nhan noi dung tu nguoi dung
            h.setSubject("SMTP test");
            h.setText("SMTP test from File Sharing admin.", false);
            sender.send(m);
            return AdminMailTestResultDto.builder().ok(true).latencyMs(ms(start)).build();
        } catch (FileBusinessException e) {
            // loi cipher: chi tra ma loi
            return AdminMailTestResultDto.builder().ok(false).latencyMs(ms(start)).error(e.getErrorCode().name()).build();
        } catch (Exception e) {
            // chi ten lop exception, message co the chua host hoac user
            return AdminMailTestResultDto.builder().ok(false).latencyMs(ms(start))
                    .error(ErrorCode.MAIL_TEST_FAILED.name() + ": " + e.getClass().getSimpleName()).build();
        }
    }

    private static long ms(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }

    // dung chung cho luu va gui thu: loi gan ten truong cua form
    private void checkSmtpConnection(String host, Integer port, String security, String username, String fromAddress) {
        if (host.isEmpty() || host.length() > 255 || !SMTP_HOST.matcher(host).matches()) throw invalidField("host");
        if (port == null || port < SettingKey.MAIL_PORT.min() || port > SettingKey.MAIL_PORT.max()) {
            throw invalidField("port");
        }
        if (!SettingKey.MAIL_SECURITY.options().contains(security)) throw invalidField("security");
        if (username.isEmpty()) throw invalidField("username");
        checkEmail(fromAddress, "fromAddress");
    }

    // chan rong, CR/LF va dia chi sai de khong chen header
    private static String checkEmail(String value, String field) {
        try {
            if (value == null || value.isEmpty() || value.contains("\r") || value.contains("\n")) {
                throw new IllegalArgumentException();
            }
            InternetAddress a = new InternetAddress(value, true);
            a.validate();
            return a.getAddress();
        } catch (Exception e) {
            throw invalidField(field);
        }
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private static FileBusinessException invalidField(String field) {
        return new FileBusinessException(ErrorCode.SETTING_INVALID_VALUE,
                ErrorCode.SETTING_INVALID_VALUE.getMessage() + ": " + field);
    }

    // guard: danh sach origin moi phai chua Origin cua chinh request, neu khong SA tu khoa minh
    private void checkCors(Map<SettingKey, String> effective, String requestOrigin) {
        String list = effective.get(SettingKey.SECURITY_CORS_ALLOWED_ORIGINS);
        if (list == null) return;
        if (requestOrigin == null || !SettingValidator.splitList(list).contains(requestOrigin.trim())) {
            throw new FileBusinessException(ErrorCode.SETTING_INVALID_VALUE,
                    ErrorCode.SETTING_INVALID_VALUE.getMessage() + ": " + SettingKey.SECURITY_CORS_ALLOWED_ORIGINS.key());
        }
    }

    private void apply(Map<SettingKey, String> stored, AuditAction action, String targetId) {
        if (stored.isEmpty()) return;
        UserEntity actor = auditService.getCurrentUser();
        Map<String, Object> before = new LinkedHashMap<>();
        Map<String, Object> after = new LinkedHashMap<>();
        Instant now = Instant.now();
        for (Map.Entry<SettingKey, String> e : stored.entrySet()) {
            SettingKey k = e.getKey();
            // secret khong bao gio vao audit, chi ghi "changed"
            // key map trong Mongo khong duoc chua dau cham nen doi "." thanh "_" khi ghi audit
            String auditKey = k.key().replace('.', '_');
            before.put(auditKey, k.secret() ? "changed" : runtimeSettings.raw(k));
            after.put(auditKey, k.secret() ? "changed" : (e.getValue() == null ? k.defaultValue() : e.getValue()));
            if (e.getValue() == null) {
                mongoTemplate.remove(Query.query(Criteria.where("_id").is(k.key())), SystemSettingEntity.class);
            } else {
                mongoTemplate.save(SystemSettingEntity.builder().key(k.key()).value(e.getValue())
                        .updatedAt(now).updatedBy(actor.getUserId()).build());
            }
        }
        runtimeSettings.refresh();

        AuditLogEntity log = AuditLogEntity.builder()
                .actorId(actor.getUserId())
                .actorEmail(actor.getEmail())
                .actorType(AuditActorType.ADMIN)
                .action(action)
                .targetType(AuditTargetType.SETTING)
                .targetId(targetId)
                .targetName(targetId)
                .projectId(null)
                .changes(new AuditChanges(before, after))
                .timestamp(now)
                .build();
        log.setIsActive(true);
        log.setCreatedBy(actor.getUserId());
        log.setCreatedByEmail(actor.getEmail());
        auditLogRepo.save(log);
    }

    private List<AdminSettingItemDto> items(SettingGroup g, Map<String, SystemSettingEntity> meta) {
        return Arrays.stream(SettingKey.values()).filter(k -> k.group() == g)
                .map(k -> toItem(k, meta.get(k.key()))).toList();
    }

    private AdminSettingItemDto toItem(SettingKey k, SystemSettingEntity m) {
        // nhom khoa: isOverridden luon false nen khong lay metadata Mongo
        boolean overridden = runtimeSettings.isOverridden(k);
        return AdminSettingItemDto.builder()
                .key(k.key()).group(k.group().name()).type(k.type().name()).apply(k.apply().name())
                .secret(k.secret())
                .value(k.secret() ? null : runtimeSettings.raw(k))
                .maskedSet(k.secret() && (overridden || !runtimeSettings.raw(k).isBlank()))
                .defaultValue(k.secret() ? null : k.defaultValue())
                .overridden(overridden)
                .min(k.min()).max(k.max()).options(k.options())
                .updatedAt(overridden && m != null ? m.getUpdatedAt() : null)
                .updatedBy(overridden && m != null ? m.getUpdatedBy() : null)
                .build();
    }

    private Map<String, SystemSettingEntity> loadMeta() {
        return mongoTemplate.findAll(SystemSettingEntity.class).stream()
                .filter(e -> e.getKey() != null)
                .collect(Collectors.toMap(SystemSettingEntity::getKey, e -> e, (a, b) -> a));
    }

    private SettingGroup parseGroup(String group) {
        try {
            return SettingGroup.valueOf(group == null ? "" : group.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw unknown();
        }
    }

    private SettingKey keyInGroup(String key, SettingGroup g) {
        SettingKey k = key == null ? null : SettingKey.of(key);
        if (k == null || k.group() != g) throw unknown();
        return k;
    }

    // nhom khoa nam trong FixedSettings (core), admin chi doc; tu choi truoc moi thao tac ghi/audit
    private static void requireWritable(SettingGroup g, String target) {
        if (g.isFixed()) {
            throw new FileBusinessException(ErrorCode.SETTING_READ_ONLY,
                    ErrorCode.SETTING_READ_ONLY.getMessage() + ": " + target);
        }
    }

    private static FileBusinessException unknown() {
        return new FileBusinessException(ErrorCode.SETTING_UNKNOWN_KEY);
    }
}
