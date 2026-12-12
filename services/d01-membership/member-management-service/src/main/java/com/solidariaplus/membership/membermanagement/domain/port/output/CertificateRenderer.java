package com.solidariaplus.membership.membermanagement.domain.port.output;

import com.solidariaplus.membership.membermanagement.domain.model.CertificateData;

public interface CertificateRenderer {
    /** The certificate as a PDF document. */
    byte[] render(CertificateData data);
}
