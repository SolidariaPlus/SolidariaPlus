package com.solidaria.savings;

import com.solidaria.savings.support.TestInfrastructureInitializer;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;

@Tag("integration")
@SpringBootTest
@ContextConfiguration(initializers = TestInfrastructureInitializer.class)
class CoreSavingsApplicationTests {

    @Test
    void contextLoads() {}
}
