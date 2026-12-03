package com.portfolio.payment.mapper;

import com.portfolio.payment.entity.MemberEntity;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface MemberMapper {

    List<MemberEntity> findAll();

    MemberEntity findByMemberId(
            @Param("memberId") String memberId
    );

    MemberEntity findByMemberIdForUpdate(
            @Param("memberId") String memberId
    );

    int updateMonthlyUsed(
            @Param("memberId") String memberId,
            @Param("amount") long amount
    );

}