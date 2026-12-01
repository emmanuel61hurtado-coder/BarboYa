package com.barboya.auth;

import com.barboya.auth.MfaService.Setup;
import com.barboya.auth.MfaService.Status;
import com.barboya.common.ClientInfo;
import com.barboya.security.AuthUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class MfaController {

    public record PasswordRequest(@NotBlank @Size(max = 128) String password) {

        @Override
        public String toString() {
            return "PasswordRequest[]";
        }
    }

    public record MfaCodeRequest(@NotBlank @Size(max = 40) String code) {

        @Override
        public String toString() {
            return "MfaCodeRequest[]";
        }
    }

    public record ResetMfaRequest(@NotBlank @Size(min = 5, max = 300) String reason) {
    }

    public record RecoveryCodes(List<String> codes) {

        @Override
        public String toString() {
            return "RecoveryCodes[]";
        }
    }

    private final MfaService mfa;
    private final AuthService auth;

    public MfaController(MfaService mfa, AuthService auth) {
        this.mfa = mfa;
        this.auth = auth;
    }

    @GetMapping("/auth/mfa")
    public Status status(@AuthenticationPrincipal AuthUser user) {
        return mfa.status(user.id());
    }

    @PostMapping("/auth/mfa/setup")
    public ResponseEntity<Setup> setup(@AuthenticationPrincipal AuthUser user,
                                       @Valid @RequestBody PasswordRequest body) {
        // Una sesion abierta no basta para cambiar como se protege la cuenta
        auth.confirmPassword(user.id(), body.password());
        return secret(mfa.setup(user.id()));
    }

    @PostMapping("/auth/mfa/enable")
    public ResponseEntity<RecoveryCodes> enable(@AuthenticationPrincipal AuthUser user,
                                                @Valid @RequestBody MfaCodeRequest body, HttpServletRequest request) {
        return secret(new RecoveryCodes(
                mfa.enable(user.id(), user.sessionId(), body.code(), ClientInfo.from(request))));
    }

    @PostMapping("/auth/mfa/recovery-codes")
    public ResponseEntity<RecoveryCodes> regenerate(@AuthenticationPrincipal AuthUser user,
                                                    @Valid @RequestBody MfaCodeRequest body,
                                                    HttpServletRequest request) {
        return secret(new RecoveryCodes(mfa.regenerate(user.id(), body.code(), ClientInfo.from(request))));
    }

    @PostMapping("/auth/mfa/disable")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void disable(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody MfaCodeRequest body,
                        HttpServletRequest request) {
        mfa.disable(user.id(), body.code(), ClientInfo.from(request));
    }

    @PostMapping("/admin/users/{id}/mfa/reset")
    @PreAuthorize("hasRole('SUPERADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void reset(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                      @Valid @RequestBody ResetMfaRequest body, HttpServletRequest request) {
        mfa.reset(actor.id(), id, body.reason().trim(), ClientInfo.from(request));
    }

    private static <T> ResponseEntity<T> secret(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
