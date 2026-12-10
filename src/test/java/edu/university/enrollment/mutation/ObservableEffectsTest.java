package edu.university.enrollment.mutation;

import edu.university.enrollment.*;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static edu.university.enrollment.CourseEnrollment.PaymentResult.*;
import static org.junit.jupiter.api.Assertions.*;

class ObservableEffectsTest {
    private final CourseEnrollment c = new CourseEnrollment(1, 100, false);
    private Participant student(String id) { return new Participant(id, 22, 1, false, true); }

    @Test
    void lockAuditRecordsFailedAttemptDeadlineAndUnlockInOrder() {
        c.register(student("p"), 0);
        c.pay("p", false, 1);
        c.pay("p", false, 2);
        c.pay("p", false, 3);
        assertEquals(LOCKED, c.pay("p", true, 17));
        assertEquals(PAID, c.pay("p", true, 18));
        assertEquals(List.of("PAYMENT_REQUIRED:p:75:0", "PAYMENT_FAILED:p:1", "PAYMENT_FAILED:p:2",
                "PAYMENT_FAILED:p:3", "LOCKED:p:18", "UNLOCKED:p", "PAYMENT_ACCEPTED:p"), c.getAuditLog());
    }

    @Test
    void queueAuditRecordsRefundAndPromotionInOrder() {
        c.register(student("a"), 4);
        c.register(student("b"), 5);
        c.register(student("c"), 6);
        c.pay("a", true, 7);
        c.cancel("b");
        c.cancel("a");
        assertEquals(List.of("PAYMENT_REQUIRED:a:75:4", "WAITLISTED:b", "WAITLISTED:c",
                "PAYMENT_ACCEPTED:a", "CANCELLED:b", "REFUNDED:a", "PROMOTED:c"), c.getAuditLog());
        assertEquals(List.of(), c.getWaitlistSnapshot());
    }

    @Test
    void snapshotsAndViewsRespectTheirPublicContracts() {
        c.register(student("a"), 0);
        c.register(student("b"), 1);
        var queue = c.getWaitlistSnapshot();
        var log = c.getAuditLog();
        c.cancel("b");
        assertEquals(List.of("b"), queue);
        assertEquals("CANCELLED:b", log.get(log.size() - 1));
        assertThrows(UnsupportedOperationException.class, () -> queue.add("x"));
        assertThrows(UnsupportedOperationException.class, () -> log.add("x"));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true,false})
    void overrideAndWaiverAreVisibleThroughBaseReference(boolean waiver) {
        var s = new ScholarshipParticipant("s", 41, 1, false, false, 60, waiver);
        Participant base = s;
        assertEquals(waiver, s.hasPrerequisiteWaiver());
        assertEquals(60, s.getScholarshipPercent());
        assertEquals(60, base.getMaximumDiscountPercent());
        assertEquals(waiver, base.satisfiesCoursePrerequisite(true));
        assertTrue(base.satisfiesCoursePrerequisite(false));
        assertEquals(40, c.calculatePayableAmount(base));
    }

    @Test
    void advancedScholarshipKeepsReasonAndQuotedAmount() {
        var advanced = new CourseEnrollment(1, 100, true);
        Participant denied = new ScholarshipParticipant("no", 40, 1, false, false, 60, false);
        Participant waived = new ScholarshipParticipant("yes", 40, 1, false, false, 60, true);
        assertEquals(CourseEnrollment.RegistrationResult.REJECTED, advanced.register(denied, 0));
        assertEquals(CourseEnrollment.RegistrationResult.PAYMENT_REQUIRED, advanced.register(waived, 1));
        assertEquals(List.of("REJECTED:no:PREREQUISITE", "PAYMENT_REQUIRED:yes:40:1"), advanced.getAuditLog());
        assertEquals(40, advanced.getPayableAmount("yes"));
    }

    @Test
    void unknownDefaultsAndRejectedAmount() {
        assertEquals(0, c.getFailedAttempts("missing"));
        assertEquals(0, c.getLockedUntil("missing"));
        c.register(new Participant("x", 15, 0, false, false), 0);
        assertEquals(0, c.getPayableAmount("x"));
        assertEquals(List.of("REJECTED:x:AGE_OUT_OF_RANGE"), c.getAuditLog());
    }

    @Test
    void cancelledAndRejectedRecordsDoNotConsumeSeats() {
        c.register(new Participant("x", 101, 0, false, false), 0);
        c.register(student("a"), 1);
        c.cancel("a");
        assertEquals(CourseEnrollment.RegistrationResult.PAYMENT_REQUIRED, c.register(student("b"), 2));
        assertEquals(CourseEnrollment.RegistrationResult.WAITLISTED, c.register(student("w"), 3));
        assertEquals(75, c.getPayableAmount("w"));
    }
}
