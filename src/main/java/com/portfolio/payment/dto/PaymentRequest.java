package com.portfolio.payment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import io.swagger.v3.oas.annotations.media.Schema;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record PaymentRequest(

        @Schema(description = "결제 요청번호", example = "DEMO_B2C_0001")
        @JsonProperty("merchant_uid")
        @NotBlank
        @Size(max = 100)
        String merchantUid,

        @Schema(description = "회원 ID", example = "DEMO_MEMBER_01")
        @JsonProperty("member_id")
        @NotBlank
        @Size(max = 50)
        String memberId,

        @Schema(description = "장바구니 그룹 ID", example = "BASKET_001")
        @JsonProperty("basket_group_id")
        @NotBlank
        @Size(max = 100)
        String basketGroupId,

        @Schema(description = "결제 요청금액", example = "50000")
        @JsonProperty("amount")
        @NotNull
        @Positive
        Long amount,

        @Schema(
                description = "PG사 구분값 (미입력 시 MOCK_A)",
                example = "MOCK_A",
                allowableValues = {"MOCK_A", "MOCK_B"}
        )
        @JsonProperty("pg_type")
        @Size(max = 30)
        String pgType

) {

    /**
     * PG사 미지정 결제 요청 (기본 PG사 사용)
     */
    public PaymentRequest(
            String merchantUid,
            String memberId,
            String basketGroupId,
            Long amount
    ) {
        this(merchantUid, memberId, basketGroupId, amount, null);
    }

}