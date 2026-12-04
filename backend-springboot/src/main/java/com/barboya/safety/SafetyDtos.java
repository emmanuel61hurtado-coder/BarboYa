package com.barboya.safety;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class SafetyDtos {

    private SafetyDtos() {
    }

    public record NewContact(
            @NotBlank @Size(min = 2, max = 80) String name,
            @NotBlank @Pattern(regexp = "^\\+?[0-9 ()-]{10,20}$", message = "Celular no valido") String phone,
            @Email @Size(max = 254) String email,
            @NotNull @AssertTrue(message = "Confirma que tu contacto esta de acuerdo") Boolean consent) {

        @Override
        public String toString() {
            return "NewContact[]";
        }
    }

    public record Contact(UUID id, String name, String phone, String email) {

        static Contact from(EmergencyContact c) {
            return new Contact(c.getId(), c.getName(), c.getPhone(), c.getEmail());
        }
    }

    public record Position(
            @NotNull @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @NotNull @DecimalMin("-180") @DecimalMax("180") Double longitude,
            @Min(0) @Max(1_000_000) Integer accuracyM) {

        @Override
        public String toString() {
            return "Position[]";
        }
    }

    public record Location(double latitude, double longitude, Integer accuracyM, Instant at) {

        static Location from(SosAlert a) {
            return a.getLatitude() == null ? null
                    : new Location(a.getLatitude(), a.getLongitude(), a.getAccuracyM(), a.getLocatedAt());
        }
    }

    /** A quien llamar. {@code emergency} es la linea unica nacional. */
    public record Numbers(String emergency, String policeStation, List<String> policePhones) {
    }

    /** La alerta vista por su duena. {@code shareToken} forma el enlace para los contactos. */
    public record MyAlert(
            UUID id, Instant startedAt, Instant locatedAt, Instant acknowledgedAt, String shareToken,
            int emailed) {
    }

    public record Closed(SosAlert.Status status, SosAlert.EndedBy endedBy, Instant endedAt, String note) {
    }

    /** {@code closed}: como termino la ultima alerta, si fue hace poco. */
    public record Current(MyAlert active, Closed closed) {
    }

    /** Lo que ve un contacto con el enlace. La ubicacion solo mientras esta activa. */
    public record Shared(
            String name, String phone, SosAlert.Status status, Instant startedAt, Instant endedAt,
            SosAlert.EndedBy endedBy, boolean acknowledged, Location location, Numbers numbers) {
    }

    public record StaffAlert(
            UUID id, String name, String phone, String role, Instant startedAt, Instant acknowledgedAt,
            Location location, List<Contact> contacts) {
    }

    public record Attend(@NotBlank @Size(min = 10, max = 300) String note) {
    }
}
