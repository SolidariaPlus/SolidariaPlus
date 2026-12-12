package com.solidariaplus.security;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.Collection;
import java.util.HexFormat;
import java.util.UUID;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.context.config.ConfigDataEnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.util.StringUtils;

/**
 * Adds the certificate authority of the environment ({@code pki.ca-certificate}) to the JVM trust store,
 * so the TLS connection to the broker of account A1 is verified.
 */
public final class EnvironmentCaTrust implements EnvironmentPostProcessor, Ordered {
    static final String CA_PROPERTY = "pki.ca-certificate";
    private static final String STORE_TYPE = "PKCS12";

    @Override
    public int getOrder() {
        return ConfigDataEnvironmentPostProcessor.ORDER + 1;
    }

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        String pem = environment.getProperty(CA_PROPERTY);
        if (!StringUtils.hasText(pem)) {
            return;
        }
        try {
            char[] password = UUID.randomUUID().toString().toCharArray();
            Path file = Files.createTempFile("environment-trust", ".p12");
            try (OutputStream out = Files.newOutputStream(file)) {
                trustStoreWith(pem).store(out, password);
            }
            file.toFile().deleteOnExit();
            System.setProperty("javax.net.ssl.trustStore", file.toString());
            System.setProperty("javax.net.ssl.trustStorePassword", new String(password));
            System.setProperty("javax.net.ssl.trustStoreType", STORE_TYPE);
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalStateException("The environment CA cannot be trusted", e);
        }
    }

    static KeyStore trustStoreWith(String pem) throws IOException, GeneralSecurityException {
        KeyStore store = KeyStore.getInstance(STORE_TYPE);
        store.load(null, null);
        for (X509Certificate certificate : defaultTrustedCertificates()) {
            store.setCertificateEntry("jdk-" + fingerprint(certificate), certificate);
        }
        Collection<? extends Certificate> environmentCas = CertificateFactory.getInstance("X.509")
                .generateCertificates(new ByteArrayInputStream(pem.getBytes(StandardCharsets.US_ASCII)));
        if (environmentCas.isEmpty()) {
            throw new GeneralSecurityException("The environment CA property holds no certificate");
        }
        for (Certificate certificate : environmentCas) {
            store.setCertificateEntry("environment-" + fingerprint((X509Certificate) certificate), certificate);
        }
        return store;
    }

    private static X509Certificate[] defaultTrustedCertificates() throws GeneralSecurityException {
        TrustManagerFactory factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        factory.init((KeyStore) null);
        for (TrustManager manager : factory.getTrustManagers()) {
            if (manager instanceof X509TrustManager x509) {
                return x509.getAcceptedIssuers();
            }
        }
        return new X509Certificate[0];
    }

    private static String fingerprint(X509Certificate certificate) throws GeneralSecurityException {
        byte[] digest = java.security.MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded());
        return HexFormat.of().formatHex(digest, 0, 8);
    }
}
