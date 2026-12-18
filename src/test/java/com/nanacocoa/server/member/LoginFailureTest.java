package com.nanacocoa.server.member;

import com.nanacocoa.server.common.exception.NanacocoaException;
import com.nanacocoa.server.common.session.LoginService;
import com.nanacocoa.server.member.dto.reqeust.LoginRequest;
import com.nanacocoa.server.member.entity.LoginFailure;
import com.nanacocoa.server.member.repository.LoginFailureRepository;
import com.nanacocoa.server.member.repository.MemberRepository;
import com.nanacocoa.server.member.service.AuthService;
import com.nanacocoa.server.policy.service.PolicyService;
import java.time.Clock;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import static com.nanacocoa.server.common.exception.ErrorCode.LOGIN_INVALID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class LoginFailureTest {
    @Test
    void expiredPartialWindowStartsOverOnNextFailure() {
        var attempts = new LoginFailure();
        var first = Instant.EPOCH;
        var next = first.plusSeconds(300);
        for (int i = 0; i < 4; i++) attempts.recordFailure(first);
        attempts.recordFailure(next);
        assertThat(attempts.isLocked(next)).isFalse();
        for (int i = 0; i < 4; i++) attempts.recordFailure(next.plusSeconds(60));
        assertThat(attempts.isLocked(next.plusSeconds(299))).isTrue();
        assertThat(attempts.isLocked(next.plusSeconds(300))).isFalse();
    }

    @Test
    void unknownEmailChecksDummyHashButCannotAuthenticate() {
        var passwords = mock(PasswordEncoder.class);
        when(passwords.encode(anyString())).thenReturn("dummy");
        when(passwords.matches("candidate", "dummy")).thenReturn(true);
        var login = mock(LoginService.class);
        var failures = mock(LoginFailureRepository.class);
        when(failures.lockByHash(anyString())).thenReturn(new LoginFailure());
        var auth = new AuthService(passwords, mock(MemberRepository.class), login,
                mock(PolicyService.class), failures, Clock.systemUTC());

        assertThatThrownBy(() -> auth.login(new LoginRequest("unknown@example.test", "candidate")))
                .isInstanceOfSatisfying(NanacocoaException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(LOGIN_INVALID));
        verify(passwords).matches("candidate", "dummy");
        verifyNoInteractions(login);
    }
}
