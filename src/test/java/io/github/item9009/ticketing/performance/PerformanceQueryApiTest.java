package io.github.item9009.ticketing.performance;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import io.github.item9009.ticketing.TestcontainersConfiguration;
import io.github.item9009.ticketing.performance.domain.Performance;
import io.github.item9009.ticketing.performance.domain.PerformanceStatus;
import io.github.item9009.ticketing.performance.domain.Schedule;
import io.github.item9009.ticketing.performance.domain.ScheduleSeat;
import io.github.item9009.ticketing.performance.domain.SeatGrade;
import io.github.item9009.ticketing.performance.domain.SeatStatus;
import jakarta.persistence.EntityManager;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, PerformanceQueryApiTest.FixedClock.class})
@Transactional
class PerformanceQueryApiTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 14, 20, 0);

    @TestConfiguration(proxyBeanMethods = false)
    static class FixedClock {

        @Bean
        @Primary
        Clock fixedClock() {
            ZoneId seoul = ZoneId.of("Asia/Seoul");
            return Clock.fixed(NOW.atZone(seoul).toInstant(), seoul);
        }
    }

    @Autowired
    MockMvc mockMvc;

    @Autowired
    EntityManager em;

    @Test
    @DisplayName("P9: 목록에는 READY를 빼고, 예매 오픈 일시 최신순으로 최저가와 함께 보여준다")
    void listExcludesReady() throws Exception {
        Performance open = performance("오픈", PerformanceStatus.OPEN, NOW);
        grade(open, "VIP", 154000);
        grade(open, "S", 99000);
        performance("마감", PerformanceStatus.CLOSED, NOW.minusDays(1));
        performance("준비", PerformanceStatus.READY, NOW.plusDays(1));

        mockMvc.perform(get("/api/v1/performances"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].title", contains("오픈", "마감")))
                .andExpect(jsonPath("$.content[0].minPrice").value(99000))
                .andExpect(jsonPath("$.content[0].bookingOpenAt").value("2026-12-14T20:00:00"))
                .andExpect(jsonPath("$.content[1].minPrice", nullValue()))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.hasNext").value(false));

        mockMvc.perform(get("/api/v1/performances").param("status", "CLOSED"))
                .andExpect(jsonPath("$.content[*].title", contains("마감")));
    }

    @Test
    @DisplayName("목록: 페이지 크기는 100을 넘지 않고 정렬을 바꿀 수 있다")
    void listPaging() throws Exception {
        performance("나", PerformanceStatus.OPEN, NOW);
        performance("가", PerformanceStatus.OPEN, NOW.minusDays(1));

        mockMvc.perform(get("/api/v1/performances").param("size", "1").param("sort", "title,asc"))
                .andExpect(jsonPath("$.content[*].title", contains("가")))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(true));
        mockMvc.perform(get("/api/v1/performances").param("size", "1000"))
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    @DisplayName("공연이나 회차가 없으면 빈 목록")
    void emptyResults() throws Exception {
        mockMvc.perform(get("/api/v1/performances"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());

        Performance performance = performance("공연", PerformanceStatus.OPEN, NOW);
        mockMvc.perform(get("/api/v1/performances/" + performance.getId() + "/schedules"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/performances?status=READY",
            "/api/v1/performances?status=abc",
            "/api/v1/performances?sort=password,asc",
            "/api/v1/performances?sort=bookingOpenAt,desc,ignorecase",
            "/api/v1/performances?page=2147483647&size=100",
            "/api/v1/performances/abc",
            "/api/v1/schedules/abc/seats"
    })
    @DisplayName("잘못된 파라미터는 400 INVALID_INPUT")
    void invalidParameter(String url) throws Exception {
        mockMvc.perform(get(url))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("P9: 상세는 CLOSED까지 보이고 READY와 없는 공연은 404")
    void detail() throws Exception {
        Performance closed = performance("마감", PerformanceStatus.CLOSED, NOW);
        grade(closed, "VIP", 154000);
        Performance ready = performance("준비", PerformanceStatus.READY, NOW);

        mockMvc.perform(get("/api/v1/performances/" + closed.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.seatGrades[0].name").value("VIP"));

        for (String path : new String[] {"", "/schedules"}) {
            for (Long id : new Long[] {ready.getId(), 999_999L}) {
                mockMvc.perform(get("/api/v1/performances/" + id + path))
                        .andExpect(status().isNotFound())
                        .andExpect(jsonPath("$.code").value("PERFORMANCE_NOT_FOUND"));
            }
        }
    }

    @ParameterizedTest(name = "{0} 오픈 {1}분 뒤, 시작 {2}분 뒤 → {3}")
    @CsvSource({
            "OPEN,   0,  61, true",
            "OPEN,   1, 600, false",
            "OPEN,   0,  60, false",
            "CLOSED, 0, 600, false"
    })
    @DisplayName("P4·P8·P9: 회차의 bookable")
    void bookable(PerformanceStatus status, long opensIn, long startsIn, boolean expected) throws Exception {
        Performance performance = performance("공연", status, NOW.plusMinutes(opensIn));
        schedule(performance, NOW.plusMinutes(startsIn));

        mockMvc.perform(get("/api/v1/performances/" + performance.getId() + "/schedules"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].bookable").value(expected));
    }

    @Test
    @DisplayName("ADR-004: 회차는 시작 시각순이며 잔여석은 AVAILABLE 좌석 수")
    void scheduleSeatCounts() throws Exception {
        Performance performance = performance("공연", PerformanceStatus.OPEN, NOW);
        SeatGrade grade = grade(performance, "R", 132000);
        Schedule later = schedule(performance, NOW.plusDays(2));
        Schedule earlier = schedule(performance, NOW.plusDays(1));
        seat(earlier, grade, "1", 1);
        reserve(seat(earlier, grade, "1", 2));

        mockMvc.perform(get("/api/v1/performances/" + performance.getId() + "/schedules"))
                .andExpect(jsonPath("$[*].scheduleId",
                        contains(earlier.getId().intValue(), later.getId().intValue())))
                .andExpect(jsonPath("$[0].totalSeats").value(2))
                .andExpect(jsonPath("$[0].remainingSeats").value(1))
                .andExpect(jsonPath("$[1].totalSeats").value(0));
    }

    @Test
    @DisplayName("좌석 배치도: 등급별 잔여석과 구역·열·번호순 좌석")
    void seatMap() throws Exception {
        Performance performance = performance("공연", PerformanceStatus.OPEN, NOW);
        SeatGrade vip = grade(performance, "VIP", 154000);
        SeatGrade standard = grade(performance, "S", 99000);
        Schedule schedule = schedule(performance, NOW.plusDays(1));
        seat(schedule, standard, "10", 1);
        seat(schedule, vip, "2", 2);
        reserve(seat(schedule, vip, "2", 1));

        mockMvc.perform(get("/api/v1/schedules/" + schedule.getId() + "/seats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.performanceId").value(performance.getId()))
                .andExpect(jsonPath("$.grades[*].name", contains("VIP", "S")))
                .andExpect(jsonPath("$.grades[0].totalSeats").value(2))
                .andExpect(jsonPath("$.grades[0].remainingSeats").value(1))
                .andExpect(jsonPath("$.seats[*].seatRow", contains("2", "2", "10")))
                .andExpect(jsonPath("$.seats[*].seatNumber", contains(1, 2, 1)))
                .andExpect(jsonPath("$.seats[0].status").value("RESERVED"));
    }

    @Test
    @DisplayName("P9: READY 공연의 회차와 없는 회차의 좌석은 404 SCHEDULE_NOT_FOUND")
    void seatMapNotFound() throws Exception {
        Schedule ready = schedule(performance("준비", PerformanceStatus.READY, NOW), NOW.plusDays(1));

        for (Long id : new Long[] {ready.getId(), 999_999L}) {
            mockMvc.perform(get("/api/v1/schedules/" + id + "/seats"))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("SCHEDULE_NOT_FOUND"));
        }
    }

    // 관리자 API가 아직 없어 저장과 상태 변경을 직접 합니다.
    private Performance performance(String title, PerformanceStatus status, LocalDateTime bookingOpenAt) {
        Performance performance = Performance.builder()
                .title(title)
                .venueName("블루스퀘어 홀")
                .startDate(LocalDate.of(2026, 12, 14))
                .endDate(LocalDate.of(2026, 12, 31))
                .runningMinutes(120)
                .bookingOpenAt(bookingOpenAt)
                .build();
        em.persist(performance);
        em.createQuery("update Performance p set p.status = :status where p.id = :id")
                .setParameter("status", status)
                .setParameter("id", performance.getId())
                .executeUpdate();
        em.refresh(performance);
        return performance;
    }

    private SeatGrade grade(Performance performance, String name, int price) {
        SeatGrade grade = SeatGrade.of(performance, name, price);
        em.persist(grade);
        return grade;
    }

    private Schedule schedule(Performance performance, LocalDateTime startAt) {
        Schedule schedule = Schedule.of(performance, startAt);
        em.persist(schedule);
        return schedule;
    }

    private ScheduleSeat seat(Schedule schedule, SeatGrade grade, String row, int number) {
        ScheduleSeat seat = ScheduleSeat.of(schedule, grade, "A", row, number);
        em.persist(seat);
        return seat;
    }

    private void reserve(ScheduleSeat seat) {
        em.createQuery("update ScheduleSeat s set s.status = :status where s.id = :id")
                .setParameter("status", SeatStatus.RESERVED)
                .setParameter("id", seat.getId())
                .executeUpdate();
    }
}
