package com.colima.oms.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public record ServiceToken(
        @JsonProperty("access_token") String accessToken,
        @JsonProperty("expires_in") long expiresIn) {
}
