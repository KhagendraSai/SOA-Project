package com.school.result.client;

import com.school.result.support.TestJwt;
import com.sun.net.httpserver.HttpExchange;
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

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Inter-service communication: Result Service -> Student Service and Result Service -> Attendance Service.
 * One HTTP stub plays both services; it is registered as STUDENT-SERVICE and ATTENDANCE-SERVICE in the
 * discovery client so the real OpenFeign + LoadBalancer path is used.
 */
@SpringBootTest
@AutoConfigureMockMvc
class DashboardCommunicationTest {

    private static final HttpServer STUB = startStub();

    @Autowired
    private MockMvc mockMvc;

    @Value("${jwt.secret}")
    private String jwtSecret;

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static HttpServer startStub() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/api/students/roll/", exchange -> {
                String roll = exchange.getRequestURI().getPath().substring("/api/students/roll/".length());
                switch (roll) {
                    case "21CS001" -> respond(exchange, 200, """
                            {"studentId":1,"rollnumber":"21CS001","name":"Ananya Sharma",
                             "yearOfStudy":2,"branch":"Computer Science"}""");
                    case "NOATT01" -> respond(exchange, 200, """
                            {"studentId":2,"rollnumber":"NOATT01","name":"Rahul Verma",
                             "yearOfStudy":1,"branch":"Electronics"}""");
                    default -> respond(exchange, 404, "{\"status\":404}");
                }
            });
            server.createContext("/api/attendance/student/", exchange -> {
                String path = exchange.getRequestURI().getPath();
                if (path.equals("/api/attendance/student/21CS001/summary")) {
                    respond(exchange, 200, """
                            {"studentrollnumber":"21CS001","studentName":"Ananya Sharma","totalClasses":4,
                             "presentClasses":3,"absentClasses":1,"attendancePercentage":75.0,
                             "minimumRequiredPercentage":75.0,"attendanceStatus":"SATISFACTORY",
                             "subjectWise":[{"subject":"Data Structures","totalClasses":4,"presentClasses":3,
                                             "absentClasses":1,"attendancePercentage":75.0}]}""");
                } else {
                    respond(exchange, 503, "{\"status\":503}");
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void registerInstances(DynamicPropertyRegistry registry) {
        String uri = "http://localhost:" + STUB.getAddress().getPort();
        for (String service : new String[]{"STUDENT-SERVICE", "student-service",
                "ATTENDANCE-SERVICE", "attendance-service"}) {
            registry.add("spring.cloud.discovery.client.simple.instances[" + service + "][0].uri", () -> uri);
        }
    }

    @AfterAll
    static void stopStub() {
        STUB.stop(0);
    }

    private String bearer() {
        return "Bearer " + TestJwt.valid(jwtSecret, "FACULTY");
    }

    @Test
    void addResultThenBuildDashboardFromAllThreeServices() throws Exception {
        String token = bearer();
        String body = """
                {"studentrollnumber":"21cs001","subject":"Data Structures","grade":"a+",
                 "academicYear":"2025-2026","semester":3}
                """;

        mockMvc.perform(post("/api/results").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.grade").value("A+"))
                .andExpect(jsonPath("$.studentrollnumber").value("21CS001"));

        mockMvc.perform(post("/api/results").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());

        mockMvc.perform(get("/api/dashboard/student/21CS001").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.student.name").value("Ananya Sharma"))
                .andExpect(jsonPath("$.attendance.attendancePercentage").value(75.0))
                .andExpect(jsonPath("$.subjectPerformance[0].subject").value("Data Structures"))
                .andExpect(jsonPath("$.subjectPerformance[0].grade").value("A+"))
                .andExpect(jsonPath("$.subjectPerformance[0].attendancePercentage").value(75.0))
                .andExpect(jsonPath("$.performanceSummary.cgpa").value(9.0))
                .andExpect(jsonPath("$.warnings").isEmpty());

        mockMvc.perform(get("/api/results/student/21CS001/transcript").header("Authorization", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.semesters[0].sgpa").value(9.0));
    }

    @Test
    void dashboardStillWorksWhenAttendanceServiceFails() throws Exception {
        mockMvc.perform(get("/api/dashboard/student/NOATT01").header("Authorization", bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attendance").doesNotExist())
                .andExpect(jsonPath("$.warnings[0]")
                        .value("Attendance Service is currently unavailable - attendance data is not included"));
    }

    @Test
    void semesterBeyondStudentYearIsRejected() throws Exception {
        mockMvc.perform(post("/api/results").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentrollnumber":"NOATT01","subject":"Signals","grade":"A",
                                 "academicYear":"2025-2026","semester":3}
                                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownStudentReturns404() throws Exception {
        mockMvc.perform(get("/api/dashboard/student/GHOST99").header("Authorization", bearer()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/results").header("Authorization", bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"studentrollnumber":"GHOST99","subject":"Maths","grade":"A",
                                 "academicYear":"2025-2026","semester":1}
                                """))
                .andExpect(status().isNotFound());
    }
}
