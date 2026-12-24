package com.solidariaplus.identity.identityaccess.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.solidariaplus.identity.identityaccess.application.port.output.EventPublisher;
import com.solidariaplus.identity.identityaccess.application.port.output.LoginAttemptStore;
import com.solidariaplus.identity.identityaccess.application.port.output.SecretCipher;
import com.solidariaplus.identity.identityaccess.application.port.output.TotpAuthenticator;
import com.solidariaplus.identity.identityaccess.application.service.SecondFactorService;
import com.solidariaplus.identity.identityaccess.domain.exception.DomainException;
import com.solidariaplus.identity.identityaccess.domain.exception.ErrorCode;
import com.solidariaplus.identity.identityaccess.domain.model.aggregate.StaffProfile;
import com.solidariaplus.identity.identityaccess.domain.model.vo.DirectoryAccount;
import com.solidariaplus.identity.identityaccess.domain.model.vo.EncryptedTotpSecret;
import com.solidariaplus.identity.identityaccess.domain.model.vo.SecondFactor;
import com.solidariaplus.identity.identityaccess.domain.model.vo.SubjectId;
import com.solidariaplus.identity.identityaccess.domain.repository.StaffProfileRepository;
import com.solidariaplus.identity.identityaccess.domain.service.LockoutPolicy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class SecondFactorServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");
    private static final EncryptedTotpSecret CIPHERTEXT = new EncryptedTotpSecret(new byte[] {1, 2, 3});

    private final StaffProfileRepository staffProfiles = mock(StaffProfileRepository.class);
    private final TotpAuthenticator totp = mock(TotpAuthenticator.class);
    private final SecretCipher cipher = mock(SecretCipher.class);
    private final LoginAttemptStore attempts = mock(LoginAttemptStore.class);
    private final EventPublisher events = mock(EventPublisher.class);
    private final SecondFactorService service =
            new SecondFactorService(staffProfiles, totp, cipher, attempts, events, Clock.fixed(NOW, ZoneOffset.UTC));

    private final SubjectId sub = SubjectId.generate();

    private StaffProfile profile(EncryptedTotpSecret secret) {
        return StaffProfile.reconstitute(sub, new DirectoryAccount("jperez"), Set.of(), Set.of(), secret, null);
    }

    private static ErrorCode codeOf(Throwable thrown) {
        return ((DomainException) thrown).getCode();
    }

    @Test
    void requirementIsNoneForAnUnknownSubject() {
        when(staffProfiles.findBySub(sub)).thenReturn(Optional.empty());

        assertThat(service.requirementOf(sub)).isEqualTo(SecondFactor.NONE);
    }

    @Test
    void requirementIsVerifyOnceTheAuthenticatorIsEnrolled() {
        when(staffProfiles.findBySub(sub)).thenReturn(Optional.of(profile(CIPHERTEXT)));

        assertThat(service.requirementOf(sub)).isEqualTo(SecondFactor.VERIFY);
    }

    @Test
    void requirementIsEnrolForAProfileWithoutAuthenticator() {
        when(staffProfiles.findBySub(sub)).thenReturn(Optional.of(profile(null)));

        assertThat(service.requirementOf(sub)).isEqualTo(SecondFactor.ENROL);
    }

    @Test
    void newSecretComesFromTheAuthenticator() {
        when(totp.newSecret()).thenReturn("JBSWY3DPEHPK3PXP");

        assertThat(service.newSecret()).isEqualTo("JBSWY3DPEHPK3PXP");
    }

    @Test
    void enrolStoresTheEncryptedSecretAndAuditsIt() {
        StaffProfile profile = profile(null);
        when(staffProfiles.findBySub(sub)).thenReturn(Optional.of(profile));
        when(totp.verify("SECRET", "123456", NOW)).thenReturn(true);
        when(cipher.encrypt("SECRET", sub)).thenReturn(CIPHERTEXT);

        service.enrol(sub, "SECRET", "123456");

        assertThat(profile.getTotpSecretEnc()).contains(CIPHERTEXT);
        verify(staffProfiles).save(profile);
        verify(attempts).clear(sub.value().toString());
        verify(events).publish(any());
    }

    @Test
    void enrolWithAWrongCodeFailsAndRecordsTheAttempt() {
        when(totp.verify("SECRET", "000000", NOW)).thenReturn(false);
        when(attempts.recordFailure(sub.value().toString(), LockoutPolicy.WINDOW))
                .thenReturn(1L);

        assertThatThrownBy(() -> service.enrol(sub, "SECRET", "000000"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.AUTH_MFA_REQUIRED));
        verify(staffProfiles, never()).save(any());
    }

    @Test
    void fifthWrongCodeLocksTheSubject() {
        String identifier = sub.value().toString();
        when(totp.verify("SECRET", "000000", NOW)).thenReturn(false);
        when(attempts.recordFailure(identifier, LockoutPolicy.WINDOW)).thenReturn(5L);

        assertThatThrownBy(() -> service.verify(withSecret(), "000000"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.AUTH_ACCOUNT_LOCKED));
        verify(attempts).lock(identifier, LockoutPolicy.WINDOW);
    }

    @Test
    void lockedSubjectIsRefusedBeforeCheckingTheCode() {
        when(attempts.isLocked(sub.value().toString())).thenReturn(true);

        assertThatThrownBy(() -> service.enrol(sub, "SECRET", "123456"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.AUTH_ACCOUNT_LOCKED));
        verify(totp, never()).verify(any(), any(), any());
    }

    @Test
    void verifyAcceptsTheRightCode() {
        when(totp.verify("SECRET", "123456", NOW)).thenReturn(true);

        assertThatCode(() -> service.verify(withSecret(), "123456")).doesNotThrowAnyException();
        verify(attempts).clear(sub.value().toString());
    }

    @Test
    void verifyWithoutAnEnrolledSecretRequiresEnrolment() {
        when(staffProfiles.findBySub(sub)).thenReturn(Optional.of(profile(null)));

        assertThatThrownBy(() -> service.verify(sub, "123456"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.AUTH_MFA_REQUIRED));
    }

    @Test
    void verifyForAnUnknownSubjectRequiresEnrolment() {
        when(staffProfiles.findBySub(sub)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verify(sub, "123456"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.AUTH_MFA_REQUIRED));
    }

    private SubjectId withSecret() {
        when(staffProfiles.findBySub(sub)).thenReturn(Optional.of(profile(CIPHERTEXT)));
        when(cipher.decrypt(CIPHERTEXT, sub)).thenReturn("SECRET");
        return sub;
    }
}
