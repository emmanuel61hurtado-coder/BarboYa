package com.barboya.businesses;

import com.barboya.products.Product;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public final class BusinessDtos {

    private BusinessDtos() {
    }

    public record BusinessRequest(
            @NotBlank @Size(min = 2, max = 120) String name,
            @NotBlank @Size(min = 3, max = 160) String legalName,
            @NotBlank @Pattern(regexp = "^[0-9.]{6,15}(-[0-9])?$", message = "Cedula o NIT no valido") String nit,
            @NotNull Business.Category category,
            @Size(max = 500) String description,
            @NotBlank @Size(min = 5, max = 200) String address,
            @NotBlank @Pattern(regexp = "^\\+?[0-9 ()-]{7,16}$", message = "Telefono no valido") String phone,
            @NotNull Boolean pickupEnabled,
            @NotNull Boolean deliveryEnabled,
            @NotNull @Min(0) @Max(100000) Integer deliveryFeeCop,
            Boolean courierDeliveryEnabled,
            @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @DecimalMin("-180") @DecimalMax("180") Double longitude,
            @NotBlank @Size(min = 5, max = 200) String notificationAddress,
            @NotBlank @Email @Size(max = 254) String contactEmail,
            @NotNull @Min(10) @Max(43200) Integer maxDeliveryMinutes,
            Boolean scheduledOrders,
            Boolean closedOnHolidays) {
    }

    public record AcceptingRequest(@NotNull Boolean accepting) {
    }

    /** Reemplaza todo el horario; una lista vacia lo quita. */
    public record HoursRequest(@NotNull @Size(max = 14) List<@NotNull @Valid OpeningHours> hours) {
    }

    public record ProductRequest(
            @NotBlank @Size(min = 2, max = 120) String name,
            @Size(max = 500) String description,
            @NotBlank @Size(max = 60) String category,
            @NotNull @Min(100) @Max(10000000) Integer priceCop,
            @Min(0) @Max(100000) Integer stock,
            @NotNull Boolean available) {
    }

    /** Vista del propietario y del administrador: incluye los datos legales. */
    public record BusinessResponse(
            UUID id, String name, String legalName, String nit, Business.Category category, String description,
            String address, String phone, boolean pickupEnabled, boolean deliveryEnabled, int deliveryFeeCop,
            boolean acceptingOrders, boolean courierDeliveryEnabled, Double latitude, Double longitude,
            List<OpeningHours> hours, String notificationAddress, String contactEmail,
            Integer maxDeliveryMinutes, boolean scheduledOrders, boolean closedOnHolidays) {

        static BusinessResponse from(Business b) {
            return new BusinessResponse(b.getId(), b.getName(), b.getLegalName(), b.getNit(), b.getCategory(),
                    b.getDescription(), b.getAddress(), b.getPhone(), b.isPickupEnabled(), b.isDeliveryEnabled(),
                    b.getDeliveryFeeCop(), b.isAcceptingOrders(), b.isCourierDeliveryEnabled(),
                    b.getLatitude(), b.getLongitude(), b.schedule(), b.getNotificationAddress(), b.getContactEmail(),
                    b.getMaxDeliveryMinutes(), b.isScheduledOrders(), b.isClosedOnHolidays());
        }
    }

    public record ProductResponse(
            UUID id, String name, String description, String category, int priceCop, Integer stock,
            boolean available, String photoUrl) {

        static ProductResponse from(Product p) {
            return new ProductResponse(p.getId(), p.getName(), p.getDescription(), p.getCategory(),
                    p.getPriceCop(), p.getStock(), p.isAvailable(), p.photoUrl());
        }
    }

    /** Lo que ve un cliente al explorar. */
    public record StoreSummary(
            UUID id, String name, Business.Category category, String description, String address,
            boolean pickupEnabled, boolean deliveryEnabled, int deliveryFeeCop, boolean open,
            boolean courierDeliveryEnabled, Double latitude, Double longitude, boolean acceptsScheduled,
            /* Solo en las busquedas: distancia en linea recta y precio mas bajo que coincide */
            Double distanceKm, Integer fromPriceCop) {

        StoreSummary found(Double distance, Integer fromPrice) {
            return new StoreSummary(id, name, category, description, address, pickupEnabled, deliveryEnabled,
                    deliveryFeeCop, open, courierDeliveryEnabled, latitude, longitude, acceptsScheduled,
                    distance, fromPrice);
        }

        /**
         * @param open             si recibe pedidos en este momento
         * @param acceptsScheduled si recibe pedidos para mas tarde, aunque ahora este cerrado por horario
         */
        static StoreSummary from(Business b, boolean open, boolean acceptsScheduled) {
            return new StoreSummary(b.getId(), b.getName(), b.getCategory(), b.getDescription(), b.getAddress(),
                    b.isPickupEnabled(), b.isDeliveryEnabled(), b.getDeliveryFeeCop(),
                    open, b.isCourierDeliveryEnabled(), b.getLatitude(), b.getLongitude(), acceptsScheduled,
                    null, null);
        }
    }

    /** Del inventario solo se publica si hay existencias, no cuantas. */
    public record MenuItem(
            UUID id, String name, String description, String category, int priceCop, boolean soldOut,
            String photoUrl) {

        static MenuItem from(Product p) {
            return new MenuItem(p.getId(), p.getName(), p.getDescription(), p.getCategory(), p.getPriceCop(),
                    !p.canSell(1), p.photoUrl());
        }
    }

    /** Quien vende: la ley obliga a mostrarlo al comprador. */
    public record Seller(
            String legalName, String identification, String notificationAddress, String phone, String email) {

        static Seller from(Business b) {
            return b.isIdentified() ? new Seller(b.getLegalName(), b.getNit(), b.getNotificationAddress(),
                    b.getPhone(), b.getContactEmail()) : null;
        }
    }

    public record Store(
            StoreSummary business, List<OpeningHours> hours, boolean closedOnHolidays, List<MenuItem> products,
            Seller seller,
            Integer maxDeliveryMinutes) {
    }

    public record PageResponse<T>(List<T> items, int page, int size, long total) {
    }
}
