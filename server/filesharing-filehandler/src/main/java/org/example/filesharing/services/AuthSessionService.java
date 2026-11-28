package org.example.filesharing.services;

import com.file.service.filesharing.core.enums.auth.AuthProvider;
import jakarta.servlet.http.HttpServletRequest;
import org.example.filesharing.entities.models.UserEntity;

import java.util.Optional;

public interface AuthSessionService {

    /** refreshToken co the null khi ghi refresh token loi (phien chi co access token). */
    record IssuedSession(String accessToken, String refreshToken) {}

    /** Phat phien moi: ghi access record truoc (loi thi nem MONGO_ERROR), refresh sau (loi thi chi log WARN). */
    IssuedSession issue(UserEntity user, AuthProvider provider, String providerId, HttpServletRequest req);

    /** Rotation refresh token; rong khi bat ky dieu kien nao khong thoa. */
    Optional<IssuedSession> refresh(String accessRaw, String refreshRaw, HttpServletRequest req);

    /** Thu hoi phien theo access va/hoac refresh; khong bao gio nem loi. */
    void logout(String accessRaw, String refreshRaw);
}
