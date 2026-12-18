package com.nanacocoa.server.common.security.config;

import java.nio.charset.StandardCharsets;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;

/** 기존 BCrypt 형식을 유지하고 UTF-8 72바이트를 넘는 신규 입력만 별도로 저장한다. */
final class MemberPasswordEncoder implements PasswordEncoder {
    private static final String PREFIX = "{pbkdf2@SpringSecurity_v5_8}";
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();
    private final Pbkdf2PasswordEncoder pbkdf2 = Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();

    MemberPasswordEncoder() {
        // 16바이트 salt와 32바이트 결과를 Base64로 저장하면 접두사 포함 100자 이내다.
        pbkdf2.setEncodeHashAsBase64(true);
    }

    @Override
    public String encode(CharSequence raw) {
        return exceedsBcryptLimit(raw)
                ? PREFIX + pbkdf2.encode(raw) : bcrypt.encode(raw);
    }

    @Override
    public boolean matches(CharSequence raw, String encoded) {
        if (raw == null || raw.length() > 72 || encoded == null) return false;
        if (encoded.startsWith(PREFIX)) {
            return pbkdf2.matches(raw, encoded.substring(PREFIX.length()));
        }
        return !exceedsBcryptLimit(raw) && bcrypt.matches(raw, encoded);
    }

    private static boolean exceedsBcryptLimit(CharSequence raw) {
        return raw.toString().getBytes(StandardCharsets.UTF_8).length > 72;
    }
}
