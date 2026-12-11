package com.solidariaplus.smoke;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class BuildInfoTest {

    @Test
    void runsOnTheJavaToolchainOfTheMonorepo() {
        assertThat(BuildInfo.javaVersion()).isEqualTo(21);
    }

    @Test
    void resolvesSpringBootThroughTheConventionPlugin() {
        assertThat(BuildInfo.springBootVersion()).startsWith("4.");
    }
}
