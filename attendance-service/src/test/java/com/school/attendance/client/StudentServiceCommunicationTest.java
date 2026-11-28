package com.school.attendance.client;

import com.school.attendance.support.TestJwt;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Inter-service communication test: Attendance Service -> Student Service.
 * <p>
 * A lightweight HTTP stub plays the Student Service and is registered under the logical name
 * STUDENT-SERVICE in the (simple) discovery client, so the real OpenFeign client, Spring Cloud
 * LoadBalancer, JWT propagation and error translation are all exercised - exactly as with Eureka.
 */
@SpringBootTest
@AutoConfigureMockMvc
class StudentServiceCommunicationTest {

    private static final HttpServer STUDENT_SERVICE_STUB = startStub();
    private static volatile String lastAuthorizationHeader;

    @Autowired
    private MockMvc mockMvc;

    @Value("${jwt.secret}")
    private String jwtSecret;

    private static HttpServer startStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/api/students/roll/", exchange -> {
                lastAuthorizationHeader = exchange.getRequestHeaders().getFirst("Authorization");
                String roll = exchange.getRequestURI().getPath().substring("/api/students/roll/".length());
                int status;
                String body;
                switch (roll) {
                    case "21CS001" -> {
                        status = 200;
                        body = """
                                {"studentId":1,"rollnumber":"21CS001","name":"Ananya Sharma",
                                 "yearOfStudy":2,"branch":"Computer Science"}""";
                    }
                    case "BROKEN01" -> {
                        status = 500;
                        body = "{\"status\":500,\"message\":\"boom\"}";
                    }
                    default -> {
                        status = 404;
                        body = "{\"status\":404,\"message\":\"Student not found\"}";
                    }
                }
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(status, bytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(bytes);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void registerStudentServiceInstance(DynamicPropertyRegistry registry) {
        String uri = "http://localhost:" + STUDENT_SERVICE_STUB.getAddress().getPort();
        registry.add("spring.cloud.discovery.client.simple.instances[STUDENT-SERVICE][0].uri", () -> uri);
        registry.add("spring.cloud.discovery.client.simple.instances[student-service][0].uri", () -> uri);
    }

    @AfterAll
    static void stopStub() {
        STUDENT_SERVICE_STUB.stop(0);
    }

    private String bearer() {
        return "Bearer " + TestJwt.valid(jwtSecret, "FACULTY");
    }

    @Test
    void markingAttendanceVerifiesStudentThroughFeignAndPropagatesJwt() throws Exception {
        String token = bearer();

        mockMvc.perform(post("/api/attendance").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentrollnumber":"21cs001","subject":"Operating Systems",
                                 "date":"2026-03-02","status":"PRESENT"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.studentrollnumber").value("21CS001"));

        assertThat(lastAuthorizationHeader).isEqualTo(token);

        // the same slot again -> 409 (duplicate prevention end-to-end)
        mockMvc.perform(post("/api/attendance").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentrollnumber":"21CS001","subject":"operating systems",
                                 "date":"2026-03-02","status":"ABSENT"}
                                """))
                .andExpect(status().isConflict());

        // summary pulls the student name from the Student Service
        mockMvc.perform(get("/api/attendance/student/21CS001/summary").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentName").value("Ananya Sharma"))
                .andExpect(jsonPath("$.attendancePercentage").value(100.0));
    }

    @Test
    void unknownStudentIsReported404() throws Exception {
        mockMvc.perform(post("/api/attendance").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentrollnumber":"99XX999","subject":"Maths","date":"2026-03-02","status":"PRESENT"}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Student with roll number 99XX999 not found"));
    }

    @Test
    void failingStudentServiceIsReported503() throws Exception {
        mockMvc.perform(post("/api/attendance").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentrollnumber":"BROKEN01","subject":"Maths","date":"2026-03-02","status":"PRESENT"}
                                """))
                .andExpect(status().isServiceUnavailable());
    }
}
