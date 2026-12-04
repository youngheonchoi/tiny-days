package com.tinydays.backend.service.weather;



import java.net.http.*;
import java.time.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WeatherServiceTests {
    private static final Instant NOW = Instant.parse("2026-11-30T01:15:00Z");

    @SuppressWarnings("unchecked")
    private HttpClient clientWithCode(String code) throws Exception {
        HttpClient client = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("""
            {"response":{"header":{"resultCode":"00"},"body":{"items":{"item":[
              {"category":"PTY","obsrValue":"%s"}
            ]}}}}
            """.formatted(code));
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);
        return client;
    }

    @ParameterizedTest
    @CsvSource({"0,none", "1,rain", "2,snow", "3,snow", "4,rain", "5,rain", "6,snow", "7,snow", "-999,none"})
    void mapsPrecipitationCodes(String code, String mode) throws Exception {
        var service = new WeatherService("test-key", clientWithCode(code), Clock.fixed(NOW, ZoneOffset.UTC));
        assertThat(service.current().mode()).isEqualTo(mode);
    }

    @Test
    @SuppressWarnings("unchecked")
    void sharesHourlyCacheAndEncodesKeyOnce() throws Exception {
        var client = clientWithCode("1");
        var service = new WeatherService("test+key/=", client, Clock.fixed(NOW, ZoneOffset.UTC));
        var first = service.current();
        assertThat(service.current()).isEqualTo(first);
        assertThat(first.nextRefreshAt()).isEqualTo(NOW.plusSeconds(3600));
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(client).send(request.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(request.getValue().uri().getRawQuery())
            .contains("serviceKey=test%2Bkey%2F%3D", "base_date=20261130", "base_time=1000", "nx=60&ny=127");
    }

    @Test
    @SuppressWarnings("unchecked")
    void usesPreviousDateBeforeFirstPublicationOfDay() throws Exception {
        var client = clientWithCode("0");
        var clock = Clock.fixed(Instant.parse("2026-11-29T15:05:00Z"), ZoneOffset.UTC);
        new WeatherService("test-key", client, clock).current();
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(client).send(request.capture(), any(HttpResponse.BodyHandler.class));
        assertThat(request.getValue().uri().getRawQuery()).contains("base_date=20261129", "base_time=2300");
    }

    @Test
    void missingKeyMakesNoRequests() {
        var client = mock(HttpClient.class);
        var service = new WeatherService("", client, Clock.fixed(NOW, ZoneOffset.UTC));
        assertThat(service.current().observedAt()).isNull();
        assertThat(service.current().mode()).isEqualTo("none");
        verifyNoInteractions(client);
    }

    @Test
    @SuppressWarnings("unchecked")
    void refreshesAfterExpiryAndDiscardsOldWeatherOnFailure() throws Exception {
        var clock = mock(Clock.class);
        when(clock.instant()).thenReturn(NOW, NOW.plusSeconds(3600), NOW.plusSeconds(4 * 3600));
        var client = clientWithCode("3");
        var response = client.send(HttpRequest.newBuilder(java.net.URI.create("https://example.com")).build(), HttpResponse.BodyHandlers.ofString());
        clearInvocations(client);
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
            .thenReturn(response).thenReturn(response).thenThrow(new java.io.IOException());
        var service = new WeatherService("test-key", client, clock);
        assertThat(service.current().mode()).isEqualTo("snow");
        assertThat(service.current().observedAt()).isEqualTo(NOW.plusSeconds(3600 - 15 * 60));
        assertThat(service.current().mode()).isEqualTo("none");
        verify(client, times(3)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void failuresAreThrottledAndDoNotExposeCredentials() throws Exception {
        var client = mock(HttpClient.class);
        when(client.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class)))
            .thenThrow(new java.io.IOException("private-service-key"));
        var service = new WeatherService("private-service-key", client, Clock.fixed(NOW, ZoneOffset.UTC));
        var value = service.current();
        assertThat(value.mode()).isEqualTo("none");
        assertThat(value.nextRefreshAt()).isEqualTo(NOW.plusSeconds(600));
        assertThat(service.current().toString()).doesNotContain("private-service-key");
        verify(client).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }
}
