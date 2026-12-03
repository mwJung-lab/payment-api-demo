package com.portfolio.payment.controller;

import com.portfolio.payment.dto.MemberResponse;
import com.portfolio.payment.service.MemberService;

import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import java.util.List;

@Tag(
        name = "01. 회원 API",
        description = "회원 정보 및 구매한도 조회"
)
@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;

    /**
     * 전체 회원 목록 조회
     */
    @GetMapping
    public List<MemberResponse> getMembers() {

        return memberService.getMembers();
    }

    /**
	 * 회원 단건 조회
	 */
	@Operation(
			summary = "회원 단건 조회",
			description = "회원 ID를 기준으로 회원 정보와 구매한도를 조회합니다."
	)
    @GetMapping("/{memberId}")
    public MemberResponse getMember(
            @PathVariable("memberId") String memberId
    ) {

        return memberService.getMember(memberId);
    }

}