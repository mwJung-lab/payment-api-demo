package com.portfolio.payment;

import com.portfolio.payment.dto.PaymentCallbackRequest;
import com.portfolio.payment.dto.PaymentCallbackResponse;
import com.portfolio.payment.dto.PaymentRequest;
import com.portfolio.payment.dto.PaymentResponse;
import com.portfolio.payment.pg.MockAPgComponent;
import com.portfolio.payment.pg.MockBPgComponent;
import com.portfolio.payment.pg.PgComponent;
import com.portfolio.payment.pg.PgPaymentRequest;
import com.portfolio.payment.pg.PgPaymentResult;
import com.portfolio.payment.pg.PgRouter;
import com.portfolio.payment.service.PaymentCallbackService;
import com.portfolio.payment.service.PaymentService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * CASE 05 : PG 비인증 결제 및 공통 API (PG Router / Component)
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:payment_test_db;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
        "spring.h2.console.enabled=false",
        "springdoc.api-docs.enabled=false",
        "springdoc.swagger-ui.enabled=false"
})
@AutoConfigureMockMvc
@Execution(ExecutionMode.SAME_THREAD)
class PgRoutingIntegrationTest {

    private static final String MEMBER_01 = "DEMO_MEMBER_01";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PgRouter pgRouter;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private PaymentCallbackService paymentCallbackService;

    @BeforeEach
    void resetDatabase() {

        jdbcTemplate.update("DELETE FROM PAYMENT_CALLBACK_LOG");
        jdbcTemplate.update("DELETE FROM ORDERS");
        jdbcTemplate.update("DELETE FROM PAYMENT");
        jdbcTemplate.update("DELETE FROM MEMBER");

        jdbcTemplate.update("""
                INSERT INTO MEMBER (
                    MEMBER_ID, BUY_STATUS, LIMIT_ONCE,
                    LIMIT_MONTHLY, MONTHLY_USED
                ) VALUES (?, ?, ?, ?, ?)
                """, MEMBER_01, "ACTIVE", 100000L, 300000L, 170000L);
    }

    @Test
    @DisplayName("PG router registers every PgComponent bean")
    void routerRegistersComponents() throws Exception {

        assertThat(pgRouter.find("MOCK_A")).get().isInstanceOf(MockAPgComponent.class);
        assertThat(pgRouter.find("MOCK_B")).get().isInstanceOf(MockBPgComponent.class);
        assertThat(pgRouter.find(" mock_b ")).get().isInstanceOf(MockBPgComponent.class);
        assertThat(pgRouter.find(null)).get().isInstanceOf(MockAPgComponent.class);
        assertThat(pgRouter.find("UNKNOWN_PG")).isEmpty();

        mockMvc.perform(get("/api/payments/pg-types"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[*].pg_type").value(
                        org.hamcrest.Matchers.containsInAnyOrder("MOCK_A", "MOCK_B")
                ));
    }

    @Test
    @DisplayName("Omitted pg_type keeps the default MOCK_A payment")
    void defaultPgType() throws Exception {

        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of(
                                "merchant_uid", "PAY_A_001",
                                "member_id", MEMBER_01,
                                "basket_group_id", "BASKET_001",
                                "amount", 50000
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("PAYMENT_CREATED"))
                .andExpect(jsonPath("$.pg_type").value("MOCK_A"));

        assertThat(pgType("PAY_A_001")).isEqualTo("MOCK_A");
    }

