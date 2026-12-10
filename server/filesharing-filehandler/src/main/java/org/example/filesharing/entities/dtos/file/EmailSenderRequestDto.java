package org.example.filesharing.entities.dtos.file;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;
import com.file.service.filesharing.core.enums.objectPermission.ObjectPermission;
import org.example.filesharing.enums.EmailType;

import java.util.List;

@Data
public class EmailSenderRequestDto {
    @JsonIgnore
    private String fromUser;

    @NotNull
    @NotBlank
    @Email
    private String toEmail;

    private List<ObjectPermission> objectPermission;

    private String uploadLink;

    private String objectName;

    @JsonIgnore
    private String shareToken;

    // null = DOWNLOAD_LINK (hanh vi cu, giu tuong thich nguoc)
    private EmailType type;

    /** vi | en; null thi producer tu dat theo Accept-Language cua request */
    private String locale;

    /** khoa chong gui trung; luon do EmailProducer sinh, gia tri client gui len bi bo (khong @JsonIgnore vi phai di qua Kafka) */
    private String dedupKey;

}
