package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.enums.auth.AuthProvider;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import org.example.filesharing.entities.models.UserEntity;
import org.example.filesharing.entities.models.user.AuthProviderInfo;
import org.example.filesharing.jobs.kafka.EmailProducer;
import org.example.filesharing.repositories.UserRepo;
import org.example.filesharing.services.AuthSessionService;
import org.example.filesharing.services.AuthSessionService.IssuedSession;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

// AC-2: authenticateWithGoogle goi issue voi GOOGLE va providerId = sub
class GoogleAuthServiceImplTest {

    @Test
    void goiIssueVoiGoogleVaSub() throws Exception {
        UserRepo userRepo = mock(UserRepo.class);
        AuthSessionService sessions = mock(AuthSessionService.class);
        GoogleIdTokenVerifier verifier = mock(GoogleIdTokenVerifier.class);
        GoogleIdToken idToken = mock(GoogleIdToken.class);
        GoogleIdToken.Payload payload = new GoogleIdToken.Payload();
        payload.setSubject("sub-123");
        payload.setEmail("g@test.com");
        payload.setEmailVerified(true);
        when(verifier.verify("cred")).thenReturn(idToken);
        when(idToken.getPayload()).thenReturn(payload);

        UserEntity user = UserEntity.builder().userId("u1").email("g@test.com").enabled(true)
                .providers(List.of(AuthProviderInfo.builder().provider(AuthProvider.GOOGLE).providerId("sub-123").build()))
                .build();
        when(userRepo.findByProviderAndProviderId(AuthProvider.GOOGLE, "sub-123")).thenReturn(Optional.of(user));
        MockHttpServletRequest req = new MockHttpServletRequest();
        IssuedSession expected = new IssuedSession("A", "R");
        when(sessions.issue(user, AuthProvider.GOOGLE, "sub-123", req)).thenReturn(expected);

        GoogleAuthServiceImpl svc = new GoogleAuthServiceImpl(userRepo, sessions, verifier, mock(EmailProducer.class));
        assertSame(expected, svc.authenticateWithGoogle("cred", false, req));
        verify(sessions).issue(user, AuthProvider.GOOGLE, "sub-123", req);
    }
}
