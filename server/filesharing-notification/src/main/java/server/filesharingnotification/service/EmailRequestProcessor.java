package server.filesharingnotification.service;

import com.file.service.filesharing.core.enums.EmailDeliveryReason;
import com.file.service.filesharing.core.enums.EmailDeliveryResult;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
import com.file.service.filesharing.core.mail.MailSenderFactory;
import com.file.service.filesharing.core.setting.RuntimeSettings;
import com.file.service.filesharing.core.setting.SettingKey;
import jakarta.mail.AuthenticationFailedException;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.stereotype.Service;
import server.filesharingnotification.entity.dto.EmailSenderRequestDto;
import server.filesharingnotification.entity.dto.EmailType;

import java.util.UUID;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

/**
 * Xu ly mot message email theo co che cua wifi EmailRequestProcessor: validate, chong trung, bat/tat,
 * da cau hinh, mat khau doc duoc, gioi han toc do, gui, ghi lich su va phan loai loi.
 * Ly do ghi lich su luon la ma co dinh; khong bao gio dua message goc cua JavaMail (co the chua dia chi) vao log hay lich su.
 */
@Slf4j
@Service
public class EmailRequestProcessor {

    private static final long NANOS_PER_SECOND = 1_000_000_000L;
    private static final long NANOS_PER_MILLI = 1_000_000L;

    private final MailSenderFactory mailSenderFactory;
    private final RuntimeSettings settings;
    private final EmailService emailService;
    private final EmailDeliveryRecorder recorder;
    private final LongSupplier nanoClock;
    private final LongConsumer sleeper;

    private boolean sentBefore;
    private long lastSendNanos;

    @Autowired
    public EmailRequestProcessor(MailSenderFactory mailSenderFactory, RuntimeSettings settings,
                                 EmailService emailService, EmailDeliveryRecorder recorder) {
        this(mailSenderFactory, settings, emailService, recorder, System::nanoTime,
                EmailRequestProcessor::sleepMillis);
    }

    EmailRequestProcessor(MailSenderFactory mailSenderFactory, RuntimeSettings settings, EmailService emailService,
                          EmailDeliveryRecorder recorder, LongSupplier nanoClock, LongConsumer sleeper) {
        this.mailSenderFactory = mailSenderFactory;
        this.settings = settings;
        this.emailService = emailService;
        this.recorder = recorder;
        this.nanoClock = nanoClock;
        this.sleeper = sleeper;
    }

    // exception cua mail co the lap lai dia chi nguoi nhan nen chi log ten lop, khong gan cause
    @SuppressWarnings("java:S1166")
    /** Tra ket qua cho consumer ghi KPI; exception van nem ra cho error handler nhu cu. */
    public EmailDeliveryResult process(EmailSenderRequestDto input) {
        EmailRequestValidator.validate(input);
        EmailType type = input.getType() != null ? input.getType() : EmailType.DOWNLOAD_LINK;
        boolean hasKey = input.getDedupKey() != null && !input.getDedupKey().isBlank();
        String key = hasKey ? input.getDedupKey() : UUID.randomUUID().toString();
        if (hasKey && recorder.isSuccess(key)) {
            log.info("email already delivered, skipped dedupKey={}", key);
            return EmailDeliveryResult.SKIPPED;
        }
        if (!mailSenderFactory.isEnabled()) {
            finish(key, type, input, EmailDeliveryResult.SKIPPED, EmailDeliveryReason.DISABLED);
            return EmailDeliveryResult.SKIPPED;
        }
        if (!mailSenderFactory.isConfigured()) {
            finish(key, type, input, EmailDeliveryResult.SKIPPED, EmailDeliveryReason.NOT_CONFIGURED);
            return EmailDeliveryResult.SKIPPED;
        }
        if (!passwordReadable()) {
            finish(key, type, input, EmailDeliveryResult.FAILED, EmailDeliveryReason.PASSWORD_UNDECRYPTABLE);
            return EmailDeliveryResult.FAILED;
        }
        awaitSlot(mailSenderFactory.rateLimitPerSecond());
        try {
            send(type, input);
        } catch (MessagingException e) {
            throw reject(key, type, input, EmailDeliveryReason.ADDRESS_REJECTED, e);
        } catch (FileBusinessException e) {
            if (e.getErrorCode() == ErrorCode.SETTING_CIPHER_FAILED) {
                finish(key, type, input, EmailDeliveryResult.FAILED, EmailDeliveryReason.PASSWORD_UNDECRYPTABLE);
                return EmailDeliveryResult.FAILED;
            }
            throw reject(key, type, input, EmailDeliveryReason.TEMPLATE_ERROR, e);
        } catch (RuntimeException e) {
            EmailDeliveryReason permanent = permanentReason(e);
            if (permanent != null) {
                throw reject(key, type, input, permanent, e);
            }
            recorder.record(key, type.name(), input.getToEmail().trim(), EmailDeliveryResult.FAILED,
                    EmailDeliveryReason.CONNECTION);
            log.warn("email send failed, will retry dedupKey={} errorType={}", key, e.getClass().getSimpleName());
            throw new IllegalStateException(EmailDeliveryReason.CONNECTION.name());
        }
        recorder.record(key, type.name(), input.getToEmail().trim(), EmailDeliveryResult.SUCCESS, null);
        log.info("email sent dedupKey={}", key);
        return EmailDeliveryResult.SUCCESS;
    }

