package com.barboya.settlements;

import com.barboya.security.AuthUser;
import com.barboya.settlements.SettlementService.View;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/settlements")
@PreAuthorize("hasAnyRole('RESTAURANT','STORE','COURIER')")
public class SettlementController {

    public record Payment(@NotNull Settlement.Method method, @Size(max = 80) String reference) {
    }

    public record Dispute(@NotBlank @Size(min = 10, max = 300) String note) {
    }

    private final SettlementService settlements;

    public SettlementController(SettlementService settlements) {
        this.settlements = settlements;
    }

    @GetMapping
    public List<View> mine(@AuthenticationPrincipal AuthUser user) {
        return settlements.mine(user.id());
    }

    @PostMapping("/{id}/pay")
    @PreAuthorize("hasAnyRole('RESTAURANT','STORE')")
    public View pay(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                    @Valid @RequestBody Payment body) {
        return settlements.pay(user.id(), id, body.method(), body.reference());
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize("hasRole('COURIER')")
    public View confirm(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return settlements.confirm(user.id(), id);
    }

    @PostMapping("/{id}/dispute")
    @PreAuthorize("hasRole('COURIER')")
    public View dispute(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                        @Valid @RequestBody Dispute body) {
        return settlements.dispute(user.id(), id, body.note());
    }
}
