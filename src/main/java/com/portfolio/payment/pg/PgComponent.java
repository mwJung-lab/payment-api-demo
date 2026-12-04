package com.portfolio.payment.pg;

/**
 * PG사 공통 결제 처리 규격
 *
 * PG사별 Component는 이 인터페이스를 구현하고 Bean으로 등록하면
 * PgRouter에 자동으로 등록된다.
 */
public interface PgComponent {

    /**
     * PG사 구분값 (예: MOCK_A)
     */
    String pgType();

    /**
     * PG사 표시명
     */
    String pgName();

    /**
     * 비인증 결제 요청
     *
     * PG사 고유 응답을 공통 결과(PgPaymentResult)로 변환하여 반환한다.
     */
    PgPaymentResult requestPayment(PgPaymentRequest request);

}
