package com.barboya.returns;

import com.barboya.returns.ReturnDtos.NewReturn;
import com.barboya.returns.ReturnDtos.Note;
import com.barboya.returns.ReturnDtos.OrderReturns;
import com.barboya.returns.ReturnDtos.Refund;
import com.barboya.returns.ReturnDtos.ReturnPage;
import com.barboya.returns.ReturnDtos.ReturnView;
import com.barboya.security.AuthUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class ReturnController {

    private final ReturnService returns;

    public ReturnController(ReturnService returns) {
        this.returns = returns;
    }

    @GetMapping("/orders/{orderId}/returns")
    public OrderReturns forOrder(@AuthenticationPrincipal AuthUser user, @PathVariable UUID orderId) {
        return returns.forOrder(user.id(), orderId);
    }

    @PostMapping("/orders/{orderId}/returns")
    @ResponseStatus(HttpStatus.CREATED)
    public ReturnView request(@AuthenticationPrincipal AuthUser user, @PathVariable UUID orderId,
                              @Valid @RequestBody NewReturn body) {
        return returns.request(user.id(), orderId, body);
    }

    @PostMapping("/returns/{id}/cancel")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ReturnView cancel(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return returns.cancel(user.id(), id);
    }

    @PostMapping("/returns/{id}/confirm")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ReturnView confirm(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return returns.confirm(user.id(), id);
    }

    @PostMapping("/returns/{id}/dispute")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ReturnView dispute(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                              @Valid @RequestBody Note body) {
        return returns.dispute(user.id(), id, body.note());
    }

    @GetMapping("/merchant/returns")
    public ReturnPage received(@AuthenticationPrincipal AuthUser user,
                               @RequestParam(defaultValue = "true") boolean open,
                               @RequestParam(defaultValue = "0") int page) {
        return returns.received(user.id(), open, page);
    }

    @PostMapping("/merchant/returns/{id}/accept")
    public ReturnView accept(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return returns.accept(user.id(), id);
    }

    @PostMapping("/merchant/returns/{id}/reject")
    public ReturnView reject(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                             @Valid @RequestBody Note body) {
        return returns.reject(user.id(), id, body.note());
    }

    @PostMapping("/merchant/returns/{id}/refund")
    public ReturnView refund(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                             @Valid @RequestBody Refund body) {
        return returns.refund(user.id(), id, body);
    }
}
