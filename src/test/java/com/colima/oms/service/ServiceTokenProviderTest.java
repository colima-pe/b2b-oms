package com.colima.oms.service;

import com.colima.oms.client.AuthClient;
import com.colima.oms.config.AuthClientProperties;
import com.colima.oms.exception.ServiceTokenUnavailableException;
import com.colima.oms.model.ServiceToken;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;

import java.time.Clock;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;

class ServiceTokenProviderTest {

    private static final Instant NOW = Instant.parse("2026-12-05T15:00:00Z");

    private final AuthClient auth = mock(AuthClient.class);
    private final Clock clock = mock(Clock.class);
    private final ServiceTokenProvider provider = new ServiceTokenProvider(auth, new AuthClientProperties(null, "me", "secret", null, null), clock);

    // The request carries our credentials and names one target
    @Test
    @SuppressWarnings("unchecked")
    void asksForATokenOfTheTarget() {
        given(clock.instant()).willReturn(NOW);
        given(auth.serviceToken(any())).willReturn(new ServiceToken("first", 120));

        String token = provider.token("target", "read");

        ArgumentCaptor<MultiValueMap<String, String>> form = ArgumentCaptor.forClass(MultiValueMap.class);
        then(auth).should().serviceToken(form.capture());
        assertThat(token).isEqualTo("first");
        assertThat(form.getValue().toSingleValueMap())
                .containsEntry("grant_type", "client_credentials")
                .containsEntry("client_id", "me")
                .containsEntry("client_secret", "secret")
                .containsEntry("audience", "target")
                .containsEntry("scope", "read");
    }

    // A token is reused until 30 seconds before it expires
    @Test
    void renewsATokenShortlyBeforeItExpires() {
        given(clock.instant()).willReturn(NOW);
        given(auth.serviceToken(any())).willReturn(new ServiceToken("first", 120), new ServiceToken("second", 120));
        provider.token("target", "read");

        given(clock.instant()).willReturn(NOW.plusSeconds(89));
        String reused = provider.token("target", "read");
        given(clock.instant()).willReturn(NOW.plusSeconds(90));
        String renewed = provider.token("target", "read");

        assertThat(reused).isEqualTo("first");
        assertThat(renewed).isEqualTo("second");
    }

    // Each audience and scope has its own token
    @Test
    void keepsOneTokenPerTarget() {
        given(clock.instant()).willReturn(NOW);
        given(auth.serviceToken(any())).willReturn(new ServiceToken("first", 120), new ServiceToken("second", 120));

        String one = provider.token("one", "read");
        String other = provider.token("other", "read");

        assertThat(one).isNotEqualTo(other);
        then(auth).should(times(2)).serviceToken(any());
    }

    // A failure is not cached, so the next call asks again
    @Test
    void doesNotKeepFailures() {
        given(clock.instant()).willReturn(NOW);
        given(auth.serviceToken(any()))
                .willThrow(new ResourceAccessException("down"))
                .willReturn(new ServiceToken("first", 120));

        assertThatThrownBy(() -> provider.token("target", "read"))
                .isInstanceOf(ServiceTokenUnavailableException.class);
        String token = provider.token("target", "read");

        assertThat(token).isEqualTo("first");
    }
}
