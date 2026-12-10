package server.filesharingnotification.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.file.service.filesharing.core.entity.models.NotificationDeliveryEntity;
import com.file.service.filesharing.core.enums.EmailDeliveryReason;
import com.file.service.filesharing.core.enums.EmailDeliveryResult;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
import com.file.service.filesharing.core.mail.MailSenderFactory;
import com.file.service.filesharing.core.setting.RuntimeSettings;
import com.file.service.filesharing.core.setting.SettingKey;
import jakarta.mail.MessagingException;
import jakarta.mail.SendFailedException;
import jakarta.mail.internet.InternetAddress;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailAuthenticationException;
import org.springframework.mail.MailSendException;
import org.springframework.mail.MailParseException;
import server.filesharingnotification.entity.dto.EmailSenderRequestDto;
import server.filesharingnotification.entity.dto.EmailType;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

class EmailRequestProcessorTest {

    static final String TO = "bob@example.com";

    MailSenderFactory factory = mock(MailSenderFactory.class);
    RuntimeSettings settings = mock(RuntimeSettings.class);
    EmailService emailService = mock(EmailService.class);
    EmailDeliveryRecorder recorder = mock(EmailDeliveryRecorder.class);
    AtomicLong clock = new AtomicLong();
    List<Long> sleeps = new ArrayList<>();
    EmailRequestProcessor processor = new EmailRequestProcessor(factory, settings, emailService, recorder,
            clock::get, ms -> {
                sleeps.add(ms);
                clock.addAndGet(ms * 1_000_000L);
            });

    @BeforeEach
    void setUp() {
        when(factory.isEnabled()).thenReturn(true);
        when(factory.isConfigured()).thenReturn(true);
        when(factory.rateLimitPerSecond()).thenReturn(5);
        when(settings.string(SettingKey.MAIL_USERNAME)).thenReturn("user@example.com");
    }

    EmailSenderRequestDto dto(String key) {
        EmailSenderRequestDto d = new EmailSenderRequestDto();
        d.setToEmail(TO);
        d.setDedupKey(key);
        d.setType(EmailType.DOWNLOAD_LINK);
        return d;
    }

    @Test
    void daSuccess_boQuaKhongGuiKhongGhi() throws Exception {
        when(recorder.isSuccess("k1")).thenReturn(true);

        processor.process(dto("k1"));

        verifyNoInteractions(emailService);
        verify(recorder, never()).record(any(), any(), any(), any(), any());
    }

    @Test
    void haiMessageCungKey_chiGuiMotLan() throws Exception {
        boolean[] delivered = {false};
        when(recorder.isSuccess("k1")).thenAnswer(i -> delivered[0]);
        doAnswer(i -> {
            if (i.getArgument(3) == EmailDeliveryResult.SUCCESS) delivered[0] = true;
            return null;
        }).when(recorder).record(any(), any(), any(), any(), any());

        processor.process(dto("k1"));
        processor.process(dto("k1"));

        verify(emailService, times(1)).sendDownloadLinkViaEmail(any());
        verify(recorder, times(1)).record(eq("k1"), eq("DOWNLOAD_LINK"), eq(TO), eq(EmailDeliveryResult.SUCCESS),
                isNull());
    }

    @Test
    void tat_skippedKhongKetNoiSmtp() throws Exception {
        when(factory.isEnabled()).thenReturn(false);

        assertDoesNotThrow(() -> processor.process(dto("k1")));

        verifyNoInteractions(emailService);
        verify(recorder).record("k1", "DOWNLOAD_LINK", TO, EmailDeliveryResult.SKIPPED, EmailDeliveryReason.DISABLED);
    }

    @Test
    void chuaCauHinh_skipped() throws Exception {
        when(factory.isConfigured()).thenReturn(false);

        assertDoesNotThrow(() -> processor.process(dto("k1")));

        verifyNoInteractions(emailService);
        verify(recorder).record("k1", "DOWNLOAD_LINK", TO, EmailDeliveryResult.SKIPPED,
                EmailDeliveryReason.NOT_CONFIGURED);
    }

