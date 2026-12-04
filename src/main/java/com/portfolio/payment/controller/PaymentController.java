package com.portfolio.payment.controller;

import com.portfolio.payment.dto.PaymentRequest;
import com.portfolio.payment.dto.PaymentResponse;
import com.portfolio.payment.dto.PaymentValidationRequest;
import com.portfolio.payment.dto.PaymentValidationResponse;
import com.portfolio.payment.dto.PgTypeResponse;

import java.util.List;

import com.portfolio.payment.service.PaymentService;
import com.portfolio.payment.service.PaymentValidationService;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.portfolio.payment.dto.PaymentCallbackRequest;
import com.portfolio.payment.dto.PaymentCallbackResponse;
import com.portfolio.payment.service.PaymentCallbackService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(
        name = "02. 결제 API",
        description = "구매한도 검증, 결제 요청 및 PG CALLBACK 처리"
)
@RestController
@RequestMapping("/api/payments")
@RequiredArgsConstructor
public class PaymentController {

    private final PaymentValidationService paymentValidationService;
    private final PaymentService paymentService;
	private final PaymentCallbackService paymentCallbackService;

    /**
     * 구매 가능 여부 및 구매한도 검증
     */
	@Operation(
		summary = "구매 가능 여부 검증",
		description = "회원 상태, 1회 구매한도 및 월간 구매한도를 검증합니다."
	)
    @PostMapping("/validate")
    public PaymentValidationResponse validate(
            @Valid @RequestBody PaymentValidationRequest request
    ) {

        return paymentValidationService.validate(request);
    }

    /**
     * 결제 요청 등록
     */
	@Operation(
        summary = "결제 요청 등록",
        description = "구매한도 및 중복 결제를 검증하고, pg_type으로 선택한 PG사에 결제를 요청한 뒤 결제 대기 상태로 등록합니다."
	)
    @PostMapping
    public PaymentResponse createPayment(
            @Valid @RequestBody PaymentRequest request
    ) {

        try {

            return paymentService.createPayment(request);

        } catch (DuplicateKeyException e) {

            return PaymentResponse.fail(
                    "DUPLICATE_PAYMENT",
                    "이미 등록된 결제 요청번호입니다."
            );
        }
    }

    /**
     * 지원 PG사 목록 조회
     */
    @Operation(
        summary = "지원 PG사 목록 조회",
        description = "결제 요청 시 pg_type으로 선택할 수 있는 PG사 목록을 조회합니다."
    )
    @GetMapping("/pg-types")
    public List<PgTypeResponse> getPgTypes() {

        return paymentService.getPgTypes();
    }

    /**
     * 결제 정보 조회
     */
    @Operation(
        summary = "결제 정보 조회",
        description = "결제 ID를 기준으로 현재 결제 상태를 조회합니다."
	)
	@GetMapping("/{paymentId}")
    public PaymentResponse getPayment(
            @PathVariable("paymentId") Long paymentId
    ) {

        return paymentService.getPayment(paymentId);
    }

	/**
	 * PG CALLBACK 결제 결과 처리
	 */
	@Operation(
        summary = "Mock PG CALLBACK 처리",
        description = "결제 승인 또는 실패 결과를 반영하며 중복 및 지연 CALLBACK을 방지합니다."
	)
	@PostMapping("/callback")
	public PaymentCallbackResponse callback(
			@Valid @RequestBody PaymentCallbackRequest request
	) {

		return paymentCallbackService.processCallback(request);
	}

}