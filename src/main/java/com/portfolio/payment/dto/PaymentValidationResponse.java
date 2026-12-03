package com.portfolio.payment.dto;

public record PaymentValidationResponse(

        boolean available,
        String code,
        String message

) {

    /**
     * 구매 가능 응답
     */
    public static PaymentValidationResponse success() {

        return new PaymentValidationResponse(
                true,
                "AVAILABLE",
                "구매 가능한 회원입니다."
        );
    }

    /**
     * 구매 불가 응답
     */
    public static PaymentValidationResponse fail(
            String code,
            String message
    ) {

        return new PaymentValidationResponse(
                false,
                code,
                message
        );
    }

}