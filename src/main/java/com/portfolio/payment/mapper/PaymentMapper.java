package com.portfolio.payment.mapper;

import com.portfolio.payment.entity.PaymentEntity;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface PaymentMapper {

    int insertPayment(PaymentEntity payment);

    PaymentEntity findByPaymentId(
            @Param("paymentId") Long paymentId
    );

    PaymentEntity findByMerchantUid(
            @Param("merchantUid") String merchantUid
    );

    long findPendingAmount(
            @Param("memberId") String memberId
    );

    int countExistingOrder(
            @Param("memberId") String memberId,
            @Param("basketGroupId") String basketGroupId
    );

    int countActivePayment(
            @Param("memberId") String memberId,
            @Param("basketGroupId") String basketGroupId
    );

	// 결제 정보 조회 및 행 잠금
	PaymentEntity findByPaymentIdForUpdate(
			@Param("paymentId") Long paymentId
	);

	// CALLBACK 결제 결과 반영
	int updateCallbackResult(
			@Param("paymentId") Long paymentId,
			@Param("transactionId") String transactionId,
			@Param("status") String status
	);

	// 결제 승인 후 주문 생성
	int insertOrder(
			@Param("paymentId") Long paymentId
	);

	// CALLBACK 수신 이력 등록
	int insertCallbackLog(
			@Param("merchantUid") String merchantUid,
			@Param("transactionId") String transactionId,
			@Param("callbackStatus") String callbackStatus,
			@Param("callbackAmount") long callbackAmount,
			@Param("beforeStatus") String beforeStatus,
			@Param("afterStatus") String afterStatus,
			@Param("appliedYn") String appliedYn,
			@Param("resultMessage") String resultMessage
	);

}