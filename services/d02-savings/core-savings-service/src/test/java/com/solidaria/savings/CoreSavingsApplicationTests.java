package com.solidaria.savings;

import com.solidaria.savings.support.TestInfrastructureInitializer;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ContextConfiguration;

@SpringBootTest
@ContextConfiguration(initializers = TestInfrastructureInitializer.class)
class CoreSavingsApplicationTests {

    @Test
    void contextLoads() {}
}
