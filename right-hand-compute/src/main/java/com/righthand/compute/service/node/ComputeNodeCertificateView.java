package com.righthand.compute.service.node;

import java.util.List;

public record ComputeNodeCertificateView(List<ComputeNodeCertificateInfo> certificates, int count) {
    public ComputeNodeCertificateView {
        certificates = List.copyOf(certificates);
    }
}
