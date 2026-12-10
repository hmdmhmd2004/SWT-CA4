package edu.university.enrollment.whitebox;

import edu.university.enrollment.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static edu.university.enrollment.CourseEnrollment.RegistrationResult.*;
import static org.junit.jupiter.api.Assertions.*;

class StructuralTest {
    // P01 through P10 correspond to the numbered entry-to-exit paths in the CFG.
    @ParameterizedTest(name = "{0}")
    @CsvSource({"P01, ' ', 25, false, 0, true, -2, EMPTY_ID",
                "P02, p, 15, false, 0, true, -2, AGE_OUT_OF_RANGE",
                "P03, p,101, false, 0, true, -2, AGE_OUT_OF_RANGE",
                "P04, p, 25, true,  0, true, -2, BLACKLISTED",
                "P05, p, 25, false,-1, true, -2, INVALID_HISTORY",
                "P06, p, 25, false, 0,false, -2, PREREQUISITE",
                "P07, p, 25, false, 0, true, -1, INVALID_SCHOLARSHIP",
                "P08, p, 25, false, 0, true,101, INVALID_SCHOLARSHIP",
                "P09, p, 25, false, 0, true, -2, VALID",
                "P10, p, 25, false, 0, true, 50, VALID"})
    void validationPath(String path, String id, int age, boolean listed, int history, boolean passed, int award, String reason) {
        var c = new CourseEnrollment(1, 100, true);
        Participant p = award == -2 ? new Participant(id, age, history, listed, passed)
                                    : new ScholarshipParticipant(id, age, history, listed, passed, award, false);
        var result = c.register(p, 0);
        if (reason.equals("VALID")) assertEquals(PAYMENT_REQUIRED, result);
        else {
            assertEquals(REJECTED, result);
            assertEquals("REJECTED:" + p.getId() + ":" + reason, c.getAuditLog().get(0));
        }
    }

    // Each row is an independent major-clause pair. First input makes P true.
    @ParameterizedTest(name = "CACC {0}")
    @CsvSource({"A,1,true,30,false, 0,true,30,false, 75,95",
                "B,1,true,30,false, 1,false,30,false,75,85",
                "C,1,true,30,false, 1,true,31,false, 75,85",
                "D,1,true,31,true,  1,true,31,false, 75,85"})
    void loyaltyPair(String major, int h1, boolean t1, int a1, boolean s1,
                    int h2, boolean t2, int a2, boolean s2, long yes, long no) {
        var c = new CourseEnrollment(1, 100, false);
        assertEquals(yes, c.calculatePayableAmount(person(h1, t1, a1, s1)));
        assertEquals(no, c.calculatePayableAmount(person(h2, t2, a2, s2)));
    }

    private Participant person(int history, boolean passed, int age, boolean scholarship) {
        return scholarship ? new ScholarshipParticipant("p", age, history, false, passed, 0, false)
                           : new Participant("p", age, history, false, passed);
    }
}
