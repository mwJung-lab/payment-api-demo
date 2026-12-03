package com.portfolio.payment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.portfolio.payment.entity.MemberEntity;

public record MemberResponse(

        @JsonProperty("member_id")
        String memberId,

        @JsonProperty("member_name")
        String memberName,

        @JsonProperty("buy_status")
        String buyStatus,

        @JsonProperty("limit_once")
        long limitOnce,

        @JsonProperty("limit_monthly")
        long limitMonthly,

        @JsonProperty("monthly_used")
        long monthlyUsed,

        @JsonProperty("monthly_remain")
        long monthlyRemain

) {

    public static MemberResponse from(MemberEntity entity) {

        return new MemberResponse(
                entity.getMemberId(),
                entity.getMemberName(),
                entity.getBuyStatus(),
                entity.getLimitOnce(),
                entity.getLimitMonthly(),
                entity.getMonthlyUsed(),
                Math.max(
                        0,
                        entity.getLimitMonthly() - entity.getMonthlyUsed()
                )
        );
    }

}