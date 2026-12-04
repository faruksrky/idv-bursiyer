package org.idv.bursiyer.web.dto;

import org.idv.bursiyer.domain.MonthlyProgram;
import java.time.LocalDate;

/** Eğitimler sayfası: sezondaki bir eğitim ve katılım özeti. */
public record ProgramSummaryResponse(
        Long id,
        int year,
        int month,
        String name,
        LocalDate programDate,
        String gender,
        long attendedCount,
        long totalCount
) {
    public static ProgramSummaryResponse from(MonthlyProgram program, long attendedCount, long totalCount) {
        return new ProgramSummaryResponse(
                program.getId(),
                program.getYear(),
                program.getMonth(),
                program.getName(),
                program.getProgramDate(),
                program.getGender(),
                attendedCount,
                totalCount
        );
    }
}
