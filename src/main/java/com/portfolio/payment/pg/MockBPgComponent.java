package com.portfolio.payment.pg;

import org.springframework.stereotype.Component;

/**
 * 가상 PG사 B
 *
 * 응답코드 "OK"/"E_LIMIT" 형식을 사용하고,
 * PG사 자체 1회 승인한도(50,000원)가 있는 PG사를 가정한다.
 */
@Component
public class MockBPgComponent implements PgComponent {

    public static final String PG_TYPE = "MOCK_B";

    public static final long MAX_APPROVAL_AMOUNT = 50_000L;

    private static final String RESULT_OK = "OK";
    private static final String RESULT_LIMIT = "E_LIMIT";

    @Override
    public String pgType() {
        return PG_TYPE;
    }

    @Override
    public String pgName() {
        return "Mock PG B";
    }

    @Override
    public PgPaymentResult requestPayment(PgPaymentRequest request) {

        // PG사 B 자체 1회 승인한도 체크
        if (request.amount() > MAX_APPROVAL_AMOUNT) {

            return PgPaymentResult.rejected(
                    PG_TYPE,
                    RESULT_LIMIT,
                    "Mock PG B 1회 승인한도(50,000원)를 초과하였습니다."
            );
        }

        return PgPaymentResult.accepted(
                PG_TYPE,
                RESULT_OK,
                "Mock PG B 결제 요청이 접수되었습니다."
        );
    }

}
