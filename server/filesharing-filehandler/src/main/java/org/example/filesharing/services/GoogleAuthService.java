package org.example.filesharing.services;

import jakarta.servlet.http.HttpServletRequest;

public interface GoogleAuthService {

    /**
     * @param credential   ID token JWT tu Google Identity Services
     * @param allowRegister true = goi tu /google/register (cho tao moi neu chua co), false = /google/login (khong tu tao)
     */
    AuthSessionService.IssuedSession authenticateWithGoogle(String credential, boolean allowRegister, HttpServletRequest req);
}
