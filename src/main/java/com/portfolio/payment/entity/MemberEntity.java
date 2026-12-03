package com.portfolio.payment.entity;

import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
public class MemberEntity {

    private String memberId;
    private String memberName;

    private String buyStatus;

    private long limitOnce;
    private long limitMonthly;
    private long monthlyUsed;

    private LocalDateTime createDate;
    private LocalDateTime updateDate;

}