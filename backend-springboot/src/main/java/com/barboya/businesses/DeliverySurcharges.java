package com.barboya.businesses;

import com.barboya.common.Colombia;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** Reglas vigentes de los recargos. */
@Entity
@Table(name = "delivery_surcharges")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeliverySurcharges {

    static final int ID = 1;
    /** Por mas que se sumen, la tarifa nunca sube mas que esto. */
    static final int MAX_TOTAL_PERCENT = 60;

    public enum Reason {
        NIGHT,
        HIGH_DEMAND,
        WEATHER
    }

    public record Applied(Reason reason, int percent) {
    }

    @Id
    private Integer id;
    private int nightPercent;
    private int nightFrom;
    private int nightTo;
    private int demandPercent;
    private int demandMinWaiting;
    private int weatherPercent;
    private Instant weatherUntil;
    private Instant updatedAt;

    @Version
    private Long version;

    void change(int night, int from, int to, int demand, int minWaiting, int weather, Instant until, Instant now) {
        nightPercent = night;
        nightFrom = from;
        nightTo = to;
        demandPercent = demand;
        demandMinWaiting = minWaiting;
        weatherPercent = weather;
        weatherUntil = until;
        updatedAt = now;
    }

    /**
     * @param when      hora para la que es la entrega
     * @param immediate el clima y la demanda de ahora no dicen nada de un pedido para despues
     */
    List<Applied> applying(Instant when, boolean immediate, boolean highDemand) {
        List<Applied> applied = new ArrayList<>();
        if (nightPercent > 0 && atNight(LocalTime.ofInstant(when, Colombia.ZONE).getHour())) {
            applied.add(new Applied(Reason.NIGHT, nightPercent));
        }
        if (immediate && demandPercent > 0 && highDemand) {
            applied.add(new Applied(Reason.HIGH_DEMAND, demandPercent));
        }
        if (immediate && weatherPercent > 0 && weatherUntil != null && when.isBefore(weatherUntil)) {
            applied.add(new Applied(Reason.WEATHER, weatherPercent));
        }
        return applied;
    }

    private boolean atNight(int hour) {
        return nightFrom <= nightTo ? hour >= nightFrom && hour < nightTo : hour >= nightFrom || hour < nightTo;
    }
}
