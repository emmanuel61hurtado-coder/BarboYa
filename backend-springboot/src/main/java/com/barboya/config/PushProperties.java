package com.barboya.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Claves VAPID propias para Web Push. Sin ellas solo hay avisos dentro de la aplicacion. */
@ConfigurationProperties(prefix = "barboya.push")
public record PushProperties(
        @DefaultValue("") String publicKey,
        @DefaultValue("") String privateKey,
        @DefaultValue("") String subject) {

    public boolean enabled() {
        return !publicKey.isBlank() && !privateKey.isBlank() && !subject.isBlank();
    }

    @Override
    public String toString() {
        return "PushProperties[enabled=" + enabled() + "]";
    }
}
