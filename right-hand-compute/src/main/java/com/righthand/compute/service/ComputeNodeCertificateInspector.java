package com.righthand.compute.service;

import com.righthand.support.error.ValidationException;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;

@Service
public class ComputeNodeCertificateInspector {
    private static final int MAX_PEM_BYTES = 65536;
    private static final int MAX_CERTIFICATES = 8;

    private final Clock clock;

    public ComputeNodeCertificateInspector(Clock clock) {
        this.clock = clock;
    }

    public ComputeNodeCertificateView inspect(String pem) {
        if (pem == null || pem.isBlank()) {
            throw invalid("PEM certificate content is required.");
        }
        if (pem.length() > MAX_PEM_BYTES
                || pem.getBytes(StandardCharsets.UTF_8).length > MAX_PEM_BYTES) {
            throw invalid("CA certificate content must not exceed 64 KiB.");
        }
        if (pem.contains("PRIVATE KEY")) {
            throw invalid("Upload the public CA certificate, not a private key.");
        }
        List<String> blocks = extractBlocks(pem);
        Instant now = clock.instant();
        List<ComputeNodeCertificateInfo> certificates = new ArrayList<>();
        Set<String> fingerprints = new HashSet<>();
        for (String block : blocks) {
            X509Certificate certificate = parseCertificate(block);
            String fingerprint = sha256(certificate);
            if (!fingerprints.add(fingerprint)) {
                throw invalid("PEM content contains a duplicate CA certificate.");
            }
            requireCertificateAuthority(certificate);
            Instant notBefore = certificate.getNotBefore().toInstant();
            Instant notAfter = certificate.getNotAfter().toInstant();
            certificates.add(new ComputeNodeCertificateInfo(
                    certificate.getSubjectX500Principal().getName(),
                    certificate.getIssuerX500Principal().getName(),
                    fingerprint,
                    notBefore,
                    notAfter,
                    !now.isBefore(notBefore) && !now.isAfter(notAfter),
                    true));
        }
        return new ComputeNodeCertificateView(certificates, certificates.size());
    }

    private static List<String> extractBlocks(String pem) {
        List<String> blocks = new ArrayList<>();
        StringBuilder current = null;
        for (String line : pem.split("\\r?\\n")) {
            String trimmed = line.strip();
            if ("-----BEGIN CERTIFICATE-----".equals(trimmed)) {
                if (current != null) {
                    throw invalid("PEM certificate blocks must not be nested.");
                }
                current = new StringBuilder();
            } else if ("-----END CERTIFICATE-----".equals(trimmed)) {
                if (current == null) {
                    throw invalid("PEM certificate block is missing its BEGIN marker.");
                }
                blocks.add(current.toString());
                current = null;
            } else if (current != null) {
                current.append(trimmed);
            } else if (!trimmed.isEmpty()) {
                throw invalid("PEM content must contain only X.509 certificate blocks.");
            }
        }
        if (current != null) {
            throw invalid("PEM certificate block is missing its END marker.");
        }
        if (blocks.isEmpty() || blocks.size() > MAX_CERTIFICATES) {
            throw invalid("PEM content must contain between 1 and 8 certificates.");
        }
        return blocks;
    }

    private static X509Certificate parseCertificate(String block) {
        try {
            byte[] encoded = Base64.getDecoder().decode(block);
            ByteArrayInputStream input = new ByteArrayInputStream(encoded);
            CertificateFactory factory = CertificateFactory.getInstance("X.509");
            X509Certificate certificate = (X509Certificate) factory.generateCertificate(input);
            if (input.available() != 0) {
                throw invalid("PEM certificate block contains trailing data.");
            }
            return certificate;
        } catch (GeneralSecurityException | IllegalArgumentException invalid) {
            throw invalid("PEM certificate content could not be parsed.");
        }
    }

    private static void requireCertificateAuthority(X509Certificate certificate) {
        if (certificate.getBasicConstraints() < 0) {
            throw invalid("The certificate is not a certificate authority.");
        }
        boolean[] keyUsage = certificate.getKeyUsage();
        if (keyUsage != null && (keyUsage.length <= 5 || !keyUsage[5])) {
            throw invalid("The CA certificate does not permit certificate signing.");
        }
    }

    private static String sha256(X509Certificate certificate) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded()));
        } catch (GeneralSecurityException unavailable) {
            throw new IllegalStateException("SHA-256 is unavailable", unavailable);
        }
    }

    private static ValidationException invalid(String message) {
        return new ValidationException("INVALID_COMPUTE_CERTIFICATE", message);
    }
}