    @Test
    @DisplayName("MOCK_B payment -> MOCK_B callback -> order")
    void mockBPaymentFlow() throws Exception {

        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(Map.of(
                                "merchant_uid", "PAY_B_001",
                                "member_id", MEMBER_01,
                                "basket_group_id", "BASKET_001",
                                "amount", 30000,
                                "pg_type", "mock_b"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("PAYMENT_CREATED"))
                .andExpect(jsonPath("$.pg_type").value("MOCK_B"))
                .andExpect(jsonPath("$.payment_status").value("WAIT"));

        mockMvc.perform(post("/api/payments/callback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(new PaymentCallbackRequest(
                                "PAY_B_001", "TX_B_001", "SUCCESS", 30000L, "MOCK_B"
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("ORDER_CREATED"))
                .andExpect(jsonPath("$.applied").value(true));

        assertThat(pgType("PAY_B_001")).isEqualTo("MOCK_B");
        assertThat(paymentStatus("PAY_B_001")).isEqualTo("SUCCESS");
        assertThat(count("ORDERS")).isEqualTo(1);
        assertThat(monthlyUsed()).isEqualTo(200000L);
    }

    @ParameterizedTest(name = "unsupported pg_type={0}")
    @ValueSource(strings = {"MOCK_Z", "TOSS"})
    void rejectUnsupportedPg(String pgType) throws Exception {

        mockMvc.perform(post("/api/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(new PaymentRequest(
                                "PAY_X_001", MEMBER_01, "BASKET_001", 50000L, pgType
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_PG"));

        assertThat(count("PAYMENT")).isZero();
        assertThat(monthlyUsed()).isEqualTo(170000L);
    }

    @Test
    @DisplayName("MOCK_B rejects an amount over its own approval limit")
    void mockBRejectsOverLimit() {

        PaymentResponse response = paymentService.createPayment(new PaymentRequest(
                "PAY_B_002", MEMBER_01, "BASKET_002", 60000L, "MOCK_B"
        ));

        assertThat(response.success()).isFalse();
        assertThat(response.code()).isEqualTo("PG_REJECTED");
        assertThat(response.message()).contains("E_LIMIT");
        assertThat(count("PAYMENT")).isZero();

        // The same amount is accepted by MOCK_A, so the rejection is PG-specific.
        assertThat(paymentService.createPayment(new PaymentRequest(
                "PAY_A_002", MEMBER_01, "BASKET_002", 60000L, "MOCK_A"
        )).code()).isEqualTo("PAYMENT_CREATED");
    }

    @Test
    @DisplayName("Callback from a different PG is logged but not applied")
    void rejectPgTypeMismatchCallback() {

        assertThat(paymentService.createPayment(new PaymentRequest(
                "PAY_B_003", MEMBER_01, "BASKET_003", 30000L, "MOCK_B"
        )).code()).isEqualTo("PAYMENT_CREATED");

        PaymentCallbackResponse mismatch = paymentCallbackService.processCallback(
                new PaymentCallbackRequest("PAY_B_003", "TX_A_003", "SUCCESS", 30000L, "MOCK_A")
        );

        assertThat(mismatch.code()).isEqualTo("PG_TYPE_MISMATCH");
        assertThat(mismatch.applied()).isFalse();
        assertThat(paymentStatus("PAY_B_003")).isEqualTo("WAIT");
        assertThat(count("ORDERS")).isZero();

        // The correct PG callback is still processed afterwards.
        assertThat(paymentCallbackService.processCallback(
                new PaymentCallbackRequest("PAY_B_003", "TX_B_003", "SUCCESS", 30000L, "MOCK_B")
        ).code()).isEqualTo("ORDER_CREATED");

        assertThat(count("PAYMENT_CALLBACK_LOG")).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM PAYMENT_CALLBACK_LOG WHERE APPLIED_YN = 'Y'",
                Long.class
        )).isEqualTo(1L);
    }

    @Test
    @DisplayName("New PG is routable by adding a component; duplicate types fail fast")
    void routerExtensionAndDuplicate() {

        PgComponent mockC = new PgComponent() {
            public String pgType() { return "MOCK_C"; }
            public String pgName() { return "Mock PG C"; }
            public PgPaymentResult requestPayment(PgPaymentRequest request) {
                return PgPaymentResult.accepted("MOCK_C", "S", "accepted");
            }
        };

        PgRouter extended = new PgRouter(List.of(
                new MockAPgComponent(), new MockBPgComponent(), mockC
        ));

        assertThat(extended.find("MOCK_C")).containsSame(mockC);
        assertThat(extended.supportedComponents()).hasSize(3);

        assertThatThrownBy(() -> new PgRouter(List.of(
                new MockAPgComponent(), new MockAPgComponent()
        )))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MOCK_A");
    }

    private String pgType(String merchantUid) {
        return jdbcTemplate.queryForObject(
                "SELECT PG_TYPE FROM PAYMENT WHERE MERCHANT_UID = ?",
                String.class, merchantUid
        );
    }

    private String paymentStatus(String merchantUid) {
        return jdbcTemplate.queryForObject(
                "SELECT PAYMENT_STATUS FROM PAYMENT WHERE MERCHANT_UID = ?",
                String.class, merchantUid
        );
    }

    private long monthlyUsed() {
        return jdbcTemplate.queryForObject(
                "SELECT MONTHLY_USED FROM MEMBER WHERE MEMBER_ID = ?",
                Long.class, MEMBER_01
        );
    }

    private long count(String tableName) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + tableName, Long.class);
    }
}
