package com.farmacia.pos.config;

import java.time.ZoneId;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(String zonaHoraria, Seguridad seguridad) {

    public record Seguridad(String jwtSecret, long jwtExpiracionMinutos, List<String> corsOrigenes) {
    }

    public ZoneId zona() {
        return ZoneId.of(zonaHoraria);
    }
}
