package com.file.service.filesharing.core.enums;

/** Ma ly do co dinh, name() duoc ghi vao notification_deliveries.errorMessage. Khong bao gio ghi message goc cua JavaMail. */
public enum EmailDeliveryReason {
    DISABLED,
    NOT_CONFIGURED,
    PASSWORD_UNDECRYPTABLE,
    CONNECTION,
    AUTH_FAILED,
    ADDRESS_REJECTED,
    TEMPLATE_ERROR
}
