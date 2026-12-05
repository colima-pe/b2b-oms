package com.colima.oms.client;

import com.colima.oms.model.ServiceToken;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;

// All calls to b2b-auth, see contracts/auth-token.yaml; its public keys are read by the token decoder
@HttpExchange
public interface AuthClient {

    @PostExchange(value = "/oauth/token", contentType = "application/x-www-form-urlencoded")
    ServiceToken serviceToken(@RequestBody MultiValueMap<String, String> form);
}
