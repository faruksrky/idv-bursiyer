package org.idv.bursiyer.web.dto;

import java.time.LocalDate;

public record ProgramEventRequest(
        String name,
        LocalDate programDate,
        /** KIZ, ERKEK veya null/boş (karma). */
        String gender
) {}
