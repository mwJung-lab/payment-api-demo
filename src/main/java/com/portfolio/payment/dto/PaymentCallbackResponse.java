package com.portfolio.payment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PaymentCallbackResponse(

        boolean applied,
        String code,
        String message,

        @JsonProperty("payment_status")
        String paymentStatus

) {
}