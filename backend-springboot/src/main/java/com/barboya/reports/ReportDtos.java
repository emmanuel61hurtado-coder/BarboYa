package com.barboya.reports;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class ReportDtos {

    private ReportDtos() {
    }

    public record Day(LocalDate date, int orders, long salesCop) {
    }

    public record ProductSales(String name, long quantity, long salesCop) {
    }

    /**
     * Ventas de un comercio. {@code netCop}: productos mas domicilios propios, menos
     * la comision y lo devuelto a clientes, mas la comision abonada por esas
     * devoluciones. Estas cuentan el dia en que el cliente confirmo el reintegro.
     */
    public record ShopReport(
            LocalDate from, LocalDate to, int delivered, long productsCop, long ownDeliveryCop, long commissionCop,
            long returnsCop, long returnCreditCop, long netCop, int rejected, int cancelled, int failed,
            List<Day> days, List<ProductSales> topProducts) {
    }

    public record PlatformReport(
            LocalDate from, LocalDate to, int delivered, long salesCop, long commissionCop, int shopsWithSales,
            int couriersWithService, long newAccounts, Map<String, Integer> ordersByStatus, long openTickets,
            long overdueTickets, long returnsCop, List<Day> days) {
    }
}
