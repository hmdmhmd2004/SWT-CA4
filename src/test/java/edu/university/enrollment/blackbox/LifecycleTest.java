package edu.university.enrollment.blackbox;

import edu.university.enrollment.*;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;

import static edu.university.enrollment.CourseEnrollment.Status.PENDING_PAYMENT;
import static edu.university.enrollment.CourseEnrollment.Status.ENROLLED;
import static edu.university.enrollment.CourseEnrollment.PaymentResult.*;
import static edu.university.enrollment.CourseEnrollment.RegistrationResult.*;
import static org.junit.jupiter.api.Assertions.*;

class LifecycleTest {
    private final CourseEnrollment c = new CourseEnrollment(1, 100, false);
    private Participant person(String id) { return new Participant(id, 24, 0, false, true); }

    private void prepare(String state) {
        if (state.equals("ABSENT")) return;
        if (state.equals("REJECTED")) {
            c.register(new Participant("p", 15, 0, false, true), 0);
            return;
        }
        if (state.equals("WAITLISTED")) c.register(person("owner"), 0);
        c.register(person("p"), 0);
        switch (state) {
            case "LOCKED" -> {
                assertEquals(FAILED, c.pay("p", false, 1));
                assertEquals(FAILED, c.pay("p", false, 2));
                assertEquals(CourseEnrollment.PaymentResult.LOCKED, c.pay("p", false, 3));
            }
            case "ENROLLED" -> c.pay("p", true, 1);
            case "CANCELLED" -> c.cancel("p");
        }
    }

    private void verifyState(String state) {
        assertEquals(state.equals("ABSENT") ? null : CourseEnrollment.Status.valueOf(state), c.getStatus("p"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDING_PAYMENT","LOCKED","ENROLLED","WAITLISTED","CANCELLED","REJECTED"})
    void duplicateIsANoop(String state) {
        prepare(state);
        var events = List.copyOf(c.getAuditLog());
        assertEquals(ALREADY_PROCESSED, c.register(person("p"), 90));
        verifyState(state);
        assertEquals(events, c.getAuditLog());
    }

    static Stream<Arguments> forbiddenPayments() {
        return Stream.of("ABSENT","WAITLISTED","ENROLLED","REJECTED","CANCELLED")
                .flatMap(state -> Stream.of(true, false).map(accepted -> Arguments.of(state, accepted)));
    }

    @ParameterizedTest
    @MethodSource("forbiddenPayments")
    void forbiddenPay(String state, boolean accepted) {
        prepare(state);
        var events = List.copyOf(c.getAuditLog());
        assertEquals(NOT_PAYABLE, c.pay("p", accepted, 90));
        verifyState(state);
        assertEquals(events, c.getAuditLog());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ABSENT","LOCKED","REJECTED","CANCELLED"})
    void forbiddenCancel(String state) {
        prepare(state);
        var events = List.copyOf(c.getAuditLog());
        assertEquals(CourseEnrollment.CancelResult.NOT_CANCELLABLE, c.cancel("p"));
        verifyState(state);
        assertEquals(events, c.getAuditLog());
    }

    @ParameterizedTest
    @CsvSource({"17,true","17,false","18,true","18,false","19,true","19,false"})
    void lockThenRetry(long minute, boolean accepted) {
        prepare("LOCKED");
        assertEquals(3, c.getFailedAttempts("p"));
        assertEquals(18, c.getLockedUntil("p"));
        assertEquals(WAITLISTED, c.register(person("q"), 10));
        var events = List.copyOf(c.getAuditLog());
        var result = c.pay("p", accepted, minute);
        if (minute < 18) {
            assertEquals(CourseEnrollment.PaymentResult.LOCKED, result);
            verifyState("LOCKED");
            assertEquals(3, c.getFailedAttempts("p"));
            assertEquals(18, c.getLockedUntil("p"));
            assertEquals(events, c.getAuditLog());
        } else if (accepted) {
            assertEquals(PAID, result);
            verifyState("ENROLLED");
            assertEquals(0, c.getFailedAttempts("p"));
        } else {
            assertEquals(CourseEnrollment.PaymentResult.LOCKED, result);
            verifyState("LOCKED");
            assertEquals(4, c.getFailedAttempts("p"));
            assertEquals(minute + 15, c.getLockedUntil("p"));
        }
    }

    @Test
    void failureThenSuccess() {
        prepare("PENDING_PAYMENT");
        assertEquals(FAILED, c.pay("p", false, 1));
        assertEquals(PENDING_PAYMENT, c.getStatus("p"));
        assertEquals(1, c.getFailedAttempts("p"));
        assertEquals(PAID, c.pay("p", true, 2));
        assertEquals(ENROLLED, c.getStatus("p"));
        assertEquals(0, c.getFailedAttempts("p"));
    }

    @Test
    void refundThenPromotedPayment() {
        prepare("ENROLLED");
        assertEquals(WAITLISTED, c.register(person("q"), 2));
        assertEquals(WAITLISTED, c.register(person("r"), 3));
        assertEquals(CourseEnrollment.CancelResult.REFUNDED, c.cancel("p"));
        assertEquals(CourseEnrollment.Status.CANCELLED, c.getStatus("p"));
        assertEquals(PENDING_PAYMENT, c.getStatus("q"));
        assertEquals(List.of("r"), c.getWaitlistSnapshot());
        assertEquals(PAID, c.pay("q", true, 4));
        assertEquals(ENROLLED, c.getStatus("q"));
    }

    @Test
    void cancelWaiterThenRefund() {
        prepare("WAITLISTED");
        assertEquals(CourseEnrollment.CancelResult.CANCELLED, c.cancel("p"));
        assertEquals(List.of(), c.getWaitlistSnapshot());
        assertEquals(PAID, c.pay("owner", true, 1));
        assertEquals(CourseEnrollment.CancelResult.REFUNDED, c.cancel("owner"));
        verifyState("CANCELLED");
    }

    @Test
    void pendingCancellationLeavesQueueInPlace() {
        prepare("PENDING_PAYMENT");
        assertEquals(WAITLISTED, c.register(person("q"), 1));
        assertEquals(CourseEnrollment.CancelResult.CANCELLED, c.cancel("p"));
        verifyState("CANCELLED");
        assertEquals(List.of("q"), c.getWaitlistSnapshot());
        assertEquals(CourseEnrollment.Status.WAITLISTED, c.getStatus("q"));
        assertEquals(PAYMENT_REQUIRED, c.register(person("new"), 2));
    }

    @Test
    void activeCountAroundCapacity() {
        var two = new CourseEnrollment(2, 100, false);
        assertEquals(PAYMENT_REQUIRED, two.register(person("a"), 0));
        assertEquals(PAYMENT_REQUIRED, two.register(person("b"), 0));
        assertEquals(WAITLISTED, two.register(person("c"), 0));
        assertEquals(WAITLISTED, two.register(person("d"), 0));
        assertEquals(List.of("c","d"), two.getWaitlistSnapshot());
    }
}
