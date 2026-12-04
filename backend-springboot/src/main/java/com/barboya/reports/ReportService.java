package com.barboya.reports;

import com.barboya.businesses.BusinessService;
import com.barboya.common.ApiException;
import com.barboya.common.Colombia;
import com.barboya.finance.LedgerService;
import com.barboya.returns.ReturnTotals;
import com.barboya.orders.CustomerOrder;
import com.barboya.orders.OrderItem;
import com.barboya.orders.OrderItemRepository;
import com.barboya.orders.OrderRepository;
import com.barboya.orders.OrderStatus;
import com.barboya.orders.ServicePeriod;
import com.barboya.orders.ServicePeriodRepository;
import com.barboya.reports.ReportDtos.Day;
import com.barboya.reports.ReportDtos.PlatformReport;
import com.barboya.reports.ReportDtos.ProductSales;
import com.barboya.reports.ReportDtos.ShopReport;
import com.barboya.support.Ticket;
import com.barboya.support.TicketRepository;
import com.barboya.users.Role;
import com.barboya.users.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.ToLongFunction;
import java.util.stream.Collectors;

/** Cifras calculadas desde los pedidos. Las ventas cuentan el dia en que se entregaron. */
@Service
@Transactional(readOnly = true)
public class ReportService {

    private static final int MAX_DAYS = 92;

    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final ServicePeriodRepository services;
    private final BusinessService businesses;
    private final UserRepository users;
    private final TicketRepository tickets;
    private final Clock clock;
    private final ReturnTotals returns;
    private final LedgerService ledger;

    public ReportService(OrderRepository orders, OrderItemRepository items, ServicePeriodRepository services,
                         BusinessService businesses, UserRepository users, TicketRepository tickets, Clock clock,
                         ReturnTotals returns, LedgerService ledger) {
        this.returns = returns;
        this.ledger = ledger;
        this.orders = orders;
        this.items = items;
        this.services = services;
        this.businesses = businesses;
        this.users = users;
        this.tickets = tickets;
        this.clock = clock;
    }

    public ShopReport shop(UUID ownerId, LocalDate from, LocalDate to) {
        requireRange(from, to);
        UUID businessId = businesses.requireOwned(ownerId).getId();
        List<CustomerOrder> delivered = orders.findByBusinessIdAndStatusAndDeliveredAtGreaterThanEqualAndDeliveredAtLessThan(
                businessId, OrderStatus.DELIVERED, startOf(from), startOf(to.plusDays(1)));
        Map<OrderStatus, Long> created = orders
                .findByBusinessIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
                        businessId, startOf(from), startOf(to.plusDays(1)))
                .stream().collect(Collectors.groupingBy(CustomerOrder::getStatus, Collectors.counting()));
        // El domicilio solo es del comercio cuando lo lleva su propio personal
        ToLongFunction<CustomerOrder> ownFee = o -> o.getFulfillment() == CustomerOrder.Fulfillment.DELIVERY
                ? o.getDeliveryFeeCop() : 0;
        long products = delivered.stream().mapToLong(CustomerOrder::getSubtotalCop).sum();
        long own = delivered.stream().mapToLong(ownFee).sum();
        long commission = delivered.stream().mapToLong(CustomerOrder::getMerchantCommissionCop).sum();
        long returned = returns.refundedBy(ownerId, startOf(from), startOf(to.plusDays(1)));
        long credit = ledger.returnCredits(ownerId, startOf(from), startOf(to.plusDays(1)));
        return new ShopReport(from, to, delivered.size(), products, own, commission, returned, credit,
                products + own - commission - returned + credit,
                count(created, OrderStatus.REJECTED), count(created, OrderStatus.CANCELLED),
                count(created, OrderStatus.FAILED),
                days(from, to, delivered, o -> o.getSubtotalCop() + ownFee.applyAsLong(o)),
                topProducts(delivered));
    }

    public PlatformReport platform(LocalDate from, LocalDate to) {
        requireRange(from, to);
        Instant start = startOf(from);
        Instant end = startOf(to.plusDays(1));
        List<CustomerOrder> delivered = orders.findByStatusAndDeliveredAtGreaterThanEqualAndDeliveredAtLessThan(
                OrderStatus.DELIVERED, start, end);
        Map<OrderStatus, Long> created = orders.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(start, end)
                .stream().collect(Collectors.groupingBy(CustomerOrder::getStatus, Collectors.counting()));
        Map<String, Integer> byStatus = new LinkedHashMap<>();
        Arrays.stream(OrderStatus.values()).forEach(s -> byStatus.put(s.name(), count(created, s)));
        int couriers = (int) services
                .findByStartedAtGreaterThanEqualAndStartedAtLessThanAndEndedAtNotNull(start, end)
                .stream().map(ServicePeriod::getCourierId).distinct().count();
        return new PlatformReport(from, to, delivered.size(),
                delivered.stream().mapToLong(CustomerOrder::getTotalCop).sum(),
                delivered.stream()
                        .mapToLong(o -> (long) o.getMerchantCommissionCop() + o.getCourierCommissionCop()).sum()
                        - ledger.returnCredits(null, start, end),
                (int) delivered.stream().map(CustomerOrder::getBusinessId).distinct().count(),
                couriers,
                users.countByCreatedAtGreaterThanEqualAndCreatedAtLessThanAndRoleNotIn(
                        start, end, List.of(Role.ADMIN, Role.SUPERADMIN)),
                byStatus,
                tickets.countByStatusNot(Ticket.Status.RESOLVED),
                tickets.countByStatusNotAndDueAtBefore(Ticket.Status.RESOLVED, clock.instant()),
                returns.refundedBy(null, start, end),
                days(from, to, delivered, CustomerOrder::getTotalCop));
    }

    /** Incluye los dias sin ventas para que la serie no tenga huecos. */
    private static List<Day> days(LocalDate from, LocalDate to, List<CustomerOrder> delivered,
                                  ToLongFunction<CustomerOrder> amount) {
        Map<LocalDate, List<CustomerOrder>> byDay = delivered.stream().collect(Collectors.groupingBy(
                o -> LocalDate.ofInstant(o.getDeliveredAt(), Colombia.ZONE)));
        return from.datesUntil(to.plusDays(1))
                .map(date -> {
                    List<CustomerOrder> list = byDay.getOrDefault(date, List.of());
                    return new Day(date, list.size(), list.stream().mapToLong(amount).sum());
                })
                .toList();
    }

    private List<ProductSales> topProducts(List<CustomerOrder> delivered) {
        return items.findByOrderIdInOrderByName(delivered.stream().map(CustomerOrder::getId).toList()).stream()
                .collect(Collectors.groupingBy(OrderItem::getProductId))
                .values().stream()
                .map(lines -> new ProductSales(lines.getLast().getName(),
                        lines.stream().mapToLong(OrderItem::getQuantity).sum(),
                        lines.stream().mapToLong(OrderItem::getLineTotalCop).sum()))
                .sorted(Comparator.comparingLong(ProductSales::salesCop).reversed()
                        .thenComparing(ProductSales::name))
                .limit(10)
                .toList();
    }

    private static int count(Map<OrderStatus, Long> totals, OrderStatus status) {
        return totals.getOrDefault(status, 0L).intValue();
    }

    private static void requireRange(LocalDate from, LocalDate to) {
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) >= MAX_DAYS
                || from.getYear() < 2020 || to.getYear() > 2100) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PERIOD",
                    "Elige un periodo de maximo " + MAX_DAYS + " dias");
        }
    }

    private static Instant startOf(LocalDate date) {
        return date.atStartOfDay(Colombia.ZONE).toInstant();
    }
}
