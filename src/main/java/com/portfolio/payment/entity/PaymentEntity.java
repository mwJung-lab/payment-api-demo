package com.portfolio.payment.entity;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
public class PaymentEntity {

    private Long paymentId;
    private String merchantUid;

    private String memberId;
    private String basketGroupId;

    private String pgType;
    private String transactionId;

    private long amount;
    private String paymentStatus;

    private String failMessage;

    private LocalDateTime createDate;
    private LocalDateTime updateDate;
    private LocalDateTime paymentDate;

}