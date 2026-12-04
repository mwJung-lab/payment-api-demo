package com.portfolio.payment.pg;

import org.springframework.stereotype.Component;

/**
 * 가상 PG사 A
 *
 * 응답코드 "0000"을 정상 접수로 사용하는 PG사를 가정한다.
 */
@Component
public class MockAPgComponent implements PgComponent {

    public static final String PG_TYPE = "MOCK_A";

    private static final String RESULT_OK = "0000";

    @Override
    public String pgType() {
        return PG_TYPE;
    }

    @Override
    public String pgName() {
        return "Mock PG A";
    }

    @Override
    public PgPaymentResult requestPayment(PgPaymentRequest request) {

        // PG사 A 고유 응답코드를 공통 결과로 변환
        return PgPaymentResult.accepted(
                PG_TYPE,
                RESULT_OK,
                "Mock PG A 결제 요청이 접수되었습니다."
        );
    }

}
