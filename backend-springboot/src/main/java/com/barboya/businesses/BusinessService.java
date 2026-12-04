package com.barboya.businesses;

import com.barboya.common.Geo;
import com.barboya.businesses.BusinessDtos.BusinessRequest;
import com.barboya.businesses.BusinessDtos.BusinessResponse;
import com.barboya.businesses.BusinessDtos.MenuItem;
import com.barboya.businesses.BusinessDtos.PageResponse;
import com.barboya.businesses.BusinessDtos.ProductRequest;
import com.barboya.businesses.BusinessDtos.ProductResponse;
import com.barboya.businesses.BusinessDtos.Store;
import com.barboya.businesses.BusinessDtos.StoreSummary;
import com.barboya.common.ApiException;
import com.barboya.common.Contacts;
import com.barboya.config.FeatureProperties;
import com.barboya.finance.LedgerService;
import com.barboya.products.Product;
import com.barboya.products.ProductRepository;
import com.barboya.users.UserRepository;
import com.barboya.users.UserStatus;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.stream.Collectors;
import java.util.function.Function;
import java.util.Map;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@Transactional
public class BusinessService {


    private final BusinessRepository businesses;
    private final ProductRepository products;
    private final UserRepository users;
    private final LedgerService ledger;
    private final Clock clock;
    private final FeatureProperties features;

