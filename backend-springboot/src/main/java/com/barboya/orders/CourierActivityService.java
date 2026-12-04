package com.barboya.orders;

import com.barboya.common.ApiException;
import com.barboya.common.Colombia;
import com.barboya.config.DeliveryProperties;
import com.barboya.config.FinanceProperties;
import com.barboya.users.User;
import com.barboya.users.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Reportes de servicio y las reglas con que la plataforma decide sobre un domiciliario. */
@Service
@Transactional(readOnly = true)
public class CourierActivityService {

    public record Day(LocalDate date, long minutes, int services) {
    }

    /** {@code netEarningsCop}: tarifas menos comisiones de lo entregado en el mes. */
    public record MonthReport(
            String month, long minutes, int services, int delivered, long netEarningsCop, List<Day> days) {
    }

    public record CourierTotal(UUID courierId, String name, long minutes, int services) {
    }

    public record QuarterReport(int year, int quarter, int activeCouriers, List<CourierTotal> couriers) {
    }

    /** Lo que usa el sistema para ofrecer pedidos, calcular pagos y limitar cuentas. */
    public record Rules(
            double pickupRadiusKm, double bicycleMaxKm, long locationMaxAgeSeconds, int baseFeeCop, int perKmCop,
            int commissionBps, int debtLimitCop, int maxCodeAttempts, long priorityDelaySeconds,
            double priorityMinRating, int priorityMinRatings) {
    }

    private final ServicePeriodRepository periods;
    private final OrderRepository orders;
    private final UserRepository users;
    private final DeliveryProperties delivery;
    private final FinanceProperties finance;
    private final OrderLifecycle lifecycle;

    CourierActivityService(ServicePeriodRepository periods, OrderRepository orders, UserRepository users,
                           DeliveryProperties delivery, FinanceProperties finance, OrderLifecycle lifecycle) {
        this.periods = periods;
        this.orders = orders;
        this.users = users;
        this.delivery = delivery;
        this.finance = finance;
        this.lifecycle = lifecycle;
    }

    public Rules rules() {
        return new Rules(delivery.pickupRadiusKm(), delivery.bicycleMaxKm(), delivery.locationMaxAge().toSeconds(),
                delivery.baseFeeCop(), delivery.perKmCop(), finance.courierCommissionBps(), finance.debtLimitCop(),
                lifecycle.maxPinAttempts(), delivery.priorityDelay().toSeconds(), delivery.priorityMinRating(),
                delivery.priorityMinRatings());
    }

    /** Cada servicio cuenta en el dia de Colombia en que empezo. */
    public MonthReport month(UUID courierId, YearMonth month) {
        List<ServicePeriod> list = periods
                .findByCourierIdAndStartedAtGreaterThanEqualAndStartedAtLessThanAndEndedAtNotNull(
                        courierId, startOf(month.atDay(1)), startOf(month.plusMonths(1).atDay(1)));
        Map<LocalDate, List<ServicePeriod>> byDay = list.stream().collect(Collectors.groupingBy(
                p -> LocalDate.ofInstant(p.getStartedAt(), Colombia.ZONE), TreeMap::new, Collectors.toList()));
        List<UUID> delivered = list.stream()
                .filter(p -> p.getOutcome() == ServicePeriod.Outcome.DELIVERED)
                .map(ServicePeriod::getOrderId)
                .toList();
        long net = orders.findAllById(delivered).stream()
                .mapToLong(o -> o.getDeliveryFeeCop() - o.getCourierCommissionCop())
                .sum();
        return new MonthReport(month.toString(), minutes(list), list.size(), delivered.size(), net,
                byDay.entrySet().stream()
                        .map(e -> new Day(e.getKey(), minutes(e.getValue()), e.getValue().size()))
                        .toList());
    }

    /** Base del reporte trimestral de trabajadores activos ante el Ministerio del Trabajo. */
    public QuarterReport quarter(int year, int quarter) {
        if (year < 2020 || year > 2100 || quarter < 1 || quarter > 4) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PERIOD", "Trimestre no valido");
        }
        LocalDate start = LocalDate.of(year, quarter * 3 - 2, 1);
        Map<UUID, List<ServicePeriod>> byCourier = periods
                .findByStartedAtGreaterThanEqualAndStartedAtLessThanAndEndedAtNotNull(
                        startOf(start), startOf(start.plusMonths(3)))
                .stream().collect(Collectors.groupingBy(ServicePeriod::getCourierId));
        Map<UUID, User> people = users.findAllById(byCourier.keySet()).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        List<CourierTotal> totals = byCourier.entrySet().stream()
                .map(e -> new CourierTotal(e.getKey(), people.get(e.getKey()).getFullName(), minutes(e.getValue()),
                        e.getValue().size()))
                .sorted(Comparator.comparing(CourierTotal::name))
                .toList();
        return new QuarterReport(year, quarter, totals.size(), totals);
    }

    /** Se suma el tiempo exacto y se redondea una sola vez. */
    private static long minutes(List<ServicePeriod> list) {
        long seconds = list.stream()
                .mapToLong(p -> Duration.between(p.getStartedAt(), p.getEndedAt()).toSeconds())
                .sum();
        return Math.round(seconds / 60.0);
    }

    private static Instant startOf(LocalDate date) {
        return date.atStartOfDay(Colombia.ZONE).toInstant();
    }
}
