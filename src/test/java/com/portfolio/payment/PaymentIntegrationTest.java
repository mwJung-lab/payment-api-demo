package com.portfolio.payment;

import com.portfolio.payment.dto.PaymentCallbackRequest;
import com.portfolio.payment.dto.PaymentCallbackResponse;
import com.portfolio.payment.dto.PaymentRequest;
import com.portfolio.payment.dto.PaymentResponse;
import com.portfolio.payment.service.PaymentCallbackService;
import com.portfolio.payment.service.PaymentService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:payment_test_db;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
        "spring.h2.console.enabled=false",
        "springdoc.api-docs.enabled=false",
        "springdoc.swagger-ui.enabled=false"
})
@AutoConfigureMockMvc
@Execution(ExecutionMode.SAME_THREAD)
class PaymentIntegrationTest {

    private static final String MEMBER_01 = "DEMO_MEMBER_01";
    private static final String MEMBER_02 = "DEMO_MEMBER_02";
    private static final String MEMBER_03 = "DEMO_MEMBER_03";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private PaymentCallbackService paymentCallbackService;

    // Each test starts with the same three mock members.
    // Do not wrap the test class in @Transactional: worker threads must
    // see committed data and execute the real service transactions.
    @BeforeEach
    void resetDatabase() {

        jdbcTemplate.update("DELETE FROM PAYMENT_CALLBACK_LOG");
        jdbcTemplate.update("DELETE FROM ORDERS");
        jdbcTemplate.update("DELETE FROM PAYMENT");
        jdbcTemplate.update("DELETE FROM MEMBER");

        String sql = """
                INSERT INTO MEMBER (
                    MEMBER_ID, BUY_STATUS, LIMIT_ONCE,
                    LIMIT_MONTHLY, MONTHLY_USED
                ) VALUES (?, ?, ?, ?, ?)
                """;

        jdbcTemplate.update(sql, MEMBER_01, "ACTIVE", 100000L, 300000L, 170000L);
        jdbcTemplate.update(sql, MEMBER_02, "BLOCKED", 100000L, 300000L, 0L);
        jdbcTemplate.update(sql, MEMBER_03, "ACTIVE", 100000L, 300000L, 250000L);
    }

    @ParameterizedTest(name = "{0}, amount={1}, expected={2}")
    @CsvSource({
            "DEMO_MEMBER_01, 50000, AVAILABLE, true",
            "DEMO_MEMBER_02, 50000, BUY_BLOCKED, false",
            "DEMO_MEMBER_01, 100001, ONCE_LIMIT, false",
            "DEMO_MEMBER_01, 100000, AVAILABLE, true",
            "DEMO_MEMBER_03, 50001, MONTH_LIMIT, false",
            "DEMO_MEMBER_03, 50000, AVAILABLE, true",
            "UNKNOWN_MEMBER, 50000, MEMBER_NOT_FOUND, false"
    })
    void purchaseValidation(
            String memberId,
            long amount,
            String expectedCode,
            boolean available
    ) throws Exception {

        mockMvc.perform(post("/api/payments/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of(
                                "member_id", memberId,
                                "amount", amount
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(expectedCode))
                .andExpect(jsonPath("$.available").value(available));

        assertThat(count("PAYMENT")).isZero();
        assertThat(count("ORDERS")).isZero();
        assertThat(monthlyUsed(MEMBER_01)).isEqualTo(170000L);
        assertThat(monthlyUsed(MEMBER_02)).isZero();
        assertThat(monthlyUsed(MEMBER_03)).isEqualTo(250000L);
    }

    @ParameterizedTest(name = "invalid amount={0}")
    @ValueSource(longs = {0, -1})
    void rejectInvalidAmount(long amount) throws Exception {

        mockMvc.perform(post("/api/payments/validate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of(
                                "member_id", MEMBER_01,
                                "amount", amount
                        ))))
                .andExpect(status().isBadRequest());

