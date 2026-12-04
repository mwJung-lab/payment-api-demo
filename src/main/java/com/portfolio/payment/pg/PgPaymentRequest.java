package com.portfolio.payment.pg;

/**
 * PG 공통 결제 요청
 */
public record PgPaymentRequest(
        String merchantUid,
        String memberId,
        long amount
) {
}
