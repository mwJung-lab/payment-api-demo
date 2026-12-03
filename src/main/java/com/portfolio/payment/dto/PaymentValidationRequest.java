package com.portfolio.payment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record PaymentValidationRequest(

        @Schema(description = "회원 ID", example = "DEMO_MEMBER_01")
        @JsonProperty("member_id")
        @NotBlank(message = "회원 ID를 입력해 주세요.")
        String memberId,

        @Schema(description = "구매 요청금액", example = "50000")
        @JsonProperty("amount")
        @NotNull(message = "구매금액을 입력해 주세요.")
        @Positive(message = "구매금액은 0보다 커야 합니다.")
        Long amount

) {
}