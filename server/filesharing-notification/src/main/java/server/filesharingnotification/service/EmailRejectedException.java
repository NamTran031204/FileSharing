package server.filesharingnotification.service;

/** May chu mail tu choi vinh vien (xac thuc sai, dia chi bi tu choi) hoac loi template; khong retry, vao DLQ ngay. */
public class EmailRejectedException extends RuntimeException {
    public EmailRejectedException(String message) {
        super(message);
    }
}
