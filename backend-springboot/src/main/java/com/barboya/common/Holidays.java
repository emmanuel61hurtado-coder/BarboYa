package com.barboya.common;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Month;
import java.time.temporal.TemporalAdjusters;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Festivos de Colombia: fechas fijas, las que se trasladan al lunes (Ley 51 de
 * 1983) y las que dependen de la Pascua. Desde 2026 se suma el de la Virgen de
 * Chiquinquira (Ley 2578 de 2026), tambien trasladable.
 */
public final class Holidays {

    private static final Map<Integer, Set<LocalDate>> CACHE = new ConcurrentHashMap<>();

    private Holidays() {
    }

    public static boolean isHoliday(LocalDate date) {
        return of(date.getYear()).contains(date);
    }

    public static Set<LocalDate> of(int year) {
        return CACHE.computeIfAbsent(year, Holidays::calculate);
    }

    private static Set<LocalDate> calculate(int year) {
        Set<LocalDate> days = new HashSet<>();
        // Se celebran el dia que caigan
        for (LocalDate fixed : new LocalDate[]{
                LocalDate.of(year, Month.JANUARY, 1), LocalDate.of(year, Month.MAY, 1),
                LocalDate.of(year, Month.JULY, 20), LocalDate.of(year, Month.AUGUST, 7),
                LocalDate.of(year, Month.DECEMBER, 8), LocalDate.of(year, Month.DECEMBER, 25)}) {
            days.add(fixed);
        }
        // Pasan al lunes siguiente
        for (LocalDate moved : new LocalDate[]{
                LocalDate.of(year, Month.JANUARY, 6), LocalDate.of(year, Month.MARCH, 19),
                LocalDate.of(year, Month.JUNE, 29), LocalDate.of(year, Month.AUGUST, 15),
                LocalDate.of(year, Month.OCTOBER, 12), LocalDate.of(year, Month.NOVEMBER, 1),
                LocalDate.of(year, Month.NOVEMBER, 11)}) {
            days.add(monday(moved));
        }
        if (year >= 2026) {
            days.add(monday(LocalDate.of(year, Month.JULY, 9)));
        }
        LocalDate easter = easter(year);
        days.add(easter.minusDays(3));
        days.add(easter.minusDays(2));
        // Ascension, Corpus Christi y Sagrado Corazon, ya en lunes
        days.add(easter.plusDays(43));
        days.add(easter.plusDays(64));
        days.add(easter.plusDays(71));
        return Set.copyOf(days);
    }

    private static LocalDate monday(LocalDate date) {
        return date.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));
    }

    /** Domingo de Pascua, algoritmo gregoriano anonimo. */
    static LocalDate easter(int year) {
        int a = year % 19;
        int b = year / 100;
        int c = year % 100;
        int d = b / 4;
        int e = b % 4;
        int f = (b + 8) / 25;
        int g = (b - f + 1) / 3;
        int h = (19 * a + b - d - g + 15) % 30;
        int i = c / 4;
        int k = c % 4;
        int l = (32 + 2 * e + 2 * i - h - k) % 7;
        int m = (a + 11 * h + 22 * l) / 451;
        int month = (h + l - 7 * m + 114) / 31;
        int day = (h + l - 7 * m + 114) % 31 + 1;
        return LocalDate.of(year, month, day);
    }
}
