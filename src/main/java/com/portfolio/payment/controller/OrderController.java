package com.portfolio.payment.controller;

import com.portfolio.payment.dto.OrderResponse;
import com.portfolio.payment.service.OrderService;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import java.util.List;

@Tag(
        name = "03. 주문 API",
        description = "결제 승인 후 생성된 주문 정보 조회"
)
@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    /**
     * 주문 목록 조회
     */
    @Operation(
        summary = "주문 목록 조회",
        description = "전체 주문 또는 특정 회원의 주문 목록을 조회합니다."
	)
	@GetMapping
    public List<OrderResponse> getOrders(
            @RequestParam(
                    name = "member_id",
                    required = false
            ) String memberId
    ) {

        return orderService.getOrders(memberId);
    }

    /**
     * 주문 단건 조회
     */
    @Operation(
        summary = "주문 단건 조회",
        description = "주문 ID를 기준으로 주문 정보 및 관련 결제 정보를 조회합니다."
	)
	@GetMapping("/{orderId}")
    public OrderResponse getOrder(
            @PathVariable("orderId") Long orderId
    ) {

        return orderService.getOrder(orderId);
    }

}