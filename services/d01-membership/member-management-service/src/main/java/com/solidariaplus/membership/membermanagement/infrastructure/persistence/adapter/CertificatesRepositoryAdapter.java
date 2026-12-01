package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.ContributionCertificate;
import com.solidariaplus.membership.membermanagement.domain.port.output.CertificatesRepository;
import java.sql.Date;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class CertificatesRepositoryAdapter implements CertificatesRepository {
    private final JdbcClient jdbc;

    public CertificatesRepositoryAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<ContributionCertificate> findByMemberId(UUID memberId) {
        return jdbc.sql("""
                        SELECT c.member_id, c.certificate_number, c.object_key, c.issued_on, c.generated_at
                        FROM contribution_certificates c
                        JOIN members m ON m.member_id = c.member_id AND m.certificate_number = c.certificate_number
                        WHERE c.member_id = :memberId
                        """)
                .param("memberId", memberId)
                .query((row, index) -> new ContributionCertificate(
                        row.getObject("member_id", UUID.class),
                        row.getInt("certificate_number"),
                        row.getString("object_key"),
                        row.getDate("issued_on").toLocalDate(),
                        row.getTimestamp("generated_at").toInstant()))
                .optional();
    }

    @Override
    public List<UUID> findMembersWithoutCertificate(int limit) {
        return jdbc.sql("""
                        SELECT m.member_id FROM members m
                        WHERE m.status = 'ACTIVE' AND m.certificate_number IS NOT NULL AND NOT EXISTS (
                            SELECT 1 FROM contribution_certificates c
                            WHERE c.member_id = m.member_id AND c.certificate_number = m.certificate_number)
                        ORDER BY m.member_number LIMIT :limit
                        """).param("limit", limit).query(UUID.class).list();
    }

    @Override
    public void save(ContributionCertificate certificate) {
        jdbc.sql("""
                        INSERT INTO contribution_certificates
                            (member_id, certificate_number, object_key, issued_on, generated_at)
                        VALUES (:memberId, :number, :objectKey, :issuedOn, :generatedAt)
                        ON CONFLICT (member_id) DO UPDATE SET certificate_number = EXCLUDED.certificate_number,
                            object_key = EXCLUDED.object_key, issued_on = EXCLUDED.issued_on,
                            generated_at = EXCLUDED.generated_at
                        """)
                .param("memberId", certificate.memberId())
                .param("number", certificate.certificateNumber())
                .param("objectKey", certificate.objectKey())
                .param("issuedOn", Date.valueOf(certificate.issuedOn()))
                .param("generatedAt", Timestamp.from(certificate.generatedAt()))
                .update();
    }
}
