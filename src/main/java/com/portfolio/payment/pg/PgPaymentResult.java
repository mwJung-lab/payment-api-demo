package com.portfolio.payment.pg;

/**
 * PG 공통 결제 응답
 *
 * @param accepted     결제 요청 접수 여부
 * @param pgType       PG사 구분값
 * @param pgResultCode PG사 원본 응답코드
 * @param message      응답 메시지
 */
public record PgPaymentResult(
        boolean accepted,
        String pgType,
        String pgResultCode,
        String message
) {

    public static PgPaymentResult accepted(
            String pgType, String pgResultCode, String message
    ) {
        return new PgPaymentResult(true, pgType, pgResultCode, message);
    }

    public static PgPaymentResult rejected(
            String pgType, String pgResultCode, String message
    ) {
        return new PgPaymentResult(false, pgType, pgResultCode, message);
    }

}
