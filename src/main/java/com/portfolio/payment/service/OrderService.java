package com.portfolio.payment.service;

import com.portfolio.payment.dto.OrderResponse;
import com.portfolio.payment.entity.OrderEntity;
import com.portfolio.payment.mapper.OrderMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrderService {

    private final OrderMapper orderMapper;

    /**
     * 주문 목록 조회
     */
    public List<OrderResponse> getOrders(String memberId) {

        return orderMapper.findAll(memberId)
                .stream()
                .map(OrderResponse::from)
                .toList();
    }

    /**
     * 주문 단건 조회
     */
    public OrderResponse getOrder(Long orderId) {

        OrderEntity order =
                orderMapper.findByOrderId(orderId);

        if (order == null) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "주문 정보를 찾을 수 없습니다."
            );
        }

        return OrderResponse.from(order);
    }

}