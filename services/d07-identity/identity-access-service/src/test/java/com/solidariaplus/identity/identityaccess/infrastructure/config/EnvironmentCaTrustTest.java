package com.solidariaplus.identity.identityaccess.infrastructure.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.X509Certificate;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EnvironmentCaTrustTest {

    @TempDir
    Path workDir;

    @Test
    void rejectsAPropertyWithoutCertificates() {
        assertThatThrownBy(() -> EnvironmentCaTrust.trustStoreWith("not a certificate"))
                .isInstanceOfAny(GeneralSecurityException.class, IOException.class);
    }

    @Test
    void keepsTheJdkAuthoritiesAndAddsTheEnvironmentCa() throws Exception {
        String pem = selfSignedCaPem();

        KeyStore store = EnvironmentCaTrust.trustStoreWith(pem);

        List<String> aliases = Collections.list(store.aliases());
        String environmentAlias = aliases.stream()
                .filter(alias -> alias.startsWith("environment-"))
                .findFirst()
                .orElseThrow();
        X509Certificate environmentCa = (X509Certificate) store.getCertificate(environmentAlias);
        assertThat(environmentCa.getSubjectX500Principal().getName()).contains("CN=Solidaria Test CA");
        assertThat(aliases.stream().filter(alias -> alias.startsWith("jdk-")).count())
                .isGreaterThan(10);
    }

    private String selfSignedCaPem() throws IOException, InterruptedException {
        Path keytool = Path.of(System.getProperty("java.home"), "bin", "keytool");
        Path keystore = workDir.resolve("ca.p12");
        Path pem = workDir.resolve("ca.pem");
        run(
                keytool.toString(),
                "-genkeypair",
                "-alias",
                "ca",
                "-keyalg",
                "EC",
                "-groupname",
                "secp256r1",
                "-dname",
                "CN=Solidaria Test CA",
                "-ext",
                "bc:c",
                "-validity",
                "1",
                "-storetype",
                "PKCS12",
                "-keystore",
                keystore.toString(),
                "-storepass",
                "changeit");
        run(
                keytool.toString(),
                "-exportcert",
                "-rfc",
                "-alias",
                "ca",
                "-keystore",
                keystore.toString(),
                "-storepass",
                "changeit",
                "-file",
                pem.toString());
        return Files.readString(pem);
    }

    private static void run(String... command) throws IOException, InterruptedException {
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes());
        assertThat(process.waitFor()).as(output).isZero();
    }
}
