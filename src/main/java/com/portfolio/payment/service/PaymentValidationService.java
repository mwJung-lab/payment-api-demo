package com.portfolio.payment.service;

import com.portfolio.payment.dto.PaymentValidationRequest;
import com.portfolio.payment.dto.PaymentValidationResponse;
import com.portfolio.payment.entity.MemberEntity;
import com.portfolio.payment.mapper.MemberMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PaymentValidationService {

    private final MemberMapper memberMapper;

    /**
     * 회원 구매 가능 여부 검증
     */
    public PaymentValidationResponse validate(
            PaymentValidationRequest request
    ) {

        // 회원 정보 조회
        MemberEntity member =
                memberMapper.findByMemberId(request.memberId());

        return validateMember(member, request.amount());
    }

    /**
     * 회원 구매 정책 검증
     */
    public PaymentValidationResponse validateMember(
            MemberEntity member,
            long amount
    ) {

        // 1. 구매금액 유효성 체크
        if (amount <= 0) {

            return PaymentValidationResponse.fail(
                    "INVALID_AMOUNT",
                    "구매금액은 0보다 커야 합니다."
            );
        }

        // 2. 회원 존재 여부 체크
        if (member == null) {

            return PaymentValidationResponse.fail(
                    "MEMBER_NOT_FOUND",
                    "회원 정보를 찾을 수 없습니다."
            );
        }

        // 3. 구매 가능 상태 체크
        if (!"ACTIVE".equals(member.getBuyStatus())) {

            return PaymentValidationResponse.fail(
                    "BUY_BLOCKED",
                    "구매가 제한된 회원입니다."
            );
        }

        // 4. 1회 구매한도 체크
        if (amount > member.getLimitOnce()) {

            return PaymentValidationResponse.fail(
                    "ONCE_LIMIT",
                    "1회 구매한도를 초과하였습니다."
            );
        }

        // 5. 월간 잔여 구매한도 계산
        long monthlyRemain = Math.max(
                0,
                member.getLimitMonthly() - member.getMonthlyUsed()
        );

        // 6. 월간 구매한도 체크
        if (amount > monthlyRemain) {

            return PaymentValidationResponse.fail(
                    "MONTH_LIMIT",
                    "월간 구매한도를 초과하였습니다."
            );
        }

        // 7. 구매 가능
        return PaymentValidationResponse.success();
    }

}