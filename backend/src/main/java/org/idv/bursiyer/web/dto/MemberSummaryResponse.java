package org.idv.bursiyer.web.dto;

import java.math.BigDecimal;

public record MemberSummaryResponse(
        Long id,
        String fullName,
        int pledgedScholarships,
        BigDecimal monthlyScholarship,
        BigDecimal monthlyDues,
        String followUpBy,
        String accrualStart,
        boolean active,
        String note,
        BigDecimal totalAccrued,
        BigDecimal totalCollected,
        BigDecimal balance,
        BigDecimal bursBalance,
        BigDecimal aidatBalance,
        /** Bir bursun aylık tutarı (adet ile çarpılmadan). */
        BigDecimal scholarshipUnit,
        /** Kalan yıllık burs: adet × birim tutar × 10 − burs tahsilatları. */
        BigDecimal annualScholarship,
        /** Kalan yıllık aidat: aylık aidat × 12 − aidat tahsilatları. */
        BigDecimal annualDues,
        /** Kalan genel toplam: yıllık burs + yıllık aidat. */
        BigDecimal grandTotal
) {}
