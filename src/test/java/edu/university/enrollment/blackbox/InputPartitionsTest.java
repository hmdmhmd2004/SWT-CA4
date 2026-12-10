package edu.university.enrollment.blackbox;

import edu.university.enrollment.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static edu.university.enrollment.CourseEnrollment.RegistrationResult.*;
import static org.junit.jupiter.api.Assertions.*;

class InputPartitionsTest {
    @ParameterizedTest
    @ValueSource(ints = {0, 1, 2})
    void capacity(int seats) {
        if (seats == 0) assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(seats, 0, false));
        else assertEquals(seats, new CourseEnrollment(seats, 0, false).getCapacity());
    }

    @ParameterizedTest
    @ValueSource(longs = {-1, 0, 1})
    void basePrice(long price) {
        if (price < 0) assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(1, price, false));
        else {
            var c = new CourseEnrollment(1, price, false);
            assertEquals(PAYMENT_REQUIRED, c.register(new Participant("p", 24, 0, false, false), 0));
            assertEquals(price, c.getPayableAmount("p"));
        }
    }

    @Test
    void identifiersAndNulls() {
        var c = new CourseEnrollment(1, 100, false);
        assertThrows(NullPointerException.class, () -> c.register(null, 0));
        assertThrows(NullPointerException.class, () -> c.calculatePayableAmount(null));
        assertThrows(NullPointerException.class, () -> new Participant(null, 22, 0, false, false));
        assertEquals(REJECTED, c.register(new Participant("  ", 22, 0, false, false), 0));
        assertEquals(ALREADY_PROCESSED, c.register(new Participant("", 22, 0, false, false), 0));
        assertEquals(PAYMENT_REQUIRED, c.register(new Participant(" Ada ", 22, 0, false, false), 0));
        assertEquals(ALREADY_PROCESSED, c.register(new Participant("Ada", 22, 0, false, false), 0));
    }

    @ParameterizedTest
    @CsvSource({"15,false","16,true","17,true","99,true","100,true","101,false"})
    void registrationAge(int age, boolean valid) {
        var c = new CourseEnrollment(1, 100, false);
        assertEquals(valid ? PAYMENT_REQUIRED : REJECTED, c.register(new Participant("p", age, 0, false, false), 0));
    }

    @ParameterizedTest
    @CsvSource({"-1,false","0,true","1,true","99,true","100,true","101,false"})
    void awardRange(int award, boolean valid) {
        var c = new CourseEnrollment(1, 100, false);
        assertEquals(valid ? PAYMENT_REQUIRED : REJECTED, c.register(new ScholarshipParticipant("p", 24, 0, false, false, award, false), 0));
    }

    @ParameterizedTest
    @CsvSource({"-1,false,REJECTED","0,false,PAYMENT_REQUIRED","1,false,PAYMENT_REQUIRED","0,true,REJECTED"})
    void historyAndBlacklist(int completed, boolean listed, CourseEnrollment.RegistrationResult result) {
        var c = new CourseEnrollment(1, 100, false);
        assertEquals(result, c.register(new Participant("p", 22, completed, listed, false), 0));
    }

    @ParameterizedTest
    @CsvSource({"false,false,false,false,true","false,true,false,false,true","true,false,false,false,false",
                "true,false,true,false,true","true,true,false,false,false","true,true,false,true,true",
                "true,true,true,false,true","true,true,true,true,true"})
    void prerequisites(boolean advanced, boolean scholar, boolean passed, boolean waiver, boolean valid) {
        var c = new CourseEnrollment(1, 100, advanced);
        Participant p = scholar ? new ScholarshipParticipant("p", 22, 0, false, passed, 0, waiver)
                                : new Participant("p", 22, 0, false, passed);
        assertEquals(valid ? PAYMENT_REQUIRED : REJECTED, c.register(p, 0));
    }

    @ParameterizedTest
    @CsvSource({"29,1,true,75","30,1,true,75","31,1,true,85","30,0,true,95","30,1,false,85","30,2,true,75"})
    void regularQuote(int age, int history, boolean passed, long expected) {
        var c = new CourseEnrollment(1, 100, false);
        assertEquals(expected, c.calculatePayableAmount(new Participant("p", age, history, false, passed)));
    }

    @ParameterizedTest
    @CsvSource({"0,4,95","0,5,95","0,6,94","1,14,75","1,15,75","1,16,74","1,89,1","1,90,0","1,91,0"})
    void awardThresholds(int history, int award, long amount) {
        var c = new CourseEnrollment(1, 100, false);
        assertEquals(amount, c.calculatePayableAmount(new ScholarshipParticipant("p", 40, history, false, true, award, false)));
    }

    @ParameterizedTest
    @CsvSource({"19,19","20,19","21,20"})
    void rounding(long price, long amount) {
        assertEquals(amount, new CourseEnrollment(1, price, false).calculatePayableAmount(new Participant("p", 25, 0, false, true)));
    }
}
