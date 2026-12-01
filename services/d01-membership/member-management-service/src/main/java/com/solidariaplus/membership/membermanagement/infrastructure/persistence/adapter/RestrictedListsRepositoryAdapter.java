package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.RestrictedList;
import com.solidariaplus.membership.membermanagement.domain.model.RestrictedListStatus;
import com.solidariaplus.membership.membermanagement.domain.model.ScreeningList;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListsRepository;
import java.sql.Timestamp;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class RestrictedListsRepositoryAdapter implements RestrictedListsRepository {
    private final JdbcClient jdbc;

    public RestrictedListsRepositoryAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(RestrictedList list) {
        jdbc.sql("""
                        INSERT INTO restricted_lists
                            (list_id, name, description, s3_key, uploaded_at, upload_expires_at, uploaded_by_sub)
                        VALUES (:id, :name, :description, :key, :uploadedAt, :expiresAt, :uploadedBy)
                        """)
                .param("id", list.listId())
                .param("name", list.name())
                .param("description", list.description())
                .param("key", list.s3Key())
                .param("uploadedAt", Timestamp.from(list.uploadedAt()))
                .param("expiresAt", Timestamp.from(list.uploadExpiresAt()))
                .param("uploadedBy", list.uploadedBySub())
                .update();
    }

    @Override
    public List<ScreeningList> findByStatus(RestrictedListStatus... statuses) {
        return jdbc.sql("""
                        SELECT list_id, s3_key, status, upload_expires_at FROM restricted_lists
                        WHERE status IN (:statuses) ORDER BY uploaded_at, list_id
                        """)
                .param("statuses", Arrays.stream(statuses).map(Enum::name).toList())
                .query((row, index) -> new ScreeningList(
                        row.getObject("list_id", UUID.class),
                        row.getString("s3_key"),
                        RestrictedListStatus.valueOf(row.getString("status")),
                        row.getTimestamp("upload_expires_at").toInstant()))
                .list();
    }

    @Override
    public void updateStatus(UUID listId, RestrictedListStatus status, String detail, int entries) {
        jdbc.sql("""
                        UPDATE restricted_lists SET status = :status, status_detail = :detail, entry_count = :entries,
                            status_changed_at = now() WHERE list_id = :id
                        """)
                .param("status", status.name())
                .param("detail", detail)
                .param("entries", entries)
                .param("id", listId)
                .update();
    }
}
