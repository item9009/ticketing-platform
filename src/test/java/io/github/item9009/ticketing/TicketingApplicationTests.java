package io.github.item9009.ticketing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.TimeZone;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class TicketingApplicationTests {

    @Autowired
    JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("애플리케이션 컨텍스트가 뜬다 (Flyway 마이그레이션 + Hibernate 스키마 검증 통과)")
    void contextLoads() {
    }

    @Test
    @DisplayName("Flyway V1이 ERD의 7개 테이블을 만든다")
    void flywayCreatesAllTables() {
        List<String> tables = jdbcTemplate.queryForList("""
                SELECT table_name
                FROM information_schema.tables
                WHERE table_schema = DATABASE()
                  AND table_name <> 'flyway_schema_history'
                """, String.class);

        assertThat(tables).containsExactlyInAnyOrder(
                "member", "performance", "seat_grade", "schedule",
                "schedule_seat", "reservation", "reservation_seat");
    }

    @Test
    @DisplayName("ADR-006: JVM과 DB의 시간대가 모두 Asia/Seoul이다")
    void timeZoneIsAsiaSeoul() {
        assertThat(TimeZone.getDefault().getID()).isEqualTo("Asia/Seoul");

        LocalDateTime dbNow = jdbcTemplate.queryForObject("SELECT NOW(6)", LocalDateTime.class);
        assertThat(Duration.between(dbNow, LocalDateTime.now()).abs())
                .as("DB와 JVM의 현재 시각 차이가 크면 시간대가 어긋난 것 (9시간 차이 버그)")
                .isLessThan(Duration.ofMinutes(1));
    }
}
