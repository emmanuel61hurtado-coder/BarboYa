package com.barboya.businesses;

import com.barboya.audit.AuditAction;
import com.barboya.audit.AuditService;
import com.barboya.common.ClientInfo;
import com.barboya.security.AuthUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/** El equipo ajusta los recargos; cada cambio queda en la auditoria. */
@RestController
@RequestMapping("/api/v1/admin/pricing")
@PreAuthorize("hasAnyRole('ADMIN','SUPERADMIN')")
public class AdminPricingController {

    public record Rules(
            int nightPercent, int nightFrom, int nightTo, int demandPercent, int demandMinWaiting,
            int weatherPercent, Instant weatherUntil, int maxTotalPercent) {

        static Rules from(DeliverySurcharges s) {
            return new Rules(s.getNightPercent(), s.getNightFrom(), s.getNightTo(), s.getDemandPercent(),
                    s.getDemandMinWaiting(), s.getWeatherPercent(), s.getWeatherUntil(),
                    DeliverySurcharges.MAX_TOTAL_PERCENT);
        }
    }

    /** {@code weatherHours} en cero apaga el recargo por clima. */
    public record Change(
            @NotNull @Min(0) @Max(50) Integer nightPercent,
            @NotNull @Min(0) @Max(23) Integer nightFrom,
            @NotNull @Min(0) @Max(23) Integer nightTo,
            @NotNull @Min(0) @Max(50) Integer demandPercent,
            @NotNull @Min(1) @Max(100) Integer demandMinWaiting,
            @NotNull @Min(0) @Max(50) Integer weatherPercent,
            @NotNull @Min(0) @Max(12) Integer weatherHours) {
    }

    private final DeliverySurchargesRepository surcharges;
    private final AuditService audit;
    private final Clock clock;

    public AdminPricingController(DeliverySurchargesRepository surcharges, AuditService audit, Clock clock) {
        this.surcharges = surcharges;
        this.audit = audit;
        this.clock = clock;
    }

    @GetMapping
    public Rules rules() {
        return Rules.from(surcharges.findById(DeliverySurcharges.ID).orElseThrow());
    }

    @PutMapping
    @Transactional
    public Rules change(@AuthenticationPrincipal AuthUser actor, @Valid @RequestBody Change body,
                        HttpServletRequest request) {
        DeliverySurcharges current = surcharges.findById(DeliverySurcharges.ID).orElseThrow();
        Instant now = clock.instant();
        Instant until = body.weatherHours() > 0 && body.weatherPercent() > 0
                ? now.plus(Duration.ofHours(body.weatherHours())) : null;
        current.change(body.nightPercent(), body.nightFrom(), body.nightTo(), body.demandPercent(),
                body.demandMinWaiting(), body.weatherPercent(), until, now);
        audit.record(AuditAction.PRICING_CHANGED, actor.id(), null,
                "noche " + body.nightPercent() + "% " + body.nightFrom() + "-" + body.nightTo() + "h; demanda "
                        + body.demandPercent() + "% desde " + body.demandMinWaiting() + "; clima "
                        + body.weatherPercent() + "% por " + body.weatherHours() + "h", ClientInfo.from(request));
        return Rules.from(surcharges.saveAndFlush(current));
    }
}
