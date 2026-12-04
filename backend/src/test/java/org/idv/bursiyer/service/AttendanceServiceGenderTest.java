package org.idv.bursiyer.service;

import org.idv.bursiyer.domain.MonthlyProgram;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AttendanceServiceGenderTest {

    @Test
    void mixedProgramIncludesEveryone() {
        MonthlyProgram program = program(null);
        assertTrue(AttendanceService.appliesTo(program, PersonGenders.KIZ));
        assertTrue(AttendanceService.appliesTo(program, PersonGenders.ERKEK));
        assertTrue(AttendanceService.appliesTo(program, null));
    }

    @Test
    void genderedProgramIncludesOnlyMatchingAndUnknown() {
        MonthlyProgram girls = program(PersonGenders.KIZ);
        assertTrue(AttendanceService.appliesTo(girls, PersonGenders.KIZ));
        assertFalse(AttendanceService.appliesTo(girls, PersonGenders.ERKEK));
        assertTrue(AttendanceService.appliesTo(girls, null));

        MonthlyProgram boys = program(PersonGenders.ERKEK);
        assertTrue(AttendanceService.appliesTo(boys, PersonGenders.ERKEK));
        assertFalse(AttendanceService.appliesTo(boys, PersonGenders.KIZ));
    }

    @Test
    void normalizesGender() {
        assertNull(AttendanceService.normalizeGender(null));
        assertNull(AttendanceService.normalizeGender(" "));
        assertEquals(PersonGenders.KIZ, AttendanceService.normalizeGender("kiz"));
        assertEquals(PersonGenders.ERKEK, AttendanceService.normalizeGender("ERKEK"));
        assertThrows(ResponseStatusException.class, () -> AttendanceService.normalizeGender("X"));
    }

    private static MonthlyProgram program(String gender) {
        MonthlyProgram program = new MonthlyProgram();
        program.setGender(gender);
        return program;
    }
}
