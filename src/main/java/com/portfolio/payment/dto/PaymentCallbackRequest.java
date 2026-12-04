package com.portfolio.payment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PaymentCallbackRequest(

        @Schema(description = "결제 요청번호", example = "DEMO_B2C_0001")
        @JsonProperty("merchant_uid")
        @NotBlank
        @Size(max = 100)
        String merchantUid,

        @Schema(description = "PG 거래번호", example = "MOCK_TX_001")
        @JsonProperty("transaction_id")
        @NotBlank
        @Size(max = 100)
        String transactionId,

        @Schema(
                description = "PG 결제 결과",
                example = "SUCCESS",
                allowableValues = {"SUCCESS", "FAILED"}
        )
        @JsonProperty("status")
        @NotBlank
        @Pattern(regexp = "SUCCESS|FAILED")
        String status,

        @Schema(description = "PG 결제금액", example = "50000")
        @JsonProperty("amount")
        @NotNull
        @Positive
        Long amount,

        @Schema(
                description = "CALLBACK 발송 PG사 (입력 시 결제 PG사와 일치 여부 검증)",
                example = "MOCK_A"
        )
        @JsonProperty("pg_type")
        @Size(max = 30)
        String pgType

) {

    /**
     * PG사 미지정 CALLBACK
     */
    public PaymentCallbackRequest(
            String merchantUid,
            String transactionId,
            String status,
            Long amount
    ) {
        this(merchantUid, transactionId, status, amount, null);
    }

}