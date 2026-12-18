package com.nanacocoa.server.member.service;

import com.nanacocoa.server.common.exception.NanacocoaException;
import com.nanacocoa.server.common.session.LoginService;
import com.nanacocoa.server.common.userdetails.UserDetailsImpl;
import com.nanacocoa.server.member.dto.reqeust.LoginRequest;
import com.nanacocoa.server.member.dto.reqeust.SignupRequest;
import com.nanacocoa.server.member.dto.response.AuthSessionResponse;
import com.nanacocoa.server.member.entity.Member;
import com.nanacocoa.server.member.repository.LoginFailureRepository;
import com.nanacocoa.server.member.repository.MemberRepository;
import com.nanacocoa.server.policy.service.PolicyService;
import jakarta.transaction.Transactional;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import static com.nanacocoa.server.common.exception.ErrorCode.ALREADY_EXIST_EMAIL;
import static com.nanacocoa.server.common.exception.ErrorCode.LOGIN_INVALID;
import static com.nanacocoa.server.common.exception.ErrorCode.LOGIN_RATE_LIMITED;

@Service
public class AuthService {

    private final PasswordEncoder passwordEncoder;
    private final MemberRepository memberRepository;
    private final LoginService loginService;
    private final PolicyService policyService;
    private final LoginFailureRepository failures;
    private final Clock clock;
    private final String dummyPassword;

    public AuthService(PasswordEncoder passwordEncoder, MemberRepository memberRepository,
                       LoginService loginService, PolicyService policyService,
                       LoginFailureRepository failures, Clock clock) {
        this.passwordEncoder = passwordEncoder;
        this.memberRepository = memberRepository;
        this.loginService = loginService;
        this.policyService = policyService;
        this.failures = failures;
        this.clock = clock;
        this.dummyPassword = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Transactional
    public void signUp(SignupRequest request) {
        var verifiedConsents = policyService.validateSignup(request.getConsents(), request.getEmailReceiveConsent());
        if (memberRepository.existsByEmail(request.getEmail())) {
            throw new NanacocoaException(ALREADY_EXIST_EMAIL);
        }

        String encodePassword = passwordEncoder.encode(request.getPassword());
        Member member = Member.builder()
                .email(request.getEmail())
                .name(request.getName().trim())
                .password(encodePassword)
                .address(request.getAddress().trim())
                .phoneNumber(request.getPhoneNumber())
                .emailReceiveConsent(request.getEmailReceiveConsent())
                .build();
        memberRepository.save(member);
        policyService.recordSignup(member, verifiedConsents);
    }

    // 인증 거절 시에도 실패 기록을 커밋한다. DB 오류는 롤백한다.
    @Transactional(dontRollbackOn = NanacocoaException.class)
    public void login(LoginRequest request) {
        String email = request.getEmail() == null ? "" : request.getEmail().strip();
        if (email.isEmpty() || email.length() > 255) throw new NanacocoaException(LOGIN_INVALID);

        // 회원 -> 제한 행 순서. DB가 같은 계정으로 비교하는 표기는 저장된 이메일로 통합한다.
        Member member = memberRepository.findByEmailForUpdate(email).orElse(null);
        String hash = emailHash(member == null ? email : member.getEmail());
        failures.ensureRow(hash);
        var attempts = failures.lockByHash(hash);
        var now = clock.instant();
        if (attempts.isLocked(now)) throw new NanacocoaException(LOGIN_RATE_LIMITED);

        boolean matches = passwordEncoder.matches(request.getPassword(),
                member == null ? dummyPassword : member.getPassword());
        if (member == null || !matches) {
            attempts.recordFailure(now);
            throw new NanacocoaException(LOGIN_INVALID);
        }
        loginService.login(member.getEmail());
        failures.delete(attempts);
    }

    private static String emailHash(String email) {
        byte[] normalized = email.strip().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(normalized));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    @Scheduled(fixedDelay = 3600000, initialDelay = 3600000)
    @Transactional
    public void cleanExpiredLoginFailures() {
        failures.deleteExpired(clock.millis());
    }

    public void logout(){
        loginService.logout();
    }

    public AuthSessionResponse getSession(UserDetailsImpl userDetails) {
        if (userDetails == null) {
            return AuthSessionResponse.anonymous();
        }

        return memberRepository.findByEmail(userDetails.getUsername())
                .map(AuthSessionResponse::from)
                .orElseGet(AuthSessionResponse::anonymous);
    }
}