        assertThat(count("PAYMENT")).isZero();
    }

    @Test
    @DisplayName("Member list, detail and 404")
    void memberApi() throws Exception {

        mockMvc.perform(get("/api/members"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));

        mockMvc.perform(get("/api/members/{memberId}", MEMBER_01))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.monthly_remain").value(130000));

        mockMvc.perform(get("/api/members/UNKNOWN_MEMBER"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Payment API -> callback API -> order API")
    void successfulPaymentFlow() throws Exception {

        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(new PaymentRequest(
                                "PAY_001", MEMBER_01, "BASKET_001", 50000L
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("PAYMENT_CREATED"))
                .andExpect(jsonPath("$.payment_status").value("WAIT"));

        assertThat(monthlyUsed(MEMBER_01)).isEqualTo(170000L);
        assertThat(count("ORDERS")).isZero();

        mockMvc.perform(post("/api/payments/callback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(new PaymentCallbackRequest(
                                "PAY_001", "TX_001", "SUCCESS", 50000L
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ORDER_CREATED"))
                .andExpect(jsonPath("$.applied").value(true));

        mockMvc.perform(get("/api/orders").param("member_id", MEMBER_01))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].order_amount").value(50000))
                .andExpect(jsonPath("$[0].payment_status").value("SUCCESS"));

        Long paymentId = jdbcTemplate.queryForObject(
                "SELECT PAYMENT_ID FROM PAYMENT WHERE MERCHANT_UID = ?",
                Long.class, "PAY_001"
        );
        Long orderId = jdbcTemplate.queryForObject(
                "SELECT ORDER_ID FROM ORDERS WHERE PAYMENT_ID = ?",
                Long.class, paymentId
        );

        mockMvc.perform(get("/api/payments/{paymentId}", paymentId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payment_status").value("SUCCESS"));

        mockMvc.perform(get("/api/orders/{orderId}", orderId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.transaction_id").value("TX_001"));

        assertThat(count("PAYMENT")).isEqualTo(1);
        assertThat(count("ORDERS")).isEqualTo(1);
        assertThat(monthlyUsed(MEMBER_01)).isEqualTo(220000L);
        assertThat(appliedLogCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Duplicate merchant UID, active basket and completed order")
    void rejectDuplicatePayment() {

        create("PAY_001", "BASKET_001", 50000L);

        assertThat(createResponse("PAY_001", "BASKET_001", 50000L).code())
                .isEqualTo("DUPLICATE_PAYMENT");

        assertThat(createResponse("PAY_002", "BASKET_001", 50000L).code())
                .isEqualTo("PAYMENT_IN_PROGRESS");

        assertThat(callback("PAY_001", "TX_001", "SUCCESS", 50000L).code())
                .isEqualTo("ORDER_CREATED");

        assertThat(createResponse("PAY_003", "BASKET_001", 50000L).code())
                .isEqualTo("ORDER_ALREADY_EXISTS");

        assertThat(count("PAYMENT")).isEqualTo(1);
        assertThat(count("ORDERS")).isEqualTo(1);
        assertThat(monthlyUsed(MEMBER_01)).isEqualTo(220000L);
    }

    @Test
    @DisplayName("Pending reservation is released after failed payment")
    void failedPaymentReleasesReservation() {

        create("PAY_001", "BASKET_001", 50000L);

        assertThat(createResponse("PAY_002", "BASKET_002", 90000L).code())
                .isEqualTo("MONTH_LIMIT");

        PaymentCallbackResponse result = callback(
                "PAY_001", "TX_001", "FAILED", 50000L
        );

        assertThat(result.code()).isEqualTo("PAYMENT_FAILED");
        assertThat(result.applied()).isTrue();
        assertThat(paymentStatus("PAY_001")).isEqualTo("FAILED");
        assertThat(count("ORDERS")).isZero();
        assertThat(monthlyUsed(MEMBER_01)).isEqualTo(170000L);

        assertThat(createResponse("PAY_002", "BASKET_002", 90000L).code())
                .isEqualTo("PAYMENT_CREATED");
    }

    @Test
    @DisplayName("Amount mismatch leaves payment WAIT")
    void rejectMismatchedAmount() {

        create("PAY_001", "BASKET_001", 50000L);

        PaymentCallbackResponse result = callback(
                "PAY_001", "TX_001", "SUCCESS", 40000L
        );

        assertThat(result.code()).isEqualTo("AMOUNT_MISMATCH");
        assertThat(result.applied()).isFalse();
        assertThat(paymentStatus("PAY_001")).isEqualTo("WAIT");
        assertThat(count("ORDERS")).isZero();
        assertThat(monthlyUsed(MEMBER_01)).isEqualTo(170000L);
        assertThat(count("PAYMENT_CALLBACK_LOG")).isEqualTo(1);
        assertThat(appliedLogCount()).isZero();
    }

    @Test
    @DisplayName("Unknown payment callback is logged but not applied")
    void rejectUnknownPayment() {

        PaymentCallbackResponse result = callback(
                "UNKNOWN_PAY", "TX_001", "SUCCESS", 50000L
        );

        assertThat(result.code()).isEqualTo("PAYMENT_NOT_FOUND");
        assertThat(result.applied()).isFalse();
        assertThat(count("PAYMENT")).isZero();
        assertThat(count("ORDERS")).isZero();
        assertThat(count("PAYMENT_CALLBACK_LOG")).isEqualTo(1);
        assertThat(appliedLogCount()).isZero();
    }

    @Test
    @DisplayName("Duplicate SUCCESS and late FAILED callback preserve approved state")
    void duplicateAndDelayedCallback() {

        create("PAY_001", "BASKET_001", 50000L);

        assertThat(callback("PAY_001", "TX_001", "SUCCESS", 50000L).code())
                .isEqualTo("ORDER_CREATED");

        PaymentCallbackResponse duplicate = callback(
                "PAY_001", "TX_001", "SUCCESS", 50000L
        );
        assertThat(duplicate.code()).isEqualTo("ALREADY_PROCESSED");
        assertThat(duplicate.applied()).isFalse();

        PaymentCallbackResponse delayed = callback(
                "PAY_001", "TX_001", "FAILED", 50000L
        );
        assertThat(delayed.code()).isEqualTo("CALLBACK_IGNORED");
        assertThat(delayed.applied()).isFalse();

        assertThat(paymentStatus("PAY_001")).isEqualTo("SUCCESS");
        assertThat(count("ORDERS")).isEqualTo(1);
        assertThat(monthlyUsed(MEMBER_01)).isEqualTo(220000L);
        assertThat(count("PAYMENT_CALLBACK_LOG")).isEqualTo(3);
        assertThat(appliedLogCount()).isEqualTo(1);

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*)
                FROM PAYMENT_CALLBACK_LOG
                WHERE CALLBACK_STATUS = 'FAILED'
                  AND BEFORE_STATUS = 'SUCCESS'
                  AND AFTER_STATUS = 'SUCCESS'
                  AND APPLIED_YN = 'N'
                """, Long.class)).isEqualTo(1L);
    }

    @Test
    @DisplayName("Two concurrent payment requests cannot exceed monthly limit")
    void concurrentPaymentRequests() throws Exception {

        List<String> codes = runConcurrently(2, index -> () ->
                createResponse("PAY_" + index, "BASKET_" + index, 100000L).code()
        );

        assertThat(codes).containsExactlyInAnyOrder("PAYMENT_CREATED", "MONTH_LIMIT");
        assertThat(count("PAYMENT")).isEqualTo(1);
        assertThat(count("ORDERS")).isZero();
        assertThat(monthlyUsed(MEMBER_01)).isEqualTo(170000L);

        assertThat(jdbcTemplate.queryForObject("""
                SELECT COALESCE(SUM(AMOUNT), 0)
                FROM PAYMENT
                WHERE MEMBER_ID = ? AND PAYMENT_STATUS = 'WAIT'
                """, Long.class, MEMBER_01)).isEqualTo(100000L);
    }

    @Test
    @DisplayName("Eight concurrent duplicate callbacks create exactly one order")
    void concurrentDuplicateCallbacks() throws Exception {

        create("PAY_001", "BASKET_001", 50000L);

        List<String> codes = runConcurrently(8, index -> () ->
                callback("PAY_001", "TX_001", "SUCCESS", 50000L).code()
        );

        assertThat(codes.stream().filter("ORDER_CREATED"::equals).count()).isEqualTo(1L);
        assertThat(codes.stream().filter("ALREADY_PROCESSED"::equals).count()).isEqualTo(7L);
        assertThat(paymentStatus("PAY_001")).isEqualTo("SUCCESS");
        assertThat(count("ORDERS")).isEqualTo(1);
        assertThat(monthlyUsed(MEMBER_01)).isEqualTo(220000L);
        assertThat(count("PAYMENT_CALLBACK_LOG")).isEqualTo(8);
        assertThat(appliedLogCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Monthly usage update failure rolls back payment and order")
    void rollbackOnMemberUpdateFailure() {

        create("PAY_001", "BASKET_001", 50000L);

        // Deliberately inject a test-only inconsistency after reservation.
        // A limit reduction forces updateMonthlyUsed() to return zero.
        jdbcTemplate.update("UPDATE MEMBER SET LIMIT_MONTHLY = ? WHERE MEMBER_ID = ?",
                200000L, MEMBER_01);

        assertThatThrownBy(() -> callback("PAY_001", "TX_001", "SUCCESS", 50000L))
                .isInstanceOf(IllegalStateException.class);

        assertThat(paymentStatus("PAY_001")).isEqualTo("WAIT");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT TRANSACTION_ID FROM PAYMENT WHERE MERCHANT_UID = ?",
                String.class, "PAY_001"
        )).isNull();
        assertThat(count("ORDERS")).isZero();
        assertThat(monthlyUsed(MEMBER_01)).isEqualTo(170000L);
        assertThat(count("PAYMENT_CALLBACK_LOG")).isZero();

        // Repair the test fixture and verify that the callback can be retried.
        jdbcTemplate.update("UPDATE MEMBER SET LIMIT_MONTHLY = ? WHERE MEMBER_ID = ?",
                300000L, MEMBER_01);

        assertThat(callback("PAY_001", "TX_001", "SUCCESS", 50000L).code())
                .isEqualTo("ORDER_CREATED");
        assertThat(count("ORDERS")).isEqualTo(1);
        assertThat(monthlyUsed(MEMBER_01)).isEqualTo(220000L);
    }

    private void create(String merchantUid, String basketGroupId, long amount) {
        assertThat(createResponse(merchantUid, basketGroupId, amount).code())
                .isEqualTo("PAYMENT_CREATED");
    }

    private PaymentResponse createResponse(
            String merchantUid, String basketGroupId, long amount
    ) {
        return paymentService.createPayment(new PaymentRequest(
                merchantUid, MEMBER_01, basketGroupId, amount
        ));
    }

    private PaymentCallbackResponse callback(
            String merchantUid, String transactionId, String status, long amount
    ) {
        return paymentCallbackService.processCallback(new PaymentCallbackRequest(
                merchantUid, transactionId, status, amount
        ));
    }

    private String paymentStatus(String merchantUid) {
        return jdbcTemplate.queryForObject(
                "SELECT PAYMENT_STATUS FROM PAYMENT WHERE MERCHANT_UID = ?",
                String.class, merchantUid
        );
    }

    private long monthlyUsed(String memberId) {
        return jdbcTemplate.queryForObject(
                "SELECT MONTHLY_USED FROM MEMBER WHERE MEMBER_ID = ?",
                Long.class, memberId
        );
    }

    private long count(String tableName) {
        // Internal test helper; table names are fixed by the test code.
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + tableName, Long.class);
    }

    private long appliedLogCount() {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM PAYMENT_CALLBACK_LOG WHERE APPLIED_YN = 'Y'",
                Long.class
        );
    }

    private <T> List<T> runConcurrently(
            int count,
            IntFunction<Callable<T>> taskFactory
    ) throws Exception {

        ExecutorService executor = Executors.newFixedThreadPool(count);
        CountDownLatch ready = new CountDownLatch(count);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();

        try {
            for (int i = 0; i < count; i++) {
                Callable<T> task = taskFactory.apply(i);

                futures.add(executor.submit(() -> {
                    ready.countDown();
                    if (!start.await(10, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Worker start timeout");
                    }
                    return task.call();
                }));
            }

            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;

        } finally {
            start.countDown();
            executor.shutdownNow();
            if (!executor.awaitTermination(30, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Worker termination timeout");
            }
        }
    }
}
