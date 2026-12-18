package com.nanacocoa.server.member.service;

import com.nanacocoa.server.common.exception.ErrorCode;
import com.nanacocoa.server.common.exception.NanacocoaException;
import com.nanacocoa.server.common.userdetails.UserDetailsImpl;
import com.nanacocoa.server.member.entity.Member;
import com.nanacocoa.server.member.repository.MemberRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class UserDetailsServiceImplTest {
    private final MemberRepository members = mock(MemberRepository.class);
    private final UserDetailsServiceImpl service = new UserDetailsServiceImpl(members);

    @Test
    void principalKeepsLoginSnapshotWithoutCredentialsOrAdminPrivileges() {
        var member = Member.builder().email("member@example.test").password("encoded").build();
        member.setId(42L);
        member.setAuthenticationGeneration(7L);
        member.setAdmin(true);
        when(members.findByEmail("Member@example.test")).thenReturn(Optional.of(member));

        var user = service.loadUserByUsername("Member@example.test");
        member.setId(43L);
        member.setAuthenticationGeneration(8L);

        assertThat(user.getMemberId()).isEqualTo(42L);
        assertThat(user.getEmail()).isEqualTo("member@example.test");
        assertThat(user.getUsername()).isEqualTo(user.getEmail());
        assertThat(user.getAuthenticationGeneration()).isEqualTo(7L);
        assertThat(user.getPassword()).isEmpty();
        assertThat(user.getAuthorities()).isEmpty();
    }

    @Test
    void nullIdentityValuesArePreservedAndCannotPassGenerationVerification() {
        var verifier = new AuthenticationGenerationService(members);
        var user = new UserDetailsImpl(null, "member@example.test", null);
        assertThat(user.getUsername()).isEqualTo("member@example.test");
        assertThat(user.getMemberId()).isNull();
        assertThat(user.getAuthenticationGeneration()).isNull();
        assertThat(new UserDetailsImpl(42L, null, 0L).getUsername()).isNull();
        assertThat(verifier.isCurrent(user.getMemberId(), 0L)).isFalse();
        assertThat(verifier.isCurrent(42L, user.getAuthenticationGeneration())).isFalse();
        verifyNoInteractions(members);
    }

    @Test
    void missingMemberKeepsNotFoundEmailError() {
        when(members.findByEmail("missing@example.test")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.loadUserByUsername("missing@example.test"))
                .isInstanceOfSatisfying(NanacocoaException.class,
                        error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND_EMAIL));
    }
}
