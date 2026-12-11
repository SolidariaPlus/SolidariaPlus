package com.solidaria.savings.domain.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.solidaria.savings.domain.MoneyCents;
import com.solidaria.savings.domain.RegulatoryParameterSet;
import com.solidaria.savings.domain.service.PrudentialEvaluationResult.BelowDepositCapFloor;
import com.solidaria.savings.domain.service.PrudentialEvaluationResult.LimitBreachDetected;
import com.solidaria.savings.domain.service.PrudentialEvaluationResult.Ok;
import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;

class PrudentialLimitEvaluatorTest {

    private final PrudentialLimitEvaluator evaluator = new PrudentialLimitEvaluator();

    private RegulatoryParameterSet defaultParams() {
        return new RegulatoryParameterSet("v1", MoneyCents.of(1000000));
    }

    @Test
    void belowThresholdReturnsOk() {
        RegulatoryParameterSet params = defaultParams();
        var result = evaluator.evaluate(params, MoneyCents.of(500000), MoneyCents.of(10000));
        assertThat(result).isInstanceOf(Ok.class);
    }

    @Test
    void exceedsResuThresholdReturnsN04Breach() {
        RegulatoryParameterSet params = defaultParams();
        var result = evaluator.evaluate(params, MoneyCents.of(900000), MoneyCents.of(200000));
        assertThat(result).isInstanceOf(LimitBreachDetected.class);
        LimitBreachDetected breach = (LimitBreachDetected) result;
        assertThat(breach.regulationCode()).isEqualTo("N-04");
    }

    @Test
    void exactlyAtThresholdReturnsOk() {
        RegulatoryParameterSet params = defaultParams();
        var result = evaluator.evaluate(params, MoneyCents.of(990000), MoneyCents.of(10000));
        assertThat(result).isInstanceOf(Ok.class);
    }

    @Test
    void exceedsDepositCapReturnsN03Breach() {
        RegulatoryParameterSet params = new RegulatoryParameterSet(
                "v1",
                MoneyCents.of(1000000),
                new BigDecimal("5"),
                MoneyCents.of(0),
                MoneyCents.of(0),
                120,
                Duration.ofMinutes(5));
        var result = evaluator.evaluate(params, MoneyCents.of(100000), MoneyCents.of(10000));
        assertThat(result).isInstanceOf(LimitBreachDetected.class);
        LimitBreachDetected breach = (LimitBreachDetected) result;
        assertThat(breach.regulationCode()).isEqualTo("N-03");
    }

    @Test
    void atDepositCapReturnsOk() {
        RegulatoryParameterSet params = new RegulatoryParameterSet(
                "v1",
                MoneyCents.of(1000000),
                new BigDecimal("5"),
                MoneyCents.of(0),
                MoneyCents.of(0),
                120,
                Duration.ofMinutes(5));
        var result = evaluator.evaluate(params, MoneyCents.of(100000), MoneyCents.of(5000));
        assertThat(result).isInstanceOf(Ok.class);
    }

    @Test
    void belowFloorReturnsWarning() {
        RegulatoryParameterSet params = new RegulatoryParameterSet(
                "v1",
                MoneyCents.of(1000000),
                new BigDecimal("5"),
                MoneyCents.of(50000),
                MoneyCents.of(0),
                120,
                Duration.ofMinutes(5));
        var result = evaluator.evaluate(params, MoneyCents.of(30000), MoneyCents.of(1000));
        assertThat(result).isInstanceOf(BelowDepositCapFloor.class);
    }

    @Test
    void atFloorReturnsOk() {
        RegulatoryParameterSet params = new RegulatoryParameterSet(
                "v1",
                MoneyCents.of(1000000),
                new BigDecimal("5"),
                MoneyCents.of(50000),
                MoneyCents.of(0),
                120,
                Duration.ofMinutes(5));
        var result = evaluator.evaluate(params, MoneyCents.of(50000), MoneyCents.of(1000));
        assertThat(result).isInstanceOf(Ok.class);
    }

    @Test
    void n04BreachTakesPrecedenceOverN03() {
        RegulatoryParameterSet params = new RegulatoryParameterSet(
                "v1",
                MoneyCents.of(1000000),
                new BigDecimal("5"),
                MoneyCents.of(0),
                MoneyCents.of(0),
                120,
                Duration.ofMinutes(5));
        var result = evaluator.evaluate(params, MoneyCents.of(950000), MoneyCents.of(100000));
        assertThat(result).isInstanceOf(LimitBreachDetected.class);
        LimitBreachDetected breach = (LimitBreachDetected) result;
        assertThat(breach.regulationCode()).isEqualTo("N-04");
    }
}