    public BusinessService(BusinessRepository businesses, ProductRepository products, UserRepository users,
                           LedgerService ledger, Clock clock, FeatureProperties features) {
        this.features = features;
        this.ledger = ledger;
        this.businesses = businesses;
        this.products = products;
        this.users = users;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public BusinessResponse owned(UUID ownerId) {
        return BusinessResponse.from(requireOwned(ownerId));
    }

    /** Se puede completar mientras la cuenta esta en revision. */
    public BusinessResponse save(UUID ownerId, BusinessRequest request) {
        if (request.category() == Business.Category.PHARMACY && !features.pharmacy()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CATEGORY_UNAVAILABLE",
                    "La venta de medicamentos no esta disponible en la plataforma");
        }
        boolean couriers = Boolean.TRUE.equals(request.courierDeliveryEnabled());
        if (!request.pickupEnabled() && !request.deliveryEnabled() && !couriers) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NO_FULFILLMENT",
                    "Activa al menos una forma de entrega");
        }
        boolean located = request.latitude() != null && request.longitude() != null;
        if (couriers && !located) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "LOCATION_REQUIRED",
                    "Marca la ubicacion del comercio para usar domiciliarios");
        }
        String phone = Contacts.phone(request.phone());
        if (!phone.matches("^\\+\\d{10,15}$")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PHONE",
                    "Escribe el telefono con sus 10 digitos");
        }
        Business business = businesses.findByOwnerId(ownerId)
                .orElseGet(() -> Business.create(ownerId, clock.instant()));
        business.setName(request.name().trim());
        business.setLegalName(blankToNull(request.legalName()));
        business.setNit(blankToNull(request.nit()));
        business.setCategory(request.category());
        business.setDescription(blankToNull(request.description()));
        business.setAddress(request.address().trim());
        business.setPhone(phone);
        business.setNotificationAddress(request.notificationAddress().trim());
        business.setContactEmail(Contacts.email(request.contactEmail()));
        business.setMaxDeliveryMinutes(request.maxDeliveryMinutes());
        business.setScheduledOrders(Boolean.TRUE.equals(request.scheduledOrders()));
        business.setClosedOnHolidays(Boolean.TRUE.equals(request.closedOnHolidays()));
        business.setPickupEnabled(request.pickupEnabled());
        business.setDeliveryEnabled(request.deliveryEnabled());
        business.setDeliveryFeeCop(request.deliveryEnabled() ? request.deliveryFeeCop() : 0);
        business.setCourierDeliveryEnabled(couriers);
        business.setLatitude(located ? request.latitude() : null);
        business.setLongitude(located ? request.longitude() : null);
        business.setUpdatedAt(clock.instant());
        return BusinessResponse.from(businesses.saveAndFlush(business));
    }

    @Transactional(readOnly = true)
    public Business approved(UUID businessId) {
        return businesses.findById(businessId)
                .filter(b -> isApproved(b.getOwnerId()))
                .orElseThrow(BusinessService::notFound);
    }

    public BusinessResponse setAccepting(UUID ownerId, boolean accepting) {
        if (accepting) {
            requireActiveAccount(ownerId);
            if (ledger.isOverLimit(ownerId)) {
                throw new ApiException(HttpStatus.FORBIDDEN, "DEBT_LIMIT",
                        "Superaste el tope de comisiones pendientes. Ponte al dia para recibir pedidos");
            }
        }
        Business business = requireOwned(ownerId);
        if (accepting && !business.isReadyToSell()) {
            throw new ApiException(HttpStatus.CONFLICT, "IDENTIFICATION_REQUIRED",
                    "Completa nombre o razon social, documento, direccion de notificaciones, correo y plazo de entrega");
        }
        business.setAcceptingOrders(accepting);
        business.setUpdatedAt(clock.instant());
        return BusinessResponse.from(businesses.saveAndFlush(business));
    }

    public BusinessResponse setHours(UUID ownerId, List<OpeningHours> week) {
        Business business = requireOwned(ownerId);
        business.replaceHours(week);
        business.setUpdatedAt(clock.instant());
        return BusinessResponse.from(businesses.saveAndFlush(business));
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> ownedProducts(UUID ownerId) {
        return products.findByBusinessIdAndArchivedFalseOrderByCategoryAscNameAsc(requireOwned(ownerId).getId())
                .stream().map(ProductResponse::from).toList();
    }

    public ProductResponse addProduct(UUID ownerId, ProductRequest request) {
        Product product = Product.create(requireOwned(ownerId).getId(), clock.instant());
        apply(product, request);
        return ProductResponse.from(products.saveAndFlush(product));
    }

    public ProductResponse updateProduct(UUID ownerId, UUID productId, ProductRequest request) {
        Product product = requireProduct(ownerId, productId);
        apply(product, request);
        return ProductResponse.from(products.saveAndFlush(product));
    }


    @Transactional(readOnly = true)
    public PageResponse<StoreSummary> search(String text, Business.Category category, Integer maxPriceCop,
                                             StoreSort sort, Geo.Point from, int page, int size) {
        if (sort == StoreSort.NEAREST && from == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "LOCATION_REQUIRED",
                    "Para ordenar por cercania necesitamos tu ubicacion");
        }
        String term = text == null ? "" : text.trim().toLowerCase(Locale.ROOT);
        // Los comodines escritos por el usuario se buscan como texto normal
        String pattern = "%" + term.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        var result = businesses.search(pattern, category == null ? null : category.name(), maxPriceCop,
                sort.name(), from == null ? 0 : from.latitude(), from == null ? 0 : from.longitude(),
                from == null ? 1 : Math.cos(Math.toRadians(from.latitude())),
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 50)));
        Map<UUID, Business> found = businesses
                .findAllById(result.map(BusinessRepository.Match::getId).getContent()).stream()
                .collect(Collectors.toMap(Business::getId, Function.identity()));
        // Con la deuda por encima del tope se muestra cerrado
        var blocked = ledger.overLimit(found.values().stream().map(Business::getOwnerId).toList());
        Instant now = clock.instant();
        return new PageResponse<>(
                result.map(match -> {
                    Business b = found.get(match.getId());
                    Double distance = from == null || b.getLatitude() == null ? null : Geo.round(
                            Geo.distanceKm(from, new Geo.Point(b.getLatitude(), b.getLongitude())));
                    return summary(b, now, !blocked.contains(b.getOwnerId()))
                            .found(distance, match.getFromPrice());
                }).getContent(),
                result.getNumber(), result.getSize(), result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public Store store(UUID businessId) {
        Business business = businesses.findById(businessId)
                .filter(b -> isApproved(b.getOwnerId()))
                .orElseThrow(BusinessService::notFound);
        List<MenuItem> menu = products.findByBusinessIdAndArchivedFalseOrderByCategoryAscNameAsc(businessId)
                .stream().filter(Product::isAvailable).map(MenuItem::from).toList();
        boolean open = business.isAcceptingOrders() && business.isOpenAt(clock.instant())
                && !ledger.isOverLimit(business.getOwnerId());
        return new Store(summary(business, clock.instant(), !ledger.isOverLimit(business.getOwnerId())),
                business.schedule(), business.isClosedOnHolidays(), menu,
                BusinessDtos.Seller.from(business), business.getMaxDeliveryMinutes());
    }

    private static StoreSummary summary(Business b, Instant now, boolean inGoodStanding) {
        boolean accepting = b.isAcceptingOrders() && inGoodStanding;
        return StoreSummary.from(b, accepting && b.isOpenAt(now), accepting && b.isScheduledOrders());
    }

    public Business requireOwned(UUID ownerId) {
        return businesses.findByOwnerId(ownerId).orElseThrow(BusinessService::notFound);
    }

    public boolean isApproved(UUID ownerId) {
        return users.findById(ownerId).filter(u -> u.getStatus() == UserStatus.ACTIVE).isPresent();
    }

    /** Al eliminar la cuenta: sus datos se conservan como prueba de las ventas, pero deja de vender. */
    public void closeFor(UUID ownerId) {
        businesses.findByOwnerId(ownerId).ifPresent(business -> {
            business.setAcceptingOrders(false);
            business.setUpdatedAt(clock.instant());
        });
    }

    public void requireActiveAccount(UUID ownerId) {
        if (!isApproved(ownerId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_NOT_APPROVED",
                    "Tu cuenta debe estar aprobada para operar");
        }
    }

    Product requireProduct(UUID ownerId, UUID productId) {
        return products.lockOwned(productId, requireOwned(ownerId).getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND",
                        "Producto no encontrado"));
    }

    private void apply(Product product, ProductRequest request) {
        product.setName(request.name().trim());
        product.setDescription(blankToNull(request.description()));
        product.setCategory(request.category().trim());
        product.setPriceCop(request.priceCop());
        product.setStock(request.stock());
        product.setAvailable(request.available());
        product.setUpdatedAt(clock.instant());
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** Estatuto del Consumidor (Ley 1480 de 2011), articulo 33. */
    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "BUSINESS_NOT_FOUND", "Comercio no encontrado");
    }
}
