package com.righthand.compute.service;

import java.time.Instant;

public record ComputeNodeCertificateInfo(
        String subject,
        String issuer,
        String sha256,
        Instant notBefore,
        Instant notAfter,
        boolean currentlyValid,
        boolean ca) {
}
