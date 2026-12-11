package com.solidariaplus.smoke;

import org.springframework.boot.SpringBootVersion;

/** What the sample service was built and runs with. */
public interface BuildInfo {

    static int javaVersion() {
        return Runtime.version().feature();
    }

    static String springBootVersion() {
        return SpringBootVersion.getVersion();
    }
}
