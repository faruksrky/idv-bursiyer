package org.idv.bursiyer.web.dto;

import java.math.BigDecimal;

/** Bağışçı ekleme / düzenleme. accrualStart "yyyy-MM" biçiminde (örn. 2026-10). */
public record MemberRequest(
        String fullName,
        Integer pledgedScholarships,
        BigDecimal monthlyDues,
        String followUpBy,
        String accrualStart,
        Boolean active,
        String note
) {}
