package com.sentrytx.api;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Proves the whole application context wires up: every bean resolves and
 * auto-configuration is happy. Complements the fast controller slice test.
 */
@SpringBootTest
class ApiServiceApplicationTests {

    @Test
    void contextLoads() {
        // Fails the build if the context cannot start.
    }
}
