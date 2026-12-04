package com.portfolio.payment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PgTypeResponse(

        @JsonProperty("pg_type")
        String pgType,

        @JsonProperty("pg_name")
        String pgName

) {
}
