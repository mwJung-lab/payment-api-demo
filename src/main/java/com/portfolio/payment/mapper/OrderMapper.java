package com.portfolio.payment.mapper;

import com.portfolio.payment.entity.OrderEntity;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface OrderMapper {

    List<OrderEntity> findAll(
            @Param("memberId") String memberId
    );

    OrderEntity findByOrderId(
            @Param("orderId") Long orderId
    );

}