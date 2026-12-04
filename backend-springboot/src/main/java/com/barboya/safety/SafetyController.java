package com.barboya.safety;

import com.barboya.common.ClientInfo;
import com.barboya.safety.SafetyDtos.Attend;
import com.barboya.safety.SafetyDtos.Contact;
import com.barboya.safety.SafetyDtos.Current;
import com.barboya.safety.SafetyDtos.MyAlert;
import com.barboya.safety.SafetyDtos.NewContact;
import com.barboya.safety.SafetyDtos.Numbers;
import com.barboya.safety.SafetyDtos.Position;
import com.barboya.safety.SafetyDtos.Shared;
import com.barboya.safety.SafetyDtos.StaffAlert;
import com.barboya.security.AuthUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class SafetyController {

    /** El enlace llega en un encabezado: asi no queda en los registros de acceso. */
    static final String TOKEN_HEADER = "X-Sos-Token";

    private final SafetyService safety;

    public SafetyController(SafetyService safety) {
        this.safety = safety;
    }

    @GetMapping("/safety/numbers")
    public Numbers numbers() {
        return safety.numbers();
    }

    @GetMapping("/safety/contacts")
    public List<Contact> contacts(@AuthenticationPrincipal AuthUser user) {
        return safety.contacts(user.id());
    }

    @PostMapping("/safety/contacts")
    @ResponseStatus(HttpStatus.CREATED)
    public Contact addContact(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody NewContact body) {
        return safety.addContact(user.id(), body);
    }

    @DeleteMapping("/safety/contacts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeContact(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        safety.removeContact(user.id(), id);
    }

    @GetMapping("/safety/alert")
    public ResponseEntity<Current> current(@AuthenticationPrincipal AuthUser user) {
        return fresh(safety.current(user.id()));
    }

    /** El cuerpo es opcional: una emergencia no espera al GPS. */
    @PostMapping("/safety/alert")
    public ResponseEntity<MyAlert> start(@AuthenticationPrincipal AuthUser user,
                                         @Valid @RequestBody(required = false) Position position,
                                         HttpServletRequest request) {
        return fresh(safety.start(user.id(), position, ClientInfo.from(request)));
    }

    @PutMapping("/safety/alert/location")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void locate(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody Position position) {
        safety.locate(user.id(), position);
    }

    @PostMapping("/safety/alert/end")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void end(@AuthenticationPrincipal AuthUser user, HttpServletRequest request) {
        safety.imSafe(user.id(), ClientInfo.from(request));
    }

    @GetMapping("/sos/shared")
    public ResponseEntity<Shared> shared(@RequestHeader(name = TOKEN_HEADER, required = false) String token) {
        return fresh(safety.shared(token));
    }

    @PostMapping("/sos/shared/acknowledge")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void acknowledge(@RequestHeader(name = TOKEN_HEADER, required = false) String token) {
        safety.acknowledge(token);
    }

    @PostMapping("/sos/shared/attended")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void attended(@RequestHeader(name = TOKEN_HEADER, required = false) String token,
                         HttpServletRequest request) {
        safety.attendedByContact(token, ClientInfo.from(request));
    }

    @GetMapping("/admin/sos/count")
    @PreAuthorize("hasAnyRole('ADMIN','SUPERADMIN')")
    public Map<String, Long> count() {
        return Map.of("active", safety.activeCount());
    }

    @GetMapping("/admin/sos")
    @PreAuthorize("hasAnyRole('ADMIN','SUPERADMIN')")
    public ResponseEntity<List<StaffAlert>> active(@AuthenticationPrincipal AuthUser actor,
                                                   HttpServletRequest request) {
        return fresh(safety.activeForStaff(actor.id(), ClientInfo.from(request)));
    }

    @PostMapping("/admin/sos/{id}/attend")
    @PreAuthorize("hasAnyRole('ADMIN','SUPERADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void attend(@AuthenticationPrincipal AuthUser actor, @PathVariable UUID id,
                       @Valid @RequestBody Attend body, HttpServletRequest request) {
        safety.attendedByStaff(actor.id(), id, body.note(), ClientInfo.from(request));
    }

    private static <T> ResponseEntity<T> fresh(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
