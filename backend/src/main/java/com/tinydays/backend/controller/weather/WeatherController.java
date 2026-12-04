package com.tinydays.backend.controller.weather;

import com.tinydays.backend.service.weather.WeatherService;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class WeatherController {
    private final WeatherService weather;

    public WeatherController(WeatherService weather) {
        this.weather = weather;
    }

    @GetMapping("/api/client/weather")
    public WeatherService.Weather current() {
        return weather.current();
    }
}