    @Test
    void matKhauKhongGiaiMaDuoc_failedKhongNem() throws Exception {
        when(settings.secret(SettingKey.MAIL_PASSWORD))
                .thenThrow(new FileBusinessException(ErrorCode.SETTING_CIPHER_FAILED));

        assertDoesNotThrow(() -> processor.process(dto("k1")));

        verifyNoInteractions(emailService);
        verify(recorder).record("k1", "DOWNLOAD_LINK", TO, EmailDeliveryResult.FAILED,
                EmailDeliveryReason.PASSWORD_UNDECRYPTABLE);
    }

    @Test
    void khongCoUsername_khongDocMatKhau() throws Exception {
        when(settings.string(SettingKey.MAIL_USERNAME)).thenReturn("");

        processor.process(dto("k1"));

        verify(settings, never()).secret(any());
        verify(emailService).sendDownloadLinkViaEmail(any());
    }

    @Test
    void suaMatKhauLoiTrongKhiGui_vanGhiPasswordUndecryptable() throws Exception {
        doThrow(new FileBusinessException(ErrorCode.SETTING_CIPHER_FAILED)).when(emailService)
                .sendDownloadLinkViaEmail(any());

        assertDoesNotThrow(() -> processor.process(dto("k1")));

        verify(recorder).record("k1", "DOWNLOAD_LINK", TO, EmailDeliveryResult.FAILED,
                EmailDeliveryReason.PASSWORD_UNDECRYPTABLE);
    }

    @Test
    void saiXacThuc_rejectedGhiAuthFailed() throws Exception {
        doThrow(new MailAuthenticationException("auth failed")).when(emailService).sendDownloadLinkViaEmail(any());

        EmailRejectedException e = assertThrows(EmailRejectedException.class, () -> processor.process(dto("k1")));

        assertEquals("AUTH_FAILED", e.getMessage());
        verify(recorder).record("k1", "DOWNLOAD_LINK", TO, EmailDeliveryResult.FAILED,
                EmailDeliveryReason.AUTH_FAILED);
    }

    @Test
    void diaChiBiTuChoi_trongMailSendException_rejected() throws Exception {
        SendFailedException invalid = new SendFailedException("rejected", null, null, null,
                new InternetAddress[]{new InternetAddress(TO)});
        doThrow(new MailSendException(Map.of("msg", invalid))).when(emailService).sendDownloadLinkViaEmail(any());

        assertThrows(EmailRejectedException.class, () -> processor.process(dto("k1")));

        verify(recorder).record("k1", "DOWNLOAD_LINK", TO, EmailDeliveryResult.FAILED,
                EmailDeliveryReason.ADDRESS_REJECTED);
    }

    @Test
    void loiDungMessage_rejectedGhiAddressRejected() throws Exception {
        doThrow(new MessagingException("bad")).when(emailService).sendDownloadLinkViaEmail(any());

        assertThrows(EmailRejectedException.class, () -> processor.process(dto("k1")));

        verify(recorder).record("k1", "DOWNLOAD_LINK", TO, EmailDeliveryResult.FAILED,
                EmailDeliveryReason.ADDRESS_REJECTED);
    }

    @Test
    void loiTemplate_rejectedGhiTemplateError() throws Exception {
        doThrow(new FileBusinessException(ErrorCode.EMAIL_TEMPLATE_INVALID)).when(emailService)
                .sendDownloadLinkViaEmail(any());

        assertThrows(EmailRejectedException.class, () -> processor.process(dto("k1")));

        verify(recorder).record("k1", "DOWNLOAD_LINK", TO, EmailDeliveryResult.FAILED,
                EmailDeliveryReason.TEMPLATE_ERROR);
    }

    @Test
    void loiTamThoi_nemIllegalStateGhiConnection() throws Exception {
        doThrow(new MailSendException("connect timed out")).when(emailService).sendDownloadLinkViaEmail(any());

        IllegalStateException e = assertThrows(IllegalStateException.class, () -> processor.process(dto("k1")));

        assertEquals("CONNECTION", e.getMessage());
        verify(recorder).record("k1", "DOWNLOAD_LINK", TO, EmailDeliveryResult.FAILED,
                EmailDeliveryReason.CONNECTION);
    }

    @Test
    void googleLinked_goiDungHam() throws Exception {
        EmailSenderRequestDto d = dto("k1");
        d.setType(EmailType.GOOGLE_ACCOUNT_LINKED);

        processor.process(d);

        verify(emailService).sendGoogleAccountLinkedEmail(d);
        verify(emailService, never()).sendDownloadLinkViaEmail(any());
    }

