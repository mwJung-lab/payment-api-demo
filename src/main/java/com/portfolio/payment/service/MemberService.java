package com.portfolio.payment.service;

import com.portfolio.payment.dto.MemberResponse;
import com.portfolio.payment.entity.MemberEntity;
import com.portfolio.payment.mapper.MemberMapper;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class MemberService {

    private final MemberMapper memberMapper;

    /**
     * 전체 회원 목록 조회
     */
    public List<MemberResponse> getMembers() {

        return memberMapper.findAll()
                .stream()
                .map(MemberResponse::from)
                .toList();
    }

    /**
     * 회원 단건 조회
     */
    public MemberResponse getMember(String memberId) {

        MemberEntity member =
                memberMapper.findByMemberId(memberId);

        if (member == null) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "회원 정보를 찾을 수 없습니다."
            );
        }

        return MemberResponse.from(member);
    }

}