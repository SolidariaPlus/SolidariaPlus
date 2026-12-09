package com.solidariaplus.identity.identityaccess.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidariaplus.identity.identityaccess.application.port.output.DirectoryGateway;
import com.solidariaplus.identity.identityaccess.application.port.output.DirectoryGateway.DirectoryIdentity;
import com.solidariaplus.identity.identityaccess.application.port.output.EventPublisher;
import com.solidariaplus.identity.identityaccess.application.port.output.LoginAttemptStore;
import com.solidariaplus.identity.identityaccess.application.port.output.PasswordHasher;
import com.solidariaplus.identity.identityaccess.application.service.SignInService;
import com.solidariaplus.identity.identityaccess.domain.exception.DomainException;
import com.solidariaplus.identity.identityaccess.domain.exception.ErrorCode;
import com.solidariaplus.identity.identityaccess.domain.model.aggregate.MemberAccount;
import com.solidariaplus.identity.identityaccess.domain.model.aggregate.StaffProfile;
import com.solidariaplus.identity.identityaccess.domain.model.vo.Argon2Hash;
import com.solidariaplus.identity.identityaccess.domain.model.vo.DirectoryAccount;
import com.solidariaplus.identity.identityaccess.domain.model.vo.MemberNumber;
import com.solidariaplus.identity.identityaccess.domain.model.vo.SubjectId;
import com.solidariaplus.identity.identityaccess.domain.repository.MemberAccountRepository;
import com.solidariaplus.identity.identityaccess.domain.repository.StaffProfileRepository;
import com.solidariaplus.identity.identityaccess.domain.repository.SubjectRepository;
import com.solidariaplus.identity.identityaccess.domain.service.LockoutPolicy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SignInServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");

    private final SubjectRepository subjects = mock(SubjectRepository.class);
    private final MemberAccountRepository accounts = mock(MemberAccountRepository.class);
    private final StaffProfileRepository staffProfiles = mock(StaffProfileRepository.class);
    private final DirectoryGateway directory = mock(DirectoryGateway.class);
    private final PasswordHasher hasher = mock(PasswordHasher.class);
    private final LoginAttemptStore attempts = mock(LoginAttemptStore.class);
    private final EventPublisher events = mock(EventPublisher.class);
    private final SignInService service = new SignInService(
            subjects, accounts, staffProfiles, directory, hasher, attempts, events, Clock.fixed(NOW, ZoneOffset.UTC));

    private static DomainException codeOf(Throwable thrown) {
        return (DomainException) thrown;
    }

    @Test
    void lockedUsernameIsRefusedWithoutCheckingCredentials() {
        when(attempts.isLocked("12345")).thenReturn(true);

        assertThatThrownBy(() -> service.signIn("12345", "secret"))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> assertThat(codeOf(e).getCode()).isEqualTo(ErrorCode.AUTH_ACCOUNT_LOCKED));
        verify(accounts, never()).findByMemberNumber(any());
    }

    @Test
    void memberWithTheRightPasswordSignsInAndClearsTheFailures() {
        SubjectId sub = SubjectId.generate();
        Argon2Hash hash = new Argon2Hash("$argon2id$v=19$test");
        MemberAccount account = mock(MemberAccount.class);
        when(account.canSignIn()).thenReturn(true);
        when(account.getPasswordHash()).thenReturn(Optional.of(hash));
        when(account.getSub()).thenReturn(sub);
        when(accounts.findByMemberNumber(new MemberNumber("12345"))).thenReturn(Optional.of(account));
        when(hasher.matches("secret", hash)).thenReturn(true);

        assertThat(service.signIn("12345", "secret")).isEqualTo(sub);

        verify(attempts).clear("12345");
        verify(events).publish(any());
    }

    @Test
    void memberWithAWrongPasswordFailsAndRecordsTheAttempt() {
        Argon2Hash hash = new Argon2Hash("$argon2id$v=19$test");
        MemberAccount account = mock(MemberAccount.class);
        when(account.canSignIn()).thenReturn(true);
        when(account.getPasswordHash()).thenReturn(Optional.of(hash));
        when(accounts.findByMemberNumber(new MemberNumber("12345"))).thenReturn(Optional.of(account));
        when(hasher.matches("wrong", hash)).thenReturn(false);
        when(attempts.recordFailure("12345", LockoutPolicy.WINDOW)).thenReturn(1L);

        assertThatThrownBy(() -> service.signIn("12345", "wrong"))
                .satisfies(e -> assertThat(codeOf(e).getCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
        verify(attempts, never()).lock(anyString(), any());
        verify(events, never()).publish(any());
    }

    @Test
    void unknownMemberFailsLikeAWrongPassword() {
        when(accounts.findByMemberNumber(any())).thenReturn(Optional.empty());
        when(attempts.recordFailure("99999", LockoutPolicy.WINDOW)).thenReturn(1L);

        assertThatThrownBy(() -> service.signIn("99999", "secret"))
                .satisfies(e -> assertThat(codeOf(e).getCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
    }

    @Test
    void memberThatCannotSignInIsRefused() {
        MemberAccount account = mock(MemberAccount.class);
        when(account.canSignIn()).thenReturn(false);
        when(accounts.findByMemberNumber(any())).thenReturn(Optional.of(account));
        when(attempts.recordFailure("12345", LockoutPolicy.WINDOW)).thenReturn(1L);

        assertThatThrownBy(() -> service.signIn("12345", "secret"))
                .satisfies(e -> assertThat(codeOf(e).getCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
        verify(hasher, never()).matches(anyString(), any());
    }

    @Test
    void fifthFailureLocksTheAccount() {
        when(accounts.findByMemberNumber(any())).thenReturn(Optional.empty());
        when(attempts.recordFailure("12345", LockoutPolicy.WINDOW)).thenReturn(5L);

        assertThatThrownBy(() -> service.signIn("12345", "secret"))
                .satisfies(e -> assertThat(codeOf(e).getCode()).isEqualTo(ErrorCode.AUTH_ACCOUNT_LOCKED));
        verify(attempts).lock("12345", LockoutPolicy.WINDOW);
    }

    @Test
    void knownStaffMemberSyncsTheDirectoryAndSignsIn() {
        DirectoryAccount account = new DirectoryAccount("jperez");
        StaffProfile profile = new StaffProfile(SubjectId.generate(), account, Set.of("TELLER"), Set.of());
        when(directory.authenticate("jperez", "secret"))
                .thenReturn(Optional.of(new DirectoryIdentity(account, Set.of("TELLER", "AUDITOR"), Set.of("CASH"))));
        when(staffProfiles.findByDirectoryAccount(account)).thenReturn(Optional.of(profile));

        assertThat(service.signIn("jperez", "secret")).isEqualTo(profile.getSub());

        assertThat(profile.getRoles()).containsExactlyInAnyOrder("TELLER", "AUDITOR");
        assertThat(profile.getFunctions()).containsExactly("CASH");
        verify(staffProfiles).save(profile);
        verify(subjects, never()).save(any());
    }

    @Test
    void firstSignInOfAStaffMemberCreatesTheSubjectAndTheProfile() {
        DirectoryAccount account = new DirectoryAccount("mlopez");
        when(directory.authenticate("mlopez", "secret"))
                .thenReturn(Optional.of(new DirectoryIdentity(account, Set.of("MANAGER"), Set.of())));
        when(staffProfiles.findByDirectoryAccount(account)).thenReturn(Optional.empty());

        SubjectId sub = service.signIn("mlopez", "secret");

        assertThat(sub).isNotNull();
        verify(subjects).save(any());
        verify(staffProfiles).save(any(StaffProfile.class));
        verify(attempts).clear("mlopez");
    }

    @Test
    void staffMemberRejectedByTheDirectoryFails() {
        when(directory.authenticate("jperez", "wrong")).thenReturn(Optional.empty());
        when(attempts.recordFailure("jperez", LockoutPolicy.WINDOW)).thenReturn(1L);

        assertThatThrownBy(() -> service.signIn("jperez", "wrong"))
                .satisfies(e -> assertThat(codeOf(e).getCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
        verify(staffProfiles, never()).save(any());
    }

    @Test
    void staffMemberWithAnExpiredMfaResetWindowIsRefused() {
        DirectoryAccount account = new DirectoryAccount("jperez");
        StaffProfile profile = new StaffProfile(SubjectId.generate(), account, Set.of(), Set.of());
        profile.resetMfaByBoard(SubjectId.generate(), NOW.minusSeconds(3 * 24 * 3600L));
        when(directory.authenticate("jperez", "secret"))
                .thenReturn(Optional.of(new DirectoryIdentity(account, Set.of(), Set.of())));
        when(staffProfiles.findByDirectoryAccount(account)).thenReturn(Optional.of(profile));
        when(attempts.recordFailure("jperez", LockoutPolicy.WINDOW)).thenReturn(1L);

        assertThatThrownBy(() -> service.signIn("jperez", "secret"))
                .satisfies(e -> assertThat(codeOf(e).getCode()).isEqualTo(ErrorCode.UNAUTHENTICATED));
    }
}
