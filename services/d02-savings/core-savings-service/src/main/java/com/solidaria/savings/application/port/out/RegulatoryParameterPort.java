package com.solidaria.savings.application.port.out;

import com.solidaria.savings.domain.RegulatoryParameterSet;

public interface RegulatoryParameterPort {

    /** The version in force. */
    RegulatoryParameterSet current();
}
