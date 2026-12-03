package com.portfolio.payment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import com.portfolio.payment.entity.OrderEntity;

import java.time.LocalDateTime;

public record OrderResponse(

        @JsonProperty("order_id")
        Long orderId,

        @JsonProperty("payment_id")
        Long paymentId,

        @JsonProperty("member_id")
        String memberId,

        @JsonProperty("basket_group_id")
        String basketGroupId,

        @JsonProperty("order_amount")
        long orderAmount,

        @JsonProperty("order_status")
        String orderStatus,

        @JsonProperty("merchant_uid")
        String merchantUid,

        @JsonProperty("pg_type")
        String pgType,

        @JsonProperty("transaction_id")
        String transactionId,

        @JsonProperty("payment_status")
        String paymentStatus,

        @JsonProperty("payment_date")
        LocalDateTime paymentDate,

        @JsonProperty("create_date")
        LocalDateTime createDate

) {

    public static OrderResponse from(OrderEntity entity) {

        return new OrderResponse(
                entity.getOrderId(),
                entity.getPaymentId(),
                entity.getMemberId(),
                entity.getBasketGroupId(),
                entity.getOrderAmount(),
                entity.getOrderStatus(),
                entity.getMerchantUid(),
                entity.getPgType(),
                entity.getTransactionId(),
                entity.getPaymentStatus(),
                entity.getPaymentDate(),
                entity.getCreateDate()
        );
    }

}