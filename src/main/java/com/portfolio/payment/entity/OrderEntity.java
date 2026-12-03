package com.portfolio.payment.entity;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
public class OrderEntity {

    private Long orderId;
    private Long paymentId;

    private String memberId;
    private String basketGroupId;

    private long orderAmount;
    private String orderStatus;

    private LocalDateTime createDate;
    private LocalDateTime updateDate;

    // 결제 연계 정보
    private String merchantUid;
    private String pgType;
    private String transactionId;
    private String paymentStatus;

    private LocalDateTime paymentDate;

}