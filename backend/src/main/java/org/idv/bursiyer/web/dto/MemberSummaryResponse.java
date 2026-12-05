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
        BigDecimal balance
) {}
