package com.portfolio.payment.service;

import com.portfolio.payment.dto.PaymentRequest;
import com.portfolio.payment.dto.PaymentResponse;
import com.portfolio.payment.dto.PaymentValidationResponse;

import com.portfolio.payment.entity.MemberEntity;
import com.portfolio.payment.entity.PaymentEntity;

import com.portfolio.payment.mapper.MemberMapper;
import com.portfolio.payment.mapper.PaymentMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private final MemberMapper memberMapper;
    private final PaymentMapper paymentMapper;
    private final PaymentValidationService paymentValidationService;

    /**
     * 결제 요청 등록
     */
    @Transactional(rollbackFor = Exception.class)
    public PaymentResponse createPayment(PaymentRequest request) {

        // 1. 회원 정보 조회 및 행 잠금
        MemberEntity member =
                memberMapper.findByMemberIdForUpdate(
                        request.memberId()
                );

        if (member == null) {

            return PaymentResponse.fail(
                    "MEMBER_NOT_FOUND",
                    "회원 정보를 찾을 수 없습니다."
            );
        }

        // 2. 결제 요청번호 중복 체크
        PaymentEntity existingPayment =
                paymentMapper.findByMerchantUid(
                        request.merchantUid()
                );

        if (existingPayment != null) {

            return PaymentResponse.fail(
                    "DUPLICATE_PAYMENT",
                    "이미 등록된 결제 요청번호입니다."
            );
        }

        // 3. 기존 주문 존재 여부 체크
        int orderCount = paymentMapper.countExistingOrder(
                request.memberId(),
                request.basketGroupId()
        );

        if (orderCount > 0) {

            return PaymentResponse.fail(
                    "ORDER_ALREADY_EXISTS",
                    "이미 생성된 주문입니다."
            );
        }

        // 4. 장바구니 그룹 결제 중복 체크
        int activePaymentCount = paymentMapper.countActivePayment(
                request.memberId(),
                request.basketGroupId()
        );

        if (activePaymentCount > 0) {

            return PaymentResponse.fail(
                    "PAYMENT_IN_PROGRESS",
                    "이미 진행 중이거나 승인된 결제가 있습니다."
            );
        }

        // 5. 공통 구매 정책 검증
        PaymentValidationResponse validation =
                paymentValidationService.validateMember(
                        member,
                        request.amount()
                );

        if (!validation.available()) {

            return PaymentResponse.fail(
                    validation.code(),
                    validation.message()
            );
        }

        // 6. 현재 결제 대기금액 조회
        long pendingAmount =
                paymentMapper.findPendingAmount(
                        request.memberId()
                );

        // 7. 실제 사용 가능한 월간 구매한도 계산
        long monthlyRemain = Math.max(
                0,
                member.getLimitMonthly() - member.getMonthlyUsed()
        );

        long availableAmount = Math.max(
                0,
                monthlyRemain - pendingAmount
        );

        // 8. 결제 대기금액 포함 구매한도 체크
        if (request.amount() > availableAmount) {

            return PaymentResponse.fail(
                    "MONTH_LIMIT",
                    "결제 대기금액을 포함한 월간 구매한도를 초과하였습니다."
            );
        }

        // 9. 결제 요청 데이터 구성
        PaymentEntity payment = new PaymentEntity();

        payment.setMerchantUid(request.merchantUid());
        payment.setMemberId(request.memberId());
        payment.setBasketGroupId(request.basketGroupId());

        payment.setPgType("MOCK_A");

        payment.setAmount(request.amount());
        payment.setPaymentStatus("WAIT");

        // 10. 결제 요청 등록
        paymentMapper.insertPayment(payment);

        // 11. 정상 응답
        return PaymentResponse.success(
                "PAYMENT_CREATED",
                "결제 요청이 등록되었습니다.",
                payment
        );
    }

    /**
     * 결제 정보 단건 조회
     */
    public PaymentResponse getPayment(Long paymentId) {

        PaymentEntity payment =
                paymentMapper.findByPaymentId(paymentId);

        if (payment == null) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "결제 정보를 찾을 수 없습니다."
            );
        }

        return PaymentResponse.success(
                "PAYMENT_FOUND",
                "결제 정보 조회에 성공하였습니다.",
                payment
        );
    }

}