    @Test
    void khongCoDedupKeyVaType_vanGuiGhiKeyMoi() throws Exception {
        EmailSenderRequestDto d = dto(null);
        d.setType(null);

        assertDoesNotThrow(() -> processor.process(d));

        verify(recorder, never()).isSuccess(any());
        verify(emailService).sendDownloadLinkViaEmail(d);
        verify(recorder).record(anyString(), eq("DOWNLOAD_LINK"), eq(TO), eq(EmailDeliveryResult.SUCCESS), isNull());
    }

    @Test
    void toEmailSai_invalidKhongGhiKhongGui() {
        EmailSenderRequestDto d = dto("k1");
        d.setToEmail("khong-hop-le");

        assertThrows(InvalidEmailException.class, () -> processor.process(d));

        verifyNoInteractions(emailService, recorder);
    }

    @Test
    void messageNull_invalid() {
        assertThrows(InvalidEmailException.class, () -> processor.process(null));
    }

    @Test
    void rateLimitHaiMoiGiay_cachNhauToiThieu500ms() throws Exception {
        when(factory.rateLimitPerSecond()).thenReturn(2);
        List<Long> sendTimes = new ArrayList<>();
        doAnswer(i -> {
            sendTimes.add(clock.get());
            return null;
        }).when(emailService).sendDownloadLinkViaEmail(any());

        for (int i = 0; i < 10; i++) {
            processor.process(dto("k" + i));
        }

        assertEquals(9, sleeps.size());
        assertEquals(9 * 500L, sleeps.stream().mapToLong(Long::longValue).sum());
        for (int i = 1; i < sendTimes.size(); i++) {
            assertTrue(sendTimes.get(i) - sendTimes.get(i - 1) >= 500_000_000L);
        }
    }

    @Test
    void loiGating_khongTieuSlotRateLimit() throws Exception {
        when(factory.isEnabled()).thenReturn(false);

        processor.process(dto("k1"));
        processor.process(dto("k2"));

        assertTrue(sleeps.isEmpty());
    }

    @Test
    void permanentReason_phanLoaiDung() {
        assertEquals(EmailDeliveryReason.AUTH_FAILED,
                EmailRequestProcessor.permanentReason(new MailAuthenticationException("x")));
        assertNull(EmailRequestProcessor.permanentReason(new MailSendException("timeout")));
        assertNull(EmailRequestProcessor.permanentReason(new MailParseException("x")));
        assertNull(EmailRequestProcessor.permanentReason(new RuntimeException("x")));
    }

    // AC-11: dia chi chi nam o truong toEmail, log va errorMessage khong chua dia chi, mat khau, message goc
    @Test
    void duongLoi_logKhongChuaDiaChiMatKhauHayMessageGoc() throws Exception {
        Logger processorLog = (Logger) LoggerFactory.getLogger(EmailRequestProcessor.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        processorLog.addAppender(appender);
        try {
            doThrow(new MailAuthenticationException("auth failed for " + TO + " password=Secret123"))
                    .when(emailService).sendDownloadLinkViaEmail(any());

            assertThrows(EmailRejectedException.class, () -> processor.process(dto("k1")));

            assertFalse(appender.list.isEmpty());
            for (ILoggingEvent event : appender.list) {
                String text = event.getFormattedMessage() + event.getThrowableProxy();
                assertFalse(text.contains(TO), text);
                assertFalse(text.contains("Secret123"), text);
                assertFalse(text.contains("auth failed for"), text);
            }
            verify(recorder).record(eq("k1"), eq("DOWNLOAD_LINK"), eq(TO), eq(EmailDeliveryResult.FAILED),
                    eq(EmailDeliveryReason.AUTH_FAILED));
            assertFalse(EmailDeliveryReason.AUTH_FAILED.name().contains("@"));
        } finally {
            processorLog.detachAppender(appender);
        }
    }

    @Test
    void entityLichSuChiCoCacTruongDaChot() {
        Set<String> fields = Arrays.stream(NotificationDeliveryEntity.class.getDeclaredFields())
                .map(Field::getName).collect(Collectors.toSet());
        assertEquals(Set.of("id", "notificationId", "userId", "eventType", "channel", "result", "errorMessage",
                "dedupKey", "sentAt", "toEmail"), fields);
    }
}
