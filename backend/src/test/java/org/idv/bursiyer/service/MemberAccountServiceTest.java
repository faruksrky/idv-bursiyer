package org.idv.bursiyer.service;

import org.idv.bursiyer.domain.MemberTransactionType;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MemberAccountServiceTest {

    @Test
    void periodsBetweenIncludesBothEnds() {
        List<YearMonth> periods = MemberAccountService.periodsBetween(YearMonth.of(2026, 11), YearMonth.of(2027, 2));
        assertEquals(List.of(
                YearMonth.of(2026, 11), YearMonth.of(2026, 12), YearMonth.of(2027, 1), YearMonth.of(2027, 2)
        ), periods);
    }

    @Test
    void periodsBetweenIsEmptyWhenStartIsLater() {
        assertTrue(MemberAccountService.periodsBetween(YearMonth.of(2027, 3), YearMonth.of(2027, 2)).isEmpty());
    }

    @Test
    void parsesScholarshipMonths() {
        assertEquals(Set.of(10, 11, 12, 1, 2, 3, 4, 5, 6), MemberAccountService.parseMonths("10,11,12,1,2,3,4,5,6"));
        assertEquals(Set.of(1, 12), MemberAccountService.parseMonths(" 1, x, 13, 12 "));
    }

    @Test
    void defaultSeasonHasTenScholarshipMonths() {
        assertEquals(10, MemberAccountService.DEFAULT_SCHOLARSHIP_MONTHS.size());
        assertTrue(MemberAccountService.DEFAULT_SCHOLARSHIP_MONTHS.contains(7));
    }

    @Test
    void annualTotalsMultiplyScholarshipByTenAndDuesByTwelve() {
        assertEquals(new BigDecimal("60000.00"),
                MemberAccountService.annualScholarshipGross(2, new BigDecimal("3000")));
        assertEquals(new BigDecimal("12000.00"),
                MemberAccountService.annualDuesGross(new BigDecimal("1000")));
        assertEquals(0, new BigDecimal("72000.00").compareTo(
                MemberAccountService.annualScholarshipGross(2, new BigDecimal("3000"))
                        .add(MemberAccountService.annualDuesGross(new BigDecimal("1000")))));
    }

    @Test
    void parsesAccrualStart() {
        assertEquals(YearMonth.of(2026, 10), MemberAccountService.parsePeriod("2026-10"));
        assertThrows(ResponseStatusException.class, () -> MemberAccountService.parsePeriod("10/2026"));
    }

    @Test
    void collectionKindSelectsWhichBalanceDrops() {
        assertEquals(MemberTransactionType.BURS_TAHSILAT, MemberAccountService.collectionType("burs"));
        assertEquals(MemberTransactionType.AIDAT_TAHSILAT, MemberAccountService.collectionType("AIDAT"));
        assertThrows(ResponseStatusException.class, () -> MemberAccountService.collectionType(null));
        assertThrows(ResponseStatusException.class, () -> MemberAccountService.collectionType("diger"));
    }

    @Test
    void formatsPeriodInTurkish() {
        assertEquals("Ekim 2026", MemberAccountService.formatPeriod(YearMonth.of(2026, 10)));
    }
}
