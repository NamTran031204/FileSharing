package server.filesharingnotification.service;

import server.filesharingnotification.entity.dto.EmailSenderRequestDto;

import java.util.regex.Pattern;

/** Kiem goi email; message loi chi neu ten truong, khong kem noi dung. */
public final class EmailRequestValidator {

    private static final Pattern ADDRESS = Pattern.compile("[^@\\s]+@[^@\\s.]+(\\.[^@\\s.]+)+");

    private EmailRequestValidator() {
    }

    public static boolean isValidAddress(String address) {
        return address != null && ADDRESS.matcher(address.trim()).matches();
    }

    public static void validate(EmailSenderRequestDto request) {
        if (request == null) {
            throw new InvalidEmailException("email request is empty");
        }
        if (!isValidAddress(request.getToEmail())) {
            throw new InvalidEmailException("toEmail is invalid");
        }
    }
}
