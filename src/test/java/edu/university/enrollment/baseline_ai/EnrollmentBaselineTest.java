package edu.university.enrollment.baseline_ai;

import edu.university.enrollment.CourseEnrollment;
import edu.university.enrollment.CourseEnrollment.CancelResult;
import edu.university.enrollment.CourseEnrollment.PaymentResult;
import edu.university.enrollment.CourseEnrollment.RegistrationResult;
import edu.university.enrollment.CourseEnrollment.Status;
import edu.university.enrollment.Participant;
import edu.university.enrollment.ScholarshipParticipant;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EnrollmentBaselineTest {
    private Participant regular(String id, int age, int history, boolean passed) {
        return new Participant(id, age, history, false, passed);
    }

    private ScholarshipParticipant scholar(String id, int percent, boolean passed, boolean waiver) {
        return new ScholarshipParticipant(id, 40, 1, false, passed, percent, waiver);
    }

    @Test
    void courseConfigurationAcceptsMinimumCapacityAndZeroPrice() {
        assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(0, 0, false));
        assertThrows(IllegalArgumentException.class, () -> new CourseEnrollment(1, -1, false));
        CourseEnrollment course = new CourseEnrollment(1, 0, false);
        assertEquals(1, course.getCapacity());
        assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(regular("free", 20, 0, false), 0));
        assertEquals(0, course.getPayableAmount("free"));
    }

    @Test
    void agesAtBothEndsOfTheIntervalAreEligible() {
        CourseEnrollment course = new CourseEnrollment(2, 100, false);
        for (int age : new int[]{15, 16, 100, 101}) {
            RegistrationResult expected = age == 15 || age == 101
                    ? RegistrationResult.REJECTED : RegistrationResult.PAYMENT_REQUIRED;
            assertEquals(expected, course.register(regular("age" + age, age, 0, false), 0), "age " + age);
        }
    }

    @Test
    void registrationUsesTrimmedIdsAndRemembersRejections() {
        CourseEnrollment course = new CourseEnrollment(2, 100, false);
        assertThrows(NullPointerException.class, () -> regular(null, 20, 0, false));
        assertEquals(RegistrationResult.REJECTED, course.register(regular("  ", 20, 0, false), 0));
        assertEquals(Status.REJECTED, course.getStatus(""));
        assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(regular(" Ada ", 20, 0, false), 0));
        assertEquals(RegistrationResult.ALREADY_PROCESSED, course.register(regular("Ada", 15, 0, false), 1));
        assertEquals(RegistrationResult.ALREADY_PROCESSED, course.register(regular("", 20, 0, false), 1));
    }

    @Test
    void blacklistAndNegativeCourseCountHaveDistinctRejectionReasons() {
        CourseEnrollment course = new CourseEnrollment(1, 100, false);
        assertEquals(RegistrationResult.REJECTED, course.register(new Participant("a", 30, 0, true, true), 1));
        assertEquals(RegistrationResult.REJECTED, course.register(regular("b", 30, -1, true), 1));
        assertEquals(List.of("REJECTED:a:BLACKLISTED", "REJECTED:b:INVALID_HISTORY"), course.getAuditLog());
    }

    @Test
    void advancedCourseAcceptsPassedPlacementOrScholarshipWaiver() {
        CourseEnrollment course = new CourseEnrollment(3, 100, true);
        assertEquals(RegistrationResult.REJECTED, course.register(regular("no-test", 22, 1, false), 10));
        assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(regular("passed", 22, 1, true), 10));
        assertEquals(RegistrationResult.REJECTED, course.register(scholar("no-waiver", 50, false, false), 10));
        assertEquals(RegistrationResult.PAYMENT_REQUIRED, course.register(scholar("waived", 50, false, true), 10));
    }

    @Test
    void scholarshipPercentageIncludesZeroAndOneHundred() {
        CourseEnrollment course = new CourseEnrollment(2, 100, false);
        for (int percent : new int[]{-1, 0, 100, 101}) {
            RegistrationResult expected = percent < 0 || percent > 100
                    ? RegistrationResult.REJECTED : RegistrationResult.PAYMENT_REQUIRED;
            assertEquals(expected, course.register(scholar("s" + percent, percent, true, false), 0));
        }
        assertEquals(0, course.getPayableAmount("s100"));
    }

    @Test
    void historyPlacementAgeAndScholarshipDetermineQuotedPrice() {
        CourseEnrollment course = new CourseEnrollment(1, 100, false);
        assertEquals(95, course.calculatePayableAmount(regular("a", 30, 0, true)));
        assertEquals(85, course.calculatePayableAmount(regular("b", 30, 1, false)));
        assertEquals(75, course.calculatePayableAmount(regular("c", 30, 1, true)));
        assertEquals(85, course.calculatePayableAmount(regular("d", 31, 1, true)));
        assertEquals(70, course.calculatePayableAmount(scholar("e", 20, true, false)));
        assertEquals(0, course.calculatePayableAmount(scholar("f", 91, true, false)));
        assertEquals(96, new CourseEnrollment(1, 101, false).calculatePayableAmount(regular("g", 20, 0, true)));
    }

    @Test
    void thirdFailureLocksAndPaymentAtExpirySucceeds() {
        CourseEnrollment course = new CourseEnrollment(1, 100, false);
        course.register(regular("a", 20, 0, true), 0);
        assertEquals(PaymentResult.FAILED, course.pay("a", false, 1));
        assertEquals(PaymentResult.FAILED, course.pay("a", false, 2));
        assertEquals(PaymentResult.LOCKED, course.pay("a", false, 3));
        assertEquals(18, course.getLockedUntil("a"));
        assertEquals(RegistrationResult.WAITLISTED, course.register(regular("b", 22, 0, true), 4));
        assertEquals(CancelResult.NOT_CANCELLABLE, course.cancel("a"));
        assertEquals(PaymentResult.LOCKED, course.pay("a", true, 17));
        assertEquals(3, course.getFailedAttempts("a"));
        assertEquals(PaymentResult.PAID, course.pay("a", true, 18));
        assertEquals(Status.ENROLLED, course.getStatus("a"));
        assertEquals(0, course.getFailedAttempts("a"));
        assertEquals(PaymentResult.NOT_PAYABLE, course.pay("a", true, 19));
    }

    @Test
    void cancellingEnrollmentOffersTheSeatToTheFirstRemainingWaiter() {
        CourseEnrollment course = new CourseEnrollment(1, 100, false);
        for (String id : List.of("a", "b", "c", "d")) {
            course.register(regular(id, 22, 0, true), 0);
        }
        assertEquals(List.of("b", "c", "d"), course.getWaitlistSnapshot());
        assertEquals(PaymentResult.NOT_PAYABLE, course.pay("c", true, 1));
        assertEquals(CancelResult.CANCELLED, course.cancel("b"));
        assertEquals(PaymentResult.PAID, course.pay("a", true, 1));
        assertEquals(CancelResult.REFUNDED, course.cancel("a"));
        assertEquals(Status.CANCELLED, course.getStatus("a"));
        assertEquals(Status.PENDING_PAYMENT, course.getStatus("c"));
        assertEquals(List.of("d"), course.getWaitlistSnapshot());
        assertEquals(CancelResult.NOT_CANCELLABLE, course.cancel("a"));
    }

    @Test
    void unknownIdHasNoRecordOrPayment() {
        CourseEnrollment course = new CourseEnrollment(1, 100, false);
        assertNull(course.getStatus("missing"));
        assertEquals(PaymentResult.NOT_PAYABLE, course.pay("missing", true, 0));
        assertEquals(CancelResult.NOT_CANCELLABLE, course.cancel("missing"));
        assertThrows(IllegalArgumentException.class, () -> course.getPayableAmount("missing"));
    }
}
