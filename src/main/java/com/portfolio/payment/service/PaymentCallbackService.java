package com.portfolio.payment.service;

import com.portfolio.payment.dto.PaymentCallbackRequest;
import com.portfolio.payment.dto.PaymentCallbackResponse;

import com.portfolio.payment.entity.PaymentEntity;

import com.portfolio.payment.mapper.MemberMapper;
import com.portfolio.payment.mapper.PaymentMapper;

import com.portfolio.payment.pg.PgRouter;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
@RequiredArgsConstructor
public class PaymentCallbackService {

    private final MemberMapper memberMapper;
    private final PaymentMapper paymentMapper;

    /**
     * PG CALLBACK 결과 처리
     */
    @Transactional(rollbackFor = Exception.class)
    public PaymentCallbackResponse processCallback(
            PaymentCallbackRequest request
    ) {

        // 1. 결제 요청번호로 기존 결제 조회
        PaymentEntity payment =
                paymentMapper.findByMerchantUid(
                        request.merchantUid()
                );

        if (payment == null) {

            return completeCallback(
                    request,
                    null,
                    null,
                    false,
                    "PAYMENT_NOT_FOUND",
                    "결제 정보를 찾을 수 없습니다."
            );
        }

        // 2. 회원 정보 행 잠금
        if (memberMapper.findByMemberIdForUpdate(
                payment.getMemberId()
        ) == null) {

            throw new IllegalStateException(
                    "결제 회원 정보가 존재하지 않습니다."
            );
        }

        // 3. 결제 정보 재조회 및 행 잠금
        payment = paymentMapper.findByPaymentIdForUpdate(
                payment.getPaymentId()
        );

        if (payment == null) {

            throw new IllegalStateException(
                    "처리할 결제 정보가 존재하지 않습니다."
            );
        }

        String beforeStatus = payment.getPaymentStatus();

        // 4. CALLBACK 발송 PG사 일치 여부 체크 (CASE 05)
        if (request.pgType() != null
                && !request.pgType().isBlank()
                && !PgRouter.normalize(request.pgType())
                        .equals(payment.getPgType())) {

            return completeCallback(
                    request,
                    beforeStatus,
                    beforeStatus,
                    false,
                    "PG_TYPE_MISMATCH",
                    "결제 요청 PG사와 CALLBACK PG사가 일치하지 않습니다."
            );
        }

        // 4-1. 결제금액 일치 여부 체크
        if (payment.getAmount() != request.amount()) {

            return completeCallback(
                    request,
                    beforeStatus,
                    beforeStatus,
                    false,
                    "AMOUNT_MISMATCH",
                    "결제 요청금액과 CALLBACK 금액이 일치하지 않습니다."
            );
        }

        // 5. 이미 처리된 결제인지 체크
        if (!"WAIT".equals(beforeStatus)) {

            // 동일 거래번호 및 동일 결제 결과인지 체크
            boolean duplicated =
                    beforeStatus.equals(request.status())
                    && Objects.equals(
                            payment.getTransactionId(),
                            request.transactionId()
                    );

            if (duplicated) {

                return completeCallback(
                        request,
                        beforeStatus,
                        beforeStatus,
                        false,
                        "ALREADY_PROCESSED",
                        "이미 처리된 CALLBACK입니다."
                );
            }

            return completeCallback(
                    request,
                    beforeStatus,
                    beforeStatus,
                    false,
                    "CALLBACK_IGNORED",
                    "이미 처리된 결제이므로 상태를 변경하지 않습니다."
            );
        }

        // 6. 결제 결과 반영
        int updateCount = paymentMapper.updateCallbackResult(
                payment.getPaymentId(),
                request.transactionId(),
                request.status()
        );

        if (updateCount != 1) {

            throw new IllegalStateException(
                    "결제 상태 갱신에 실패하였습니다."
            );
        }

        // 7. 결제 실패 결과 처리
        if ("FAILED".equals(request.status())) {

            return completeCallback(
                    request,
                    beforeStatus,
                    "FAILED",
                    true,
                    "PAYMENT_FAILED",
                    "결제 실패 결과가 반영되었습니다."
            );
        }

        // 8. 결제 승인 후 주문 생성
        int orderCount = paymentMapper.insertOrder(
                payment.getPaymentId()
        );

        if (orderCount != 1) {

            throw new IllegalStateException(
                    "주문 생성에 실패하였습니다."
            );
        }

        // 9. 회원 월간 구매금액 갱신
        int memberCount = memberMapper.updateMonthlyUsed(
                payment.getMemberId(),
                payment.getAmount()
        );

        if (memberCount != 1) {

            throw new IllegalStateException(
                    "회원 월간 구매금액 갱신에 실패하였습니다."
            );
        }

        // 10. 정상 승인 및 CALLBACK 이력 등록
        return completeCallback(
                request,
                beforeStatus,
                "SUCCESS",
                true,
                "ORDER_CREATED",
                "결제 승인 및 주문 생성이 완료되었습니다."
        );
    }

    /**
     * CALLBACK 수신 이력 등록 및 응답 생성
     */
    private PaymentCallbackResponse completeCallback(
            PaymentCallbackRequest request,
            String beforeStatus,
            String afterStatus,
            boolean applied,
            String code,
            String message
    ) {

        paymentMapper.insertCallbackLog(
                request.merchantUid(),
                request.transactionId(),
                request.status(),
                request.amount(),
                beforeStatus,
                afterStatus,
                applied ? "Y" : "N",
                code + " : " + message
        );

        return new PaymentCallbackResponse(
                applied,
                code,
                message,
                afterStatus
        );
    }

}