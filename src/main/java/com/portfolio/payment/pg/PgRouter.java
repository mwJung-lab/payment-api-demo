package com.portfolio.payment.pg;

import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * PG사 구분값으로 결제 Component를 선택한다. (Strategy Pattern)
 *
 * 등록된 모든 PgComponent Bean을 주입받으므로
 * 신규 PG사는 Component Bean 추가만으로 확장된다.
 */
@Component
public class PgRouter {

    public static final String DEFAULT_PG_TYPE = MockAPgComponent.PG_TYPE;

    private final Map<String, PgComponent> components;

    public PgRouter(List<PgComponent> pgComponents) {

        Map<String, PgComponent> map = new LinkedHashMap<>();

        for (PgComponent component : pgComponents) {

            String pgType = normalize(component.pgType());

            if (map.putIfAbsent(pgType, component) != null) {

                throw new IllegalStateException(
                        "중복된 PG사 구분값입니다: " + pgType
                );
            }
        }

        this.components = Collections.unmodifiableMap(map);
    }

    /**
     * PG사 구분값 정규화 (미입력 시 기본 PG사)
     */
    public static String normalize(String pgType) {

        if (pgType == null || pgType.isBlank()) {
            return DEFAULT_PG_TYPE;
        }

        return pgType.trim().toUpperCase(Locale.ROOT);
    }

    /**
     * PG사 Component 조회
     */
    public Optional<PgComponent> find(String pgType) {

        return Optional.ofNullable(components.get(normalize(pgType)));
    }

    /**
     * 지원 PG사 목록
     */
    public List<PgComponent> supportedComponents() {

        return List.copyOf(components.values());
    }

}
