package server.filesharingnotification.service;

/** Message email hong hoac thieu truong bat buoc; khong retry, vao DLQ ngay. Message chi neu ten truong. */
public class InvalidEmailException extends RuntimeException {
    public InvalidEmailException(String message) {
        super(message);
    }
}
