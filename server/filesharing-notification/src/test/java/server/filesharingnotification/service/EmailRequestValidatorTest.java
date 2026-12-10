package server.filesharingnotification.service;

import org.junit.jupiter.api.Test;
import server.filesharingnotification.entity.dto.EmailSenderRequestDto;

import static org.junit.jupiter.api.Assertions.*;

class EmailRequestValidatorTest {

    EmailSenderRequestDto dto(String to) {
        EmailSenderRequestDto d = new EmailSenderRequestDto();
        d.setToEmail(to);
        return d;
    }

    @Test
    void messageNull_invalid() {
        assertThrows(InvalidEmailException.class, () -> EmailRequestValidator.validate(null));
    }

    @Test
    void toEmailSai_invalid_messageKhongChuaDiaChi() {
        InvalidEmailException e = assertThrows(InvalidEmailException.class,
                () -> EmailRequestValidator.validate(dto("khong-hop-le")));
        assertFalse(e.getMessage().contains("khong-hop-le"));
    }

    @Test
    void toEmailRongHoacNull_invalid() {
        assertThrows(InvalidEmailException.class, () -> EmailRequestValidator.validate(dto(" ")));
        assertThrows(InvalidEmailException.class, () -> EmailRequestValidator.validate(dto(null)));
    }

    @Test
    void toEmailDung_ok() {
        assertDoesNotThrow(() -> EmailRequestValidator.validate(dto(" bob@example.com ")));
    }
}
