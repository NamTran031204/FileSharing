package com.file.service.filesharing.core.exceptions;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    SUCCESS("200", "Successful", HttpStatus.OK),

    BAD_REQUEST("400", "Bad request", HttpStatus.BAD_REQUEST),
    UNAUTHORIZED("401", "Unauthorized", HttpStatus.UNAUTHORIZED),
    FORBIDDEN("403", "Forbidden", HttpStatus.FORBIDDEN),
    NOT_FOUND("404", "Resource not found", HttpStatus.NOT_FOUND),
    INTERNAL_SERVER_ERROR("500", "Internal server error", HttpStatus.INTERNAL_SERVER_ERROR),
    VALIDATION_ERROR("510", "Validation Error", HttpStatus.INTERNAL_SERVER_ERROR),

    DOCKER_ERROR("5001", "Docker container error", HttpStatus.INTERNAL_SERVER_ERROR),
    DOCKER_BUILD_FAILED("5002", "Failed to build Docker image", HttpStatus.INTERNAL_SERVER_ERROR),

    FILE_ERROR("5100", "File error", HttpStatus.INTERNAL_SERVER_ERROR),
    FILE_NOT_FOUND("5101", "File not found", HttpStatus.NOT_FOUND),
    FILE_READ_ERROR("5102", "Failed to read file", HttpStatus.INTERNAL_SERVER_ERROR),
    FILE_OBJECT_NAME_CANNOT_BE_EMPTY("5103", "File name cannot be empty", HttpStatus.BAD_REQUEST),
    FILE_PERMISSION_ERROR("5104", "File permission Error", HttpStatus.FORBIDDEN),
    USER_ERROR("5201", "User Error", HttpStatus.INTERNAL_SERVER_ERROR),
    USER_PASSWORD_NOT_VALID("5202", "User password not valid", HttpStatus.FORBIDDEN),
    USER_NOT_FOUND("5203", "User not found", HttpStatus.NOT_FOUND),
    USER_EMAIL_NOT_VERIFY("5204", "User email not verified", HttpStatus.BAD_REQUEST),
    USER_NOT_AUTHENTICATED("5205", "User not authenticated", HttpStatus.UNAUTHORIZED),
    GOOGLE_TOKEN_INVALID("5206", "Google token invalid or expired", HttpStatus.UNAUTHORIZED),
    USER_ALREADY_EXISTS("5207", "User already exists", HttpStatus.BAD_REQUEST),
    CSRF_INVALID("5208", "Invalid CSRF token", HttpStatus.FORBIDDEN),

    PROJECT_NOT_FOUND("5301", "Project not found", HttpStatus.NOT_FOUND),
    FOLDER_NOT_FOUND("5401", "Folder not found", HttpStatus.NOT_FOUND),
    FOLDER_ALREADY_EXISTS("5402", "Folder already exists", HttpStatus.BAD_REQUEST),
    FOLDER_CIRCULAR_REFERENCE("5403", "Circular reference detected in folder structure", HttpStatus.BAD_REQUEST),
    FOLDER_PARENT_NOT_FOUND("5404", "Parent folder not found", HttpStatus.NOT_FOUND),
    FOLDER_NOT_IN_TRASH("5405", "Folder is not in trash", HttpStatus.BAD_REQUEST),
    FOLDER_DOWNLOAD_TOO_LARGE("5406", "Folder is too large to download at once", HttpStatus.BAD_REQUEST),
    FOLDER_DOWNLOAD_BUSY("5407", "Too many folder downloads in progress", HttpStatus.TOO_MANY_REQUESTS),
    ASSET_NAME_CONFLICT("5408", "A file with the same name already exists", HttpStatus.CONFLICT),
    ASSET_PROCESSING("5409", "File is still being processed", HttpStatus.CONFLICT),

    SESSION_NOT_FOUND("5501", "Upload session not found", HttpStatus.NOT_FOUND),
    UPLOAD_INCOMPLETE("5502", "Upload is incomplete", HttpStatus.BAD_REQUEST),
    SIZE_MISMATCH("5503", "Uploaded size does not match declared size", HttpStatus.BAD_REQUEST),
    CHECKSUM_MISMATCH("5504", "Part checksum mismatch", HttpStatus.BAD_REQUEST),
    SESSION_INVALID_STATE("5505", "Upload session is not in a valid state", HttpStatus.CONFLICT),
    SESSION_LIMIT_EXCEEDED("5506", "Too many concurrent upload sessions", HttpStatus.TOO_MANY_REQUESTS),
    FILE_NOT_READY("5507", "File is not ready for download", HttpStatus.CONFLICT),

    PROOF_LINK_INVALID("5601", "Proof link is invalid", HttpStatus.NOT_FOUND),
    PROOF_LINK_EXPIRED("5602", "Proof link has expired", HttpStatus.GONE),
    PROOF_SESSION_INVALID("5603", "Proof session is invalid", HttpStatus.FORBIDDEN),
    PROOF_ALREADY_SUBMITTED("5604", "Proof selection already submitted", HttpStatus.CONFLICT),
    PROOF_ASSET_NOT_IN_FOLDER("5605", "Asset does not belong to the proof folder", HttpStatus.BAD_REQUEST),

    ACCESS_DENIED("5701", "Access denied", HttpStatus.FORBIDDEN),
    ACTION_NOT_ALLOWED("5702", "Action not allowed", HttpStatus.FORBIDDEN),
    LINK_EXPIRED("5703", "Link has expired", HttpStatus.GONE),

    // Trang quan tri SA: tai khoan, setting, email template, node
    ADMIN_SELF_ACTION_FORBIDDEN("5801", "Admin cannot perform this action on own account", HttpStatus.BAD_REQUEST),
    ADMIN_LAST_SA("5802", "Cannot remove the last system administrator", HttpStatus.CONFLICT),
    SETTING_UNKNOWN_KEY("5803", "Unknown setting key", HttpStatus.BAD_REQUEST),
    SETTING_INVALID_VALUE("5804", "Invalid setting value", HttpStatus.BAD_REQUEST),
    SETTING_CIPHER_FAILED("5805", "Setting cipher failed", HttpStatus.INTERNAL_SERVER_ERROR),
    EMAIL_TEMPLATE_INVALID("5806", "Email template is invalid", HttpStatus.BAD_REQUEST),
    MAIL_TEST_FAILED("5807", "Mail test failed", HttpStatus.BAD_GATEWAY),
    NODE_NOT_FOUND("5808", "Node not found", HttpStatus.NOT_FOUND),
    SETTING_READ_ONLY("5809", "Setting group is read-only", HttpStatus.BAD_REQUEST),
    ADMIN_ROLE_NOT_FOUND("5810", "Admin role not found", HttpStatus.NOT_FOUND),
    ADMIN_ROLE_CODE_DUPLICATE("5811", "Admin role code already exists", HttpStatus.CONFLICT),
    ADMIN_ROLE_IN_USE("5812", "Admin role is still assigned to users", HttpStatus.CONFLICT),
    ADMIN_PERMISSION_UNKNOWN("5813", "Unknown admin permission", HttpStatus.BAD_REQUEST),
    ADMIN_PERMISSION_ESCALATION("5814", "Cannot grant or revoke permission beyond own permissions", HttpStatus.FORBIDDEN),
    ADMIN_TARGET_FORBIDDEN("5815", "Not allowed to act on this account", HttpStatus.FORBIDDEN),
    ADMIN_ROLE_TARGET_INVALID("5816", "Admin role cannot be assigned to this account", HttpStatus.BAD_REQUEST),
    SMTP_PASSWORD_REQUIRED("5817", "SMTP password is required", HttpStatus.BAD_REQUEST),

    MONGO_ERROR("6100", "Mongo error", HttpStatus.INTERNAL_SERVER_ERROR),
    MAIL_MESSAGING_ERROR("6101", "Mail message error", HttpStatus.INTERNAL_SERVER_ERROR),

    ;

    private final String code;
    private final String message;
    private final HttpStatus httpStatus;
}