package com.colima.oms.exception;

import org.springframework.web.client.RestClientException;

// A RestClientException, so callers treat it as the target being unreachable
public class ServiceTokenUnavailableException extends RestClientException {

    public ServiceTokenUnavailableException(String audience, Throwable cause) {
        super("Cannot get a token for " + audience, cause);
    }
}
