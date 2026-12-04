package com.tinydays.backend.service.weather;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

@Service
public class WeatherService {
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final String ENDPOINT = "https://apis.data.go.kr/1360000/VilageFcstInfoService_2.0/getUltraSrtNcst";
    private final String serviceKey;
    private final HttpClient client;
    private final Clock clock;
    private final JsonMapper json = JsonMapper.builder().build();
    private String mode = "none";
    private Instant observedAt;
    private Instant nextAttemptAt = Instant.MIN;

    @Autowired
    public WeatherService(@Value("${app.weather.service-key:}") String serviceKey) {
        this(serviceKey, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(), Clock.systemUTC());
    }

    WeatherService(String serviceKey, HttpClient client, Clock clock) {
        this.serviceKey = serviceKey.strip();
        this.client = client;
        this.clock = clock;
    }

    public record Weather(String mode, Instant observedAt, Instant nextRefreshAt) {
    }

    // Serialize requests so concurrent clients share one upstream fetch per server instance.
    public synchronized Weather current() {
        Instant now = clock.instant();
        if (now.isBefore(nextAttemptAt)) return snapshot(now);
        if (serviceKey.isEmpty()) {
            nextAttemptAt = now.plus(Duration.ofHours(1));
            return snapshot(now);
        }
        ZonedDateTime base = now.atZone(SEOUL).minusMinutes(15).truncatedTo(ChronoUnit.HOURS);
        nextAttemptAt = now.plus(Duration.ofMinutes(10));
        try {
            String query = "?serviceKey=" + URLEncoder.encode(serviceKey, StandardCharsets.UTF_8)
                    + "&dataType=JSON&pageNo=1&numOfRows=100&nx=60&ny=127&base_date="
                    + base.toLocalDate().format(DateTimeFormatter.BASIC_ISO_DATE)
                    + "&base_time=" + base.format(DateTimeFormatter.ofPattern("HHmm"));
            var request = HttpRequest.newBuilder(URI.create(ENDPOINT + query))
                    .timeout(Duration.ofSeconds(8)).GET().build();
            var response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) return snapshot(now);
            var root = json.readTree(response.body()).path("response");
            if (!"00".equals(root.path("header").path("resultCode").asText())) return snapshot(now);
            var items = root.path("body").path("items").path("item");
            for (var item : items) {
                if (!"PTY".equals(item.path("category").asText())) continue;
                String code = item.path("obsrValue").asText();
                String nextMode = switch (code) {
                    case "0" -> "none";
                    case "1", "4", "5" -> "rain";
                    case "2", "3", "6", "7" -> "snow";
                    default -> null;
                };
                if (nextMode == null) return snapshot(now);
                mode = nextMode;
                observedAt = base.toInstant();
                nextAttemptAt = base.plusHours(1).plusMinutes(15).toInstant();
                return snapshot(now);
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
        } catch (Exception exception) {
            // Keep credentials and upstream error bodies out of responses and logs.
        }
        return snapshot(now);
    }

    private Weather snapshot(Instant now) {
        if (observedAt == null || observedAt.plus(Duration.ofHours(3)).isBefore(now)) {
            return new Weather("none", null, nextAttemptAt);
        }
        return new Weather(mode, observedAt, nextAttemptAt);
    }
}
