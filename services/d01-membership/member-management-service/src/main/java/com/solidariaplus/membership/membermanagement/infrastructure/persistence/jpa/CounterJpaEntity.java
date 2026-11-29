package com.solidariaplus.membership.membermanagement.infrastructure.persistence.jpa;

import jakarta.persistence.*;

@Entity
@Table(name = "counters")
public class CounterJpaEntity {
    @Id
    @Enumerated(EnumType.STRING)
    @Column(name = "name", nullable = false, length = 30)
    private String name;

    @Column(name = "value", nullable = false)
    private long value;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public long getValue() {
        return value;
    }

    public void setValue(long value) {
        this.value = value;
    }
}
