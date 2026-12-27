package com.solidariaplus.tellertreasury.tellertransactions.adapter.output.cache;

import com.solidariaplus.tellertreasury.tellertransactions.adapter.config.OutboundAdapter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** The Valkey user of the service may only touch keys under its prefix. */
@Component
@OutboundAdapter
public class ValkeyKeys {

    private final String prefix;

    public ValkeyKeys(@Value("${solidaria.teller.cache.key-prefix}") String prefix) {
        this.prefix = prefix;
    }

    String of(String kind, Object id) {
        return prefix + kind + ":" + id;
    }
}
