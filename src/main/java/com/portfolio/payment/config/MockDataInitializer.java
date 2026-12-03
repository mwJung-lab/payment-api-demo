package com.portfolio.payment.config;

import com.fasterxml.jackson.annotation.JsonProperty;

import tools.jackson.databind.json.JsonMapper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.InputStream;

@Component
public class MockDataInitializer implements ApplicationRunner {

    private static final Logger log =
            LoggerFactory.getLogger(MockDataInitializer.class);

    private final JdbcTemplate jdbcTemplate;
    private final JsonMapper jsonMapper;

    public MockDataInitializer(
            JdbcTemplate jdbcTemplate,
            JsonMapper jsonMapper
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.jsonMapper = jsonMapper;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void run(ApplicationArguments args) throws Exception {

        // 1. 기존 회원 데이터 존재 여부 확인
        Long memberCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM MEMBER",
                Long.class
        );

        if (memberCount != null && memberCount > 0) {
            log.info("[MockData] Member data already exists.");
            return;
        }

        // 2. JSON 파일 읽기
        ClassPathResource resource =
                new ClassPathResource("mock/members.json");

        MockMember[] members;

        try (InputStream inputStream = resource.getInputStream()) {
            members = jsonMapper.readValue(
                    inputStream,
                    MockMember[].class
            );
        }

        // 3. 회원 데이터 등록
        String sql = """
                INSERT INTO MEMBER (
                    MEMBER_ID,
                    BUY_STATUS,
                    LIMIT_ONCE,
                    LIMIT_MONTHLY,
                    MONTHLY_USED
                ) VALUES (
                    ?, ?, ?, ?, ?
                )
                """;

        int insertCount = 0;

        for (MockMember member : members) {

            insertCount += jdbcTemplate.update(
                    sql,
                    member.memberId(),
                    member.buyStatus(),
                    member.limitOnce(),
                    member.limitMonthly(),
                    member.monthlyUsed()
            );

            log.info(
                    "[MockData] Member initialized: {}",
                    member.memberId()
            );
        }

        // 4. 초기화 결과 출력
        log.info(
                "[MockData] Member initialization completed. Count: {}",
                insertCount
        );
    }

    // JSON 데이터 매핑용 DTO
    public record MockMember(
            @JsonProperty("member_id")
            String memberId,

            @JsonProperty("buy_status")
            String buyStatus,

            @JsonProperty("limit_once")
            long limitOnce,

            @JsonProperty("limit_monthly")
            long limitMonthly,

            @JsonProperty("monthly_used")
            long monthlyUsed
    ) {
    }
}