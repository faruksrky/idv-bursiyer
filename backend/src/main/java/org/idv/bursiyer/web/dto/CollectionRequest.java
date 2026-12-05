package org.idv.bursiyer.web.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record CollectionRequest(
        LocalDate transactionDate,
        BigDecimal amount,
        String description,
        /** BURS veya AIDAT: girilen tutar hangi bakiyeden düşecek. */
        String kind
) {}
