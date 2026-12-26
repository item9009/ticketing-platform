package io.github.item9009.ticketing.global;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import io.github.item9009.ticketing.TestcontainersConfiguration;

/** #47: 모니터링 지표는 로컬에서만 열리고, 운영(prod 프로필)에서는 노출하지 않는다 (ADR-014). */
class MonitoringEndpointTest {

    @SpringBootTest
    @AutoConfigureMockMvc
    @Import(TestcontainersConfiguration.class)
    @Nested
    class Local {

        @Autowired
        MockMvc mockMvc;

        @Test
        @DisplayName("#47: 로컬에서는 토큰 없이 Prometheus 지표를 읽을 수 있고, 커넥션 풀·JVM 지표가 있다")
        void prometheusIsOpenLocally() throws Exception {
            mockMvc.perform(get("/actuator/prometheus"))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("hikaricp_connections_active")))
                    .andExpect(content().string(containsString("jvm_memory_used_bytes")));
        }
    }

    @SpringBootTest(properties = {"spring.profiles.active=prod", "DB_URL=unused", "DB_USERNAME=unused",
            "DB_PASSWORD=unused"})
    @AutoConfigureMockMvc
    @Import(TestcontainersConfiguration.class)
    @Nested
    class Prod {

        @Autowired
        MockMvc mockMvc;

        @Test
        @DisplayName("#47: 운영 프로필에서는 Prometheus 지표를 노출하지 않고 health만 열려 있다")
        void prometheusIsNotExposedInProd() throws Exception {
            mockMvc.perform(get("/actuator/prometheus")).andExpect(status().isNotFound());
            mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        }
    }
}
