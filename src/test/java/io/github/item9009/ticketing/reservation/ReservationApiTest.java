package io.github.item9009.ticketing.reservation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import io.github.item9009.ticketing.TestcontainersConfiguration;
import io.github.item9009.ticketing.global.security.JwtProvider;
import io.github.item9009.ticketing.member.domain.Member;
import io.github.item9009.ticketing.member.domain.Role;
import io.github.item9009.ticketing.performance.domain.Performance;
import io.github.item9009.ticketing.performance.domain.PerformanceStatus;
import io.github.item9009.ticketing.performance.domain.Schedule;
import io.github.item9009.ticketing.performance.domain.ScheduleSeat;
import io.github.item9009.ticketing.performance.domain.SeatGrade;
import io.github.item9009.ticketing.performance.domain.SeatStatus;
import jakarta.persistence.EntityManager;

@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, ReservationApiTest.FixedClock.class})
@Transactional
class ReservationApiTest {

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

    @Autowired
    JwtProvider jwtProvider;

    private String token;
    private String otherToken;

    @BeforeEach
    void setUp() {
        token = tokenOf(member("user@example.com"));
        otherToken = tokenOf(member("other@example.com"));
    }

    // ---------- R1 예매 ----------

    @Test
    @DisplayName("P5·P7: 예매하면 즉시 CONFIRMED이고 좌석은 RESERVED, 가격은 등급 가격으로 계산한다")
    void reserve() throws Exception {
        Performance performance = openPerformance(NOW);
        SeatGrade r = grade(performance, "R", 132000);
        SeatGrade s = grade(performance, "S", 99000);
        Schedule schedule = schedule(performance, LocalDateTime.of(2026, 12, 20, 19, 0));
        ScheduleSeat seat1 = seat(schedule, r, "3", 7);
        ScheduleSeat seat2 = seat(schedule, s, "3", 8);

        reserve(token, schedule, seat2, seat1)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("/api/v1/reservations/R20261220-[A-Z2-9]{6}")))
                .andExpect(jsonPath("$.reservationNo", matchesPattern("R20261220-[2-9A-HJ-NP-Z]{6}")))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.performanceTitle").value("겨울 팝업 콘서트"))
                .andExpect(jsonPath("$.scheduleStartAt").value("2026-12-20T19:00:00"))
                .andExpect(jsonPath("$.seats[*].seatNumber", contains(7, 8)))
                .andExpect(jsonPath("$.seats[*].gradeName", contains("R", "S")))
                .andExpect(jsonPath("$.seats[*].price", contains(132000, 99000)))
                .andExpect(jsonPath("$.totalPrice").value(231000))
                .andExpect(jsonPath("$.confirmedAt").value("2026-12-14T20:00:00"));

        assertThat(seatStatuses(seat1, seat2)).containsOnly(SeatStatus.RESERVED);
    }

    @Test
    @DisplayName("P2: 한 번에 4석까지 예매할 수 있다")
    void reserveFourSeats() throws Exception {
        Fixture f = fixture(NOW, NOW.plusDays(1), 4);

        reserve(token, f.schedule, f.seats).andExpect(status().isCreated())
                .andExpect(jsonPath("$.seats.length()").value(4));
    }

    @Test
    @DisplayName("P2: 5석 이상은 400 RESERVATION_SEAT_COUNT_EXCEEDED")
    void reserveTooManySeats() throws Exception {
        Fixture f = fixture(NOW, NOW.plusDays(1), 5);

        reserve(token, f.schedule, f.seats)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RESERVATION_SEAT_COUNT_EXCEEDED"));
        assertThat(seatStatuses(f.seats)).containsOnly(SeatStatus.AVAILABLE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"scheduleSeatIds\": [1]}",
            "{\"scheduleId\": 1, \"scheduleSeatIds\": []}",
            "{\"scheduleId\": 1}",
            "{\"scheduleId\": 1, \"scheduleSeatIds\": [1, 1]}",
            "{\"scheduleId\": 1, \"scheduleSeatIds\": [null]}",
            "{\"scheduleId\": \"abc\", \"scheduleSeatIds\": [1]}"
    })
    @DisplayName("P2: 좌석 목록이 비었거나 중복되는 등 형식이 틀리면 400 INVALID_INPUT")
    void reserveInvalidInput(String body) throws Exception {
        mockMvc.perform(post("/api/v1/reservations")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("로그인하지 않으면 401 AUTH_UNAUTHORIZED")
    void reserveWithoutLogin() throws Exception {
        mockMvc.perform(post("/api/v1/reservations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"scheduleId\": 1, \"scheduleSeatIds\": [1]}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("AUTH_UNAUTHORIZED"));
    }

    @Test
    @DisplayName("P9: 없는 회차와 READY 공연의 회차는 404 SCHEDULE_NOT_FOUND")
    void reserveScheduleNotFound() throws Exception {
        Performance ready = performance(NOW);
        Schedule readySchedule = schedule(ready, NOW.plusDays(1));
        ScheduleSeat seat = seat(readySchedule, grade(ready, "R", 132000), "1", 1);

        reserve(token, readySchedule.getId(), seat.getId())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SCHEDULE_NOT_FOUND"));
        reserve(token, 999_999L, seat.getId())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("SCHEDULE_NOT_FOUND"));
    }

    @Test
    @DisplayName("P9: CLOSED 공연은 409 PERFORMANCE_NOT_OPEN")
    void reserveClosedPerformance() throws Exception {
        Fixture f = fixture(NOW, NOW.plusDays(1), 1);
        f.performance.changeStatus(PerformanceStatus.CLOSED);

        reserve(token, f.schedule, f.seats)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PERFORMANCE_NOT_OPEN"));
    }

    @ParameterizedTest(name = "오픈 {0}분 뒤 → {1}")
    @CsvSource({
            "1, 409",
            "0, 201"
    })
    @DisplayName("P4: 예매 오픈 시각 전이면 409 BOOKING_NOT_OPENED, 오픈 시각부터 예매할 수 있다")
    void reserveBeforeOpen(long opensIn, int expectedStatus) throws Exception {
        Fixture f = fixture(NOW.plusMinutes(opensIn), NOW.plusDays(1), 1);

        ResultActions result = reserve(token, f.schedule, f.seats).andExpect(status().is(expectedStatus));
        if (expectedStatus == 409) {
            result.andExpect(jsonPath("$.code").value("BOOKING_NOT_OPENED"));
        }
    }

    @ParameterizedTest(name = "회차 시작 {0}분 전 → {1}")
    @CsvSource({
            "60, 409",
            "30, 409",
            "61, 201"
    })
    @DisplayName("P8: 회차 시작 1시간 전부터는 409 BOOKING_CLOSED")
    void reserveAfterDeadline(long startsIn, int expectedStatus) throws Exception {
        Fixture f = fixture(NOW, NOW.plusMinutes(startsIn), 1);

        ResultActions result = reserve(token, f.schedule, f.seats).andExpect(status().is(expectedStatus));
        if (expectedStatus == 409) {
            result.andExpect(jsonPath("$.code").value("BOOKING_CLOSED"));
        }
    }

    @Test
    @DisplayName("다른 회차의 좌석이나 없는 좌석이 섞이면 400 SEAT_NOT_IN_SCHEDULE")
    void reserveSeatOfOtherSchedule() throws Exception {
        Fixture f = fixture(NOW, NOW.plusDays(1), 1);
        Schedule other = schedule(f.performance, NOW.plusDays(2));
        ScheduleSeat otherSeat = seat(other, f.grade, "1", 1);

        reserve(token, f.schedule.getId(), f.seats[0].getId(), otherSeat.getId())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SEAT_NOT_IN_SCHEDULE"));
        reserve(token, f.schedule.getId(), f.seats[0].getId(), 999_999L)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SEAT_NOT_IN_SCHEDULE"));
        assertThat(seatStatuses(f.seats[0], otherSeat)).containsOnly(SeatStatus.AVAILABLE);
    }

    @Test
    @DisplayName("P3: 같은 회차에 이미 3석을 예매했으면 1석까지만 더 예매할 수 있다")
    void reserveMemberLimit() throws Exception {
        Fixture f = fixture(NOW, NOW.plusDays(1), 6);
        reserve(token, f.schedule, f.seats[0], f.seats[1], f.seats[2]).andExpect(status().isCreated());

        reserve(token, f.schedule, f.seats[3], f.seats[4])
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_MEMBER_LIMIT_EXCEEDED"));
        reserve(token, f.schedule, f.seats[3]).andExpect(status().isCreated());
        // 다른 회원은 따로 셉니다.
        reserve(otherToken, f.schedule, f.seats[4], f.seats[5]).andExpect(status().isCreated());
    }

    @Test
    @DisplayName("P3: 취소한 예매의 좌석은 회차당 한도에 세지 않는다")
    void reserveMemberLimitExcludesCancelled() throws Exception {
        Fixture f = fixture(NOW, NOW.plusDays(2), 8);
        String reservationNo = reservationNo(
                reserve(token, f.schedule, f.seats[0], f.seats[1], f.seats[2], f.seats[3]));
        cancel(token, reservationNo).andExpect(status().isOk());

        reserve(token, f.schedule, f.seats[4], f.seats[5], f.seats[6], f.seats[7])
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("P7: 이미 예매된 좌석이 하나라도 있으면 409 SEAT_ALREADY_RESERVED, 나머지 좌석도 그대로 둔다")
    void reserveAlreadyReservedSeat() throws Exception {
        Fixture f = fixture(NOW, NOW.plusDays(1), 2);
        reserve(otherToken, f.schedule, f.seats[0]).andExpect(status().isCreated());

        reserve(token, f.schedule, f.seats[1], f.seats[0])
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEAT_ALREADY_RESERVED"));
        assertThat(seatStatus(f.seats[1])).isEqualTo(SeatStatus.AVAILABLE);
    }

    // ---------- R2 내 예매 목록 ----------

    @Test
    @DisplayName("내 예매 목록: 최신순, 내 예매만, 좌석 수와 취소 가능 여부(P6)를 보여준다")
    void myReservations() throws Exception {
        Fixture soon = fixture(NOW, NOW.plusHours(23), 2);
        Fixture later = fixture(NOW, NOW.plusDays(3), 2);
        String first = reservationNo(reserve(token, soon.schedule, soon.seats));
        String second = reservationNo(reserve(token, later.schedule, later.seats[0]));
        reserve(otherToken, later.schedule, later.seats[1]).andExpect(status().isCreated());

        mockMvc.perform(get("/api/v1/members/me/reservations").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].reservationNo", contains(second, first)))
                .andExpect(jsonPath("$.content[*].seatCount", contains(1, 2)))
                .andExpect(jsonPath("$.content[*].cancellable", contains(true, false)))
                .andExpect(jsonPath("$.content[0].venueName").value("블루스퀘어 홀"))
                .andExpect(jsonPath("$.content[0].totalPrice").value(132000))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.hasNext").value(false));
    }

    @Test
    @DisplayName("내 예매 목록: 상태로 거르고 페이지를 나눈다")
    void myReservationsFilterAndPaging() throws Exception {
        Fixture f = fixture(NOW, NOW.plusDays(3), 3);
        String cancelled = reservationNo(reserve(token, f.schedule, f.seats[0]));
        cancel(token, cancelled).andExpect(status().isOk());
        String confirmed1 = reservationNo(reserve(token, f.schedule, f.seats[1]));
        String confirmed2 = reservationNo(reserve(token, f.schedule, f.seats[2]));

        mockMvc.perform(get("/api/v1/members/me/reservations").header("Authorization", token)
                        .param("status", "CANCELLED"))
                .andExpect(jsonPath("$.content[*].reservationNo", contains(cancelled)))
                .andExpect(jsonPath("$.content[0].cancellable").value(false));
        mockMvc.perform(get("/api/v1/members/me/reservations").header("Authorization", token)
                        .param("status", "CONFIRMED").param("size", "1"))
                .andExpect(jsonPath("$.content[*].reservationNo", contains(confirmed2)))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(true));
        mockMvc.perform(get("/api/v1/members/me/reservations").header("Authorization", token)
                        .param("status", "CONFIRMED").param("size", "1").param("page", "1"))
                .andExpect(jsonPath("$.content[*].reservationNo", contains(confirmed1)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"status=PENDING", "status=abc", "page=2147483647&size=100"})
    @DisplayName("내 예매 목록: 잘못된 파라미터는 400 INVALID_INPUT")
    void myReservationsInvalidParameter(String query) throws Exception {
        mockMvc.perform(get("/api/v1/members/me/reservations?" + query).header("Authorization", token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    // ---------- R3 예매 상세 ----------

    @Test
    @DisplayName("ADR-007: 예매번호로 내 예매 상세를 조회한다")
    void reservationDetail() throws Exception {
        Fixture f = fixture(NOW, LocalDateTime.of(2026, 12, 20, 19, 0), 2);
        String reservationNo = reservationNo(reserve(token, f.schedule, f.seats));

        mockMvc.perform(get("/api/v1/reservations/" + reservationNo).header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservationNo").value(reservationNo))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.venueName").value("블루스퀘어 홀"))
                .andExpect(jsonPath("$.seats[*].seatNumber", contains(1, 2)))
                .andExpect(jsonPath("$.totalPrice").value(264000))
                .andExpect(jsonPath("$.cancelledAt", nullValue()))
                .andExpect(jsonPath("$.cancellable").value(true))
                .andExpect(jsonPath("$.id").doesNotExist());
    }

    @Test
    @DisplayName("ADR-007: 남의 예매와 없는 예매는 모두 404 RESERVATION_NOT_FOUND")
    void reservationDetailNotFound() throws Exception {
        Fixture f = fixture(NOW, NOW.plusDays(3), 1);
        String othersReservation = reservationNo(reserve(otherToken, f.schedule, f.seats));

        for (String reservationNo : new String[] {othersReservation, "R20261220-ZZZZZZ"}) {
            mockMvc.perform(get("/api/v1/reservations/" + reservationNo).header("Authorization", token))
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
        }
    }

    // ---------- R4 예매 취소 ----------

    @Test
    @DisplayName("P6: 회차 시작 24시간 전보다 이전이면 취소되고 좌석은 AVAILABLE로 돌아간다")
    void cancelReservation() throws Exception {
        Fixture f = fixture(NOW, NOW.plusHours(24).plusMinutes(1), 2);
        String reservationNo = reservationNo(reserve(token, f.schedule, f.seats));

        cancel(token, reservationNo)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledAt").value("2026-12-14T20:00:00"))
                .andExpect(jsonPath("$.cancellable").value(false))
                .andExpect(jsonPath("$.seats.length()").value(2));

        assertThat(seatStatuses(f.seats)).containsOnly(SeatStatus.AVAILABLE);
        // 풀린 좌석은 다시 예매할 수 있습니다.
        reserve(otherToken, f.schedule, f.seats).andExpect(status().isCreated());
    }

    @ParameterizedTest(name = "회차 시작 {0}분 전")
    @ValueSource(longs = {24 * 60, 23 * 60})
    @DisplayName("P6: 회차 시작 24시간 전부터는 409 CANCEL_PERIOD_EXPIRED, 좌석은 그대로")
    void cancelAfterDeadline(long startsIn) throws Exception {
        Fixture f = fixture(NOW, NOW.plusMinutes(startsIn), 1);
        String reservationNo = reservationNo(reserve(token, f.schedule, f.seats));

        cancel(token, reservationNo)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANCEL_PERIOD_EXPIRED"));
        assertThat(seatStatus(f.seats[0])).isEqualTo(SeatStatus.RESERVED);
    }

    @Test
    @DisplayName("이미 취소한 예매를 다시 취소하면 409 RESERVATION_ALREADY_CANCELLED")
    void cancelTwice() throws Exception {
        Fixture f = fixture(NOW, NOW.plusDays(3), 1);
        String reservationNo = reservationNo(reserve(token, f.schedule, f.seats));
        cancel(token, reservationNo).andExpect(status().isOk());

        cancel(token, reservationNo)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_ALREADY_CANCELLED"));
    }

    @Test
    @DisplayName("ADR-007: 남의 예매는 취소할 수 없고 404 RESERVATION_NOT_FOUND")
    void cancelOthersReservation() throws Exception {
        Fixture f = fixture(NOW, NOW.plusDays(3), 1);
        String reservationNo = reservationNo(reserve(otherToken, f.schedule, f.seats));

        cancel(token, reservationNo)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_FOUND"));
        assertThat(seatStatus(f.seats[0])).isEqualTo(SeatStatus.RESERVED);
    }

    // ---------- helpers ----------

    private record Fixture(Performance performance, SeatGrade grade, Schedule schedule, ScheduleSeat[] seats) {
    }

    /** OPEN 공연 + R등급(132,000원) + 회차 1개 + 좌석 n개 */
    private Fixture fixture(LocalDateTime bookingOpenAt, LocalDateTime startAt, int seatCount) {
        Performance performance = openPerformance(bookingOpenAt);
        SeatGrade grade = grade(performance, "R", 132000);
        Schedule schedule = schedule(performance, startAt);
        ScheduleSeat[] seats = new ScheduleSeat[seatCount];
        for (int i = 0; i < seatCount; i++) {
            seats[i] = seat(schedule, grade, "1", i + 1);
        }
        return new Fixture(performance, grade, schedule, seats);
    }

    private ResultActions reserve(String token, Schedule schedule, ScheduleSeat... seats) throws Exception {
        return reserve(token, schedule.getId(), Arrays.stream(seats).map(ScheduleSeat::getId).toArray(Long[]::new));
    }

    private ResultActions reserve(String token, Long scheduleId, Long... seatIds) throws Exception {
        String ids = Arrays.stream(seatIds).map(String::valueOf).collect(Collectors.joining(","));
        return mockMvc.perform(post("/api/v1/reservations")
                .header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"scheduleId\": " + scheduleId + ", \"scheduleSeatIds\": [" + ids + "]}"));
    }

    private ResultActions cancel(String token, String reservationNo) throws Exception {
        return mockMvc.perform(post("/api/v1/reservations/" + reservationNo + "/cancel")
                .header("Authorization", token));
    }

    private String reservationNo(ResultActions result) throws Exception {
        String body = result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.reservationNo");
    }

    /** 영속성 컨텍스트가 아니라 DB에 반영된 상태를 확인합니다. */
    private List<SeatStatus> seatStatuses(ScheduleSeat... seats) {
        em.flush();
        em.clear();
        return Arrays.stream(seats).map(seat -> em.find(ScheduleSeat.class, seat.getId()).getStatus()).toList();
    }

    private SeatStatus seatStatus(ScheduleSeat seat) {
        return seatStatuses(seat).getFirst();
    }

    private Member member(String email) {
        Member member = Member.user(email, "{noop}password", "회원");
        em.persist(member);
        return member;
    }

    private String tokenOf(Member member) {
        return "Bearer " + jwtProvider.issue(member.getId(), Role.USER);
    }

    private Performance performance(LocalDateTime bookingOpenAt) {
        Performance performance = Performance.builder()
                .title("겨울 팝업 콘서트")
                .venueName("블루스퀘어 홀")
                .startDate(LocalDate.of(2026, 12, 1))
                .endDate(LocalDate.of(2026, 12, 31))
                .runningMinutes(120)
                .bookingOpenAt(bookingOpenAt)
                .build();
        em.persist(performance);
        return performance;
    }

    private Performance openPerformance(LocalDateTime bookingOpenAt) {
        Performance performance = performance(bookingOpenAt);
        performance.changeStatus(PerformanceStatus.OPEN);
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
}
