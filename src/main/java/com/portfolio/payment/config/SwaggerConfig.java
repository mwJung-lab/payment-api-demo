package com.portfolio.payment.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class SwaggerConfig {

    @Bean
    public OpenAPI paymentOpenAPI() {

        return new OpenAPI()
                .info(
                        new Info()
                                .title("Payment API Demo")
                                .version("1.1.0")
                                .description("""
                                        B2C 결제 및 주문 처리 API

                                        - 회원 정보 및 구매한도 조회
                                        - 구매 가능 여부 검증
                                        - 결제 요청 및 중복 결제 방지
                                        - PG사별 비인증 결제 분기 (Mock PG A/B)
                                        - Mock PG CALLBACK 처리
                                        - 중복 및 지연 CALLBACK 방지
                                        - 주문 생성 및 구매금액 갱신
                                        - 주문 정보 조회

                                        개인 포트폴리오용 Mock API 프로젝트입니다.
                                        실제 PG 결제 및 운영 데이터는 사용하지 않습니다.
                                        """)
                );
    }

}