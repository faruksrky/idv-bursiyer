package org.idv.bursiyer.web.dto;

import org.idv.bursiyer.domain.MemberTransactionType;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Cari dökümü satırı; balance o satırdan sonraki yürüyen bakiyedir. */
public record MemberTransactionResponse(
        Long id,
        MemberTransactionType type,
        String typeLabel,
        Integer periodYear,
        Integer periodMonth,
        LocalDate transactionDate,
        String description,
        BigDecimal debit,
        BigDecimal credit,
        BigDecimal balance,
        String createdBy
) {}
