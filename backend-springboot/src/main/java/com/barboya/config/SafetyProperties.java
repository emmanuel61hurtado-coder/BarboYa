package com.barboya.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;
import java.util.List;

/**
 * Boton SOS. Los telefonos de la estacion son los del directorio de la Policia
 * Nacional (policia.gov.co/directorio/barbosa, Santander), consultado el
 * 1 de diciembre de 2026; confirmarlos antes de publicar y cambiarlos aqui o con
 * variables de entorno si la Policia los actualiza.
 *
 * @param publicUrl direccion publica de la aplicacion; sin ella no se envian correos
 *                  a los contactos, porque no habria enlace que incluir
 */
@ConfigurationProperties(prefix = "barboya.safety")
public record SafetyProperties(
        @DefaultValue("") String publicUrl,
        @DefaultValue("Estación de Policía de Barbosa") String policeStation,
        @DefaultValue({"3153381330", "3133698428"}) List<String> policePhones,
        @DefaultValue("24h") Duration maxDuration) {
}
