package com.barboya.auth;

import com.barboya.config.AppProperties;
import com.barboya.users.User;
import org.springframework.stereotype.Component;

import java.time.Instant;

/** Un solo contador para contrasenas y codigos fallidos: al llegar al limite se bloquea. */
@Component
class LoginGuard {

    private final AppProperties.Security settings;

    LoginGuard(AppProperties properties) {
        this.settings = properties.security();
    }

    /** @return si este fallo bloqueo la cuenta */
    boolean fail(User user, Instant now) {
        user.setFailedLogins(user.getFailedLogins() + 1);
        if (user.getFailedLogins() < settings.maxFailedLogins()) {
            return false;
        }
        user.setFailedLogins(0);
        user.setLockedUntil(now.plus(settings.lockDuration()));
        return true;
    }
}