    private void send(EmailType type, EmailSenderRequestDto input) throws MessagingException {
        if (type == EmailType.GOOGLE_ACCOUNT_LINKED) {
            emailService.sendGoogleAccountLinkedEmail(input);
        } else {
            emailService.sendDownloadLinkViaEmail(input);
        }
    }

    // chi doc mat khau khi co username (cung dieu kien MailSenderFactory.create); loi khoa -> khong doc duoc
    private boolean passwordReadable() {
        if (settings.string(SettingKey.MAIL_USERNAME).isBlank()) {
            return true;
        }
        try {
            settings.secret(SettingKey.MAIL_PASSWORD);
            return true;
        } catch (FileBusinessException e) {
            if (e.getErrorCode() == ErrorCode.SETTING_CIPHER_FAILED) {
                return false;
            }
            throw e;
        }
    }

    private void finish(String key, EmailType type, EmailSenderRequestDto input, EmailDeliveryResult result,
                        EmailDeliveryReason reason) {
        recorder.record(key, type.name(), input.getToEmail().trim(), result, reason);
        log.warn("email not sent dedupKey={} result={} reason={}", key, result, reason);
    }

    private EmailRejectedException reject(String key, EmailType type, EmailSenderRequestDto input,
                                          EmailDeliveryReason reason, Exception error) {
        recorder.record(key, type.name(), input.getToEmail().trim(), EmailDeliveryResult.FAILED, reason);
        log.warn("email rejected dedupKey={} reason={} errorType={}", key, reason, error.getClass().getSimpleName());
        return new EmailRejectedException(reason.name());
    }

    /** Cho du khoang cach giua hai lan gui de khong vuot rateLimitPerSecond email moi giay. */
    private synchronized void awaitSlot(int rateLimitPerSecond) {
        if (sentBefore) {
            long waitNanos = lastSendNanos + NANOS_PER_SECOND / rateLimitPerSecond - nanoClock.getAsLong();
            if (waitNanos > 0) {
                sleeper.accept((waitNanos + NANOS_PER_MILLI - 1) / NANOS_PER_MILLI);
            }
        }
        lastSendNanos = nanoClock.getAsLong();
        sentBefore = true;
    }

    /** Ly do loi vinh vien (xac thuc sai, dia chi bi tu choi), hoac null neu co the thu lai. */
    static EmailDeliveryReason permanentReason(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof AuthenticationFailedException || t instanceof MailAuthenticationException) {
                return EmailDeliveryReason.AUTH_FAILED;
            }
            if (t instanceof SendFailedException sendFailed && sendFailed.getInvalidAddresses() != null
                    && sendFailed.getInvalidAddresses().length > 0) {
                return EmailDeliveryReason.ADDRESS_REJECTED;
            }
            if (t instanceof MailSendException mailSend) {
                for (Exception inner : mailSend.getMessageExceptions()) {
                    EmailDeliveryReason reason = permanentReason(inner);
                    if (reason != null) {
                        return reason;
                    }
                }
            }
        }
        return null;
    }

    private static void sleepMillis(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
