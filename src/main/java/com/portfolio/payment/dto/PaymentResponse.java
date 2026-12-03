package com.portfolio.payment.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import com.portfolio.payment.entity.PaymentEntity;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record PaymentResponse(

        boolean success,
        String code,
        String message,

        @JsonProperty("payment_id")
        Long paymentId,

        @JsonProperty("merchant_uid")
        String merchantUid,

        @JsonProperty("member_id")
        String memberId,

        @JsonProperty("basket_group_id")
        String basketGroupId,

        @JsonProperty("pg_type")
        String pgType,

        Long amount,

        @JsonProperty("payment_status")
        String paymentStatus

) {

    /**
     * 정상 응답
     */
    public static PaymentResponse success(
            String code,
            String message,
            PaymentEntity entity
    ) {

        return new PaymentResponse(
                true,
                code,
                message,
                entity.getPaymentId(),
                entity.getMerchantUid(),
                entity.getMemberId(),
                entity.getBasketGroupId(),
                entity.getPgType(),
                entity.getAmount(),
                entity.getPaymentStatus()
        );
    }

    /**
     * 실패 응답
     */
    public static PaymentResponse fail(
            String code,
            String message
    ) {

        return new PaymentResponse(
                false,
                code,
                message,
                null,
                null,
                null,
                null,
                null,
                null,
                null
        );
    }

}