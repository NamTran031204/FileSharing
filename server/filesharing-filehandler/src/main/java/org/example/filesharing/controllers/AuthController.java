package org.example.filesharing.controllers;

import com.file.service.filesharing.core.entity.CommonResponse;
import com.file.service.filesharing.core.entity.models.MetadataEntity;
import com.file.service.filesharing.core.enums.auth.AuthProvider;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.example.filesharing.configurations.AuthCookies;
import org.example.filesharing.entities.dtos.auth.CsrfTokenResponseDto;
import org.example.filesharing.entities.dtos.auth.GoogleAuthRequestDto;
import org.example.filesharing.entities.dtos.auth.UserLoginRequestDto;
import org.example.filesharing.entities.dtos.auth.UserRegisterRequestDto;
import org.example.filesharing.entities.dtos.auth.UserRegisterResponseDto;
import org.example.filesharing.entities.models.user.AuthProviderInfo;
import org.example.filesharing.services.AuthSessionService;
import org.example.filesharing.services.GoogleAuthService;
import org.example.filesharing.services.MetadataService;
import org.example.filesharing.services.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("api/auth")
@RequiredArgsConstructor
public class AuthController {
    private final UserService userService;
    private final MetadataService metadataService;
    private final GoogleAuthService googleAuthService;
    private final AuthSessionService authSessionService;
    private final AuthCookies authCookies;

    /** Cap token CSRF; doc CsrfToken la du de Spring ghi cookie FS-XSRF-TOKEN. */
    @GetMapping("/csrf")
    public CommonResponse<CsrfTokenResponseDto> csrf(CsrfToken token) {
        return CommonResponse.success(new CsrfTokenResponseDto(token.getToken(), token.getHeaderName()));
    }

    @PostMapping("/register")
    public CommonResponse<UserRegisterResponseDto> register(@Valid @RequestBody UserRegisterRequestDto userRegisterRequestDto) {

        AuthProviderInfo authProviderInfo = new AuthProviderInfo();
        authProviderInfo.setProvider(AuthProvider.LOCAL);

        return CommonResponse.success(userService.registerUser(userRegisterRequestDto, authProviderInfo));
    }

    @PostMapping("/login")
    public CommonResponse<Void> login(@Valid @RequestBody UserLoginRequestDto userLoginRequestDto,
                                      HttpServletRequest req, HttpServletResponse res) {
        authCookies.write(res, userService.loginUser(userLoginRequestDto, req));
        return CommonResponse.success();
    }

    @PostMapping("/google/register")
    public CommonResponse<Void> googleRegister(@Valid @RequestBody GoogleAuthRequestDto googleAuthRequestDto,
                                               HttpServletRequest req, HttpServletResponse res) {
        authCookies.write(res, googleAuthService.authenticateWithGoogle(googleAuthRequestDto.getCredential(), true, req));
        return CommonResponse.success();
    }

    @PostMapping("/google/login")
    public CommonResponse<Void> googleLogin(@Valid @RequestBody GoogleAuthRequestDto googleAuthRequestDto,
                                            HttpServletRequest req, HttpServletResponse res) {
        authCookies.write(res, googleAuthService.authenticateWithGoogle(googleAuthRequestDto.getCredential(), false, req));
        return CommonResponse.success();
    }

    /** Refresh hong thi xoa cookie va tra 401 truc tiep (khong nem exception); loi Mongo di toi GlobalExceptionHandler, khong xoa cookie. */
    @PostMapping("/refresh-token")
    public ResponseEntity<CommonResponse<Void>> refresh(HttpServletRequest req, HttpServletResponse res) {
        var out = authSessionService.refresh(accessOf(req), authCookies.readRefresh(req), req);
        if (out.isEmpty()) {
            authCookies.clear(res);
            return ResponseEntity.status(401).body(CommonResponse.fail(ErrorCode.USER_NOT_AUTHENTICATED));
        }
        authCookies.write(res, out.get());
        return ResponseEntity.ok(CommonResponse.success());
    }

    /** Luon 200 va xoa cookie, ke ca khi khong co phien hoac Mongo loi. */
    @PostMapping("/logout")
    public CommonResponse<Void> logout(HttpServletRequest req, HttpServletResponse res) {
        authSessionService.logout(accessOf(req), authCookies.readRefresh(req));
        authCookies.clear(res);
        return CommonResponse.success();
    }

    @PostMapping("/check-legit/{shareToken}")
    public CommonResponse<MetadataEntity> checkLegit(@PathVariable("shareToken") String shareToken) {
        return CommonResponse.success(metadataService.checkUserOnFile(shareToken));
    }

    // cookie access truoc, roi ve Bearer
    private String accessOf(HttpServletRequest req) {
        String t = authCookies.readAccess(req);
        if (t != null) return t;
        String h = req.getHeader("Authorization");
        return (h != null && h.startsWith("Bearer ")) ? h.substring(7) : null;
    }
}
