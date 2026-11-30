package com.barboya.reports;

import com.barboya.reports.ReportDtos.PlatformReport;
import com.barboya.reports.ReportDtos.ShopReport;
import com.barboya.security.AuthUser;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
public class ReportController {

    private final ReportService reports;

    public ReportController(ReportService reports) {
        this.reports = reports;
    }

    @GetMapping("/api/v1/merchant/reports")
    @PreAuthorize("hasAnyRole('RESTAURANT','STORE')")
    public ShopReport shop(@AuthenticationPrincipal AuthUser user,
                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reports.shop(user.id(), from, to);
    }

    @GetMapping("/api/v1/admin/reports")
    @PreAuthorize("hasAnyRole('ADMIN','SUPERADMIN')")
    public PlatformReport platform(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                   @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reports.platform(from, to);
    }
}
