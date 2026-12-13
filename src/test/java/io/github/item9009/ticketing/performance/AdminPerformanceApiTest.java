package io.github.item9009.ticketing.performance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

import io.github.item9009.ticketing.TestcontainersConfiguration;
import io.github.item9009.ticketing.global.security.JwtProvider;
import io.github.item9009.ticketing.member.domain.Role;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminPerformanceApiTest {

    private static final String BASE = "/api/v1/admin/performances";

    private static final String PERFORMANCE = """
            {"title": "겨울 팝업 콘서트", "venueName": "블루스퀘어 홀",
             "startDate": "2026-12-20", "endDate": "2026-12-31", "runningMinutes": 120,
             "bookingOpenAt": "2026-12-14T20:00:00",
             "seatGrades": [{"name": "VIP", "price": 154000}, {"name": "R", "price": 132000}]}
            """;

    private static final String SCHEDULE = """
            {"startAt": "2026-12-20T19:00:00", "seatLayout": [
              {"section": "A", "seatRow": "1", "seatNumberFrom": 1, "seatNumberTo": 3, "gradeName": "VIP"},
              {"section": "B", "seatRow": "1", "seatNumberFrom": 1, "seatNumberTo": 2, "gradeName": "R"}]}
            """;

    @Autowired
    MockMvc mockMvc;

    @Autowired
    JwtProvider jwtProvider;

    @Test
    @DisplayName("M1~M3: 등록 → 공개 → 회차 생성 후 공개 API에서 좌석이 보인다")
    void registerAndQuery() throws Exception {
        String body = send(post(BASE), PERFORMANCE)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("READY"))
                .andExpect(jsonPath("$.seatGrades[*].name", contains("VIP", "R")))
                .andReturn().getResponse().getContentAsString();
        int id = JsonPath.read(body, "$.performanceId");

        send(patch(BASE + "/" + id + "/status"), "{\"status\": \"OPEN\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OPEN"));

        String schedule = send(post(BASE + "/" + id + "/schedules"), SCHEDULE)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalSeats").value(5))
                .andReturn().getResponse().getContentAsString();
        int scheduleId = JsonPath.read(schedule, "$.scheduleId");

        mockMvc.perform(get("/api/v1/schedules/" + scheduleId + "/seats"))
                .andExpect(jsonPath("$.grades[0].remainingSeats").value(3))
                .andExpect(jsonPath("$.grades[1].remainingSeats").value(2));
    }

    @Test
    @DisplayName("M1: Location 헤더는 공개 상세 URL")
    void location() throws Exception {
        String location = send(post(BASE), PERFORMANCE)
                .andReturn().getResponse().getHeader("Location");

        assertThat(location).matches("/api/v1/performances/\\d+");
    }

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(delimiter = '|', textBlock = """
            "endDate": "2026-12-31"                | "endDate": "2026-12-19"
            "bookingOpenAt": "2026-12-14T20:00:00" | "bookingOpenAt": "2026-12-20T00:00:01"
            "bookingOpenAt": "2026-12-14T20:00:00" | "bookingOpenAt": "오늘"
            "runningMinutes": 120                  | "runningMinutes": 0
            "name": "R"                            | "name": "vip"
            "price": 132000                        | "price": -1
            "title": "겨울 팝업 콘서트"            | "title": " "
            """)
    @DisplayName("M1: 잘못된 입력은 400 INVALID_INPUT")
    void invalidPerformance(String from, String to) throws Exception {
        String json = PERFORMANCE.replace(from, to);
        assertThat(json).isNotEqualTo(PERFORMANCE);

        send(post(BASE), json)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("M2: READY → OPEN → CLOSED 외의 전이는 409")
    void statusTransition() throws Exception {
        int id = createPerformance();

        expectTransitionRejected(id, "CLOSED");
        expectTransitionRejected(id, "READY");
        send(patch(BASE + "/" + id + "/status"), "{\"status\": \"OPEN\"}").andExpect(status().isOk());
        send(patch(BASE + "/" + id + "/status"), "{\"status\": \"CLOSED\"}").andExpect(status().isOk());
        expectTransitionRejected(id, "OPEN");
    }

    @ParameterizedTest(name = "{2}: {1}")
    @CsvSource(delimiter = '|', textBlock = """
            2026-12-20T19:00:00 | 2027-01-01T19:00:00        | SCHEDULE_OUT_OF_PERIOD
            "gradeName": "R"    | "gradeName": "S"           | SEAT_GRADE_NOT_IN_PERFORMANCE
            "section": "B"      | "section": "a"             | SEAT_DUPLICATED
            "section": "B"      | "section": "Ａ"            | SEAT_DUPLICATED
            "seatNumberTo": 3   | "seatNumberTo": 0          | INVALID_INPUT
            "seatNumberTo": 3   | "seatNumberTo": 2147483647 | INVALID_INPUT
            """)
    @DisplayName("M3: 잘못된 회차는 400")
    void invalidSchedule(String from, String to, String code) throws Exception {
        int id = createPerformance();
        String json = SCHEDULE.replace(from, to);
        assertThat(json).isNotEqualTo(SCHEDULE);

        send(post(BASE + "/" + id + "/schedules"), json)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(code));
    }

    @Test
    @DisplayName("M3: 같은 시작 일시의 회차는 409 SCHEDULE_DUPLICATED")
    void duplicatedSchedule() throws Exception {
        int id = createPerformance();
        send(post(BASE + "/" + id + "/schedules"), SCHEDULE).andExpect(status().isCreated());

        send(post(BASE + "/" + id + "/schedules"), SCHEDULE)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SCHEDULE_DUPLICATED"));
    }

    @Test
    @DisplayName("M2·M3: 없는 공연은 404")
    void notFound() throws Exception {
        send(patch(BASE + "/999999/status"), "{\"status\": \"OPEN\"}")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PERFORMANCE_NOT_FOUND"));
        send(post(BASE + "/999999/schedules"), SCHEDULE)
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("M1~M3: USER는 403, 토큰이 없으면 401")
    void adminOnly() throws Exception {
        String userToken = "Bearer " + jwtProvider.issue(1L, Role.USER);
        for (MockHttpServletRequestBuilder request : new MockHttpServletRequestBuilder[] {
                post(BASE), patch(BASE + "/1/status"), post(BASE + "/1/schedules")}) {
            mockMvc.perform(request.header("Authorization", userToken))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("AUTH_FORBIDDEN"));
        }
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(PERFORMANCE))
                .andExpect(status().isUnauthorized());
    }

    private void expectTransitionRejected(int id, String next) throws Exception {
        send(patch(BASE + "/" + id + "/status"), "{\"status\": \"" + next + "\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
    }

    private int createPerformance() throws Exception {
        String body = send(post(BASE), PERFORMANCE).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.performanceId");
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        return mockMvc.perform(request
                .header("Authorization", "Bearer " + jwtProvider.issue(1L, Role.ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }
}
