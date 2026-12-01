package com.solidariaplus.membership.membermanagement.infrastructure.persistence.adapter;

import com.solidariaplus.membership.membermanagement.domain.model.CounterName;
import com.solidariaplus.membership.membermanagement.domain.port.output.CountersRepository;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
public class CountersRepositoryAdapter implements CountersRepository {
    private final JdbcClient jdbc;

    public CountersRepositoryAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long nextValue(CounterName name) {
        return jdbc.sql("UPDATE counters SET value = value + 1 WHERE name = :name RETURNING value")
                .param("name", name.name())
                .query(Long.class)
                .single();
    }
}
