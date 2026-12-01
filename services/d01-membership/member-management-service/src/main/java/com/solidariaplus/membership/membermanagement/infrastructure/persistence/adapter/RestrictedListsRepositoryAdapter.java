package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.RestrictedList;
import com.solidariaplus.membership.membermanagement.domain.port.output.RestrictedListsRepository;
import java.sql.Timestamp;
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
                        INSERT INTO restricted_lists (list_id, name, description, s3_key, uploaded_at, uploaded_by_sub)
                        VALUES (:id, :name, :description, :key, :uploadedAt, :uploadedBy)
                        """)
                .param("id", list.listId())
                .param("name", list.name())
                .param("description", list.description())
                .param("key", list.s3Key())
                .param("uploadedAt", Timestamp.from(list.uploadedAt()))
                .param("uploadedBy", list.uploadedBySub())
                .update();
    }
}
