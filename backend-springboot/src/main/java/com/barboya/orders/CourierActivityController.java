package com.barboya.orders;

import com.barboya.orders.CourierActivityService.MonthReport;
import com.barboya.orders.CourierActivityService.QuarterReport;
import com.barboya.orders.CourierActivityService.Rules;
import com.barboya.security.AuthUser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;

@RestController
public class CourierActivityController {

    private final CourierActivityService service;

    public CourierActivityController(CourierActivityService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/courier/rules")
    @PreAuthorize("hasRole('COURIER')")
    public Rules rules() {
        return service.rules();
    }

    @GetMapping("/api/v1/courier/service-report")
    @PreAuthorize("hasRole('COURIER')")
    public MonthReport month(@AuthenticationPrincipal AuthUser user,
                             @RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return service.month(user.id(), month);
    }

    @GetMapping("/api/v1/admin/couriers/activity")
    @PreAuthorize("hasAnyRole('ADMIN','SUPERADMIN')")
    public QuarterReport quarter(@RequestParam int year, @RequestParam int quarter) {
        return service.quarter(year, quarter);
    }
}
