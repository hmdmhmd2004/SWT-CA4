# Initial AI-generated behavioral model

## Equivalence partitions and boundary values

Each row varies the stated input while the other inputs permit the operation. Money examples use a base price of 100 unless specified. Registration state and queue length refer to a single course.

| Input or operation | Equivalence partitions | Boundary values or representatives and expected results |
|---|---|---|
| Capacity at construction | Nonpositive / positive | 0 throws IllegalArgumentException. 1 and 2 are accepted. |
| Base price at construction | Negative / zero / positive | −1 throws IllegalArgumentException. 0 and 1 are accepted. A zero-price registration still enters pending payment. |
| Participant or identifier | Null participant / null ID / blank after trimming / new ID / duplicate normalized ID | Null participant at registration and null ID at construction throw NullPointerException. Empty or spaces-only ID is rejected. First “ Ada ” uses ID “Ada”. Repeating “Ada” returns ALREADY_PROCESSED. |
| Age at registration | Below 16 / 16 through 100 / above 100 | 15 rejected, 16 and 17 accepted. 99 and 100 accepted, 101 rejected. |
| Blacklist | Listed / clear | Listed gives BLACKLISTED. Clear proceeds to history validation. |
| Completed courses | Negative / zero / positive | −1 gives INVALID_HISTORY. 0 and 1 pass history validation and have different base discounts. |
| Prerequisite | Basic course / advanced with placement pass / advanced with waiver / advanced without either | Basic with failed placement passes. Advanced regular with failed placement is rejected. Advanced with passed placement passes. A scholarship waiver admits an advanced student with failed placement. |
| Scholarship percent at registration | Below zero / 0 through 100 / above 100 | −1 and 101 rejected. 0, 1, 99 and 100 accepted. |
| Seat availability | Active count below capacity / at capacity | For capacity 1, the first eligible registration reserves the seat, the second is waitlisted. Pending, enrolled and locked records occupy a seat. |
| Regular price discount | No prior course / history without loyalty / history with loyalty | Zero prior courses gives 5% off. One prior course gives 15% off, or 25% with placement passed and age at most 30. At ages 29, 30 and 31 with one prior course and a pass, amounts are 75, 75 and 85. |
| Scholarship discount and rounding | Scholarship below or above regular discount / loyalty bonus / total reaches 100% | With one prior course, age 40 and placement passed, scholarship values 14, 15 and 16 give amounts 75, 75 and 74. Values 89, 90 and 91 give 1, 0 and 0. For a base price of 101 and 5% discount, integer division gives an amount of 96. |
| Payment attempt count | Successful / first two failures / third or later failure | Pending and accepted gives PAID. Consecutive failures 1 and 2 give FAILED. Failure 3 at minute 3 locks through the instant before minute 18. |
| Payment time while locked | Before / at / after deadline | For expiry 18, minute 17 returns LOCKED regardless of acceptance. Starting from the same locked state, accepted payment at 18 or 19 succeeds. Declined payment at expiry re-locks the record because prior failures persist. |
| Cancellation and promotion | Pending or waitlisted / enrolled / other | Pending or waitlisted gives CANCELLED. Enrolled gives REFUNDED. A refund with queue size 0 promotes nobody. With size 1 or 2 the queue head moves to pending. Locked, rejected, cancelled and unknown give NOT_CANCELLABLE. |

## Initial finite-state model

One record is identified by the trimmed participant ID. **Absent** represents an ID with no stored record. Although the enum contains NEW, getStatus returns null for an absent ID. Events below show states observable after a public call. Promotion changes another participant's state during cancellation.

| From | Event and guard | To | Result or side effect |
|---|---|---|---|
| Absent | Register invalid participant with non-null ID | Rejected | REJECTED, with a reason in the audit log |
| Absent | Register eligible participant with an available seat | Pending payment | PAYMENT_REQUIRED |
| Absent | Register eligible participant at capacity | Waitlisted | WAITLISTED, append ID to queue |
| Pending payment | Pay, accepted | Enrolled | PAID, failure count reset |
| Pending payment | Pay, declined, first or second failure | Pending payment | FAILED, increment count |
| Pending payment | Pay, declined, third failure | Locked | LOCKED, set deadline to current minute plus 15 |
| Locked | Pay before deadline | Locked | LOCKED, no change to failure count or deadline |
| Locked | Pay at or after deadline, accepted | Enrolled | Unlock then record PAID |
| Locked | Pay at or after deadline, declined | Locked | Unlock, increment count and set a new deadline |
| Pending payment | Cancel | Cancelled | CANCELLED, release seat |
| Waitlisted | Cancel | Cancelled | CANCELLED, remove from queue |
| Enrolled | Cancel | Cancelled | REFUNDED, promote queue head if present |
| Waitlisted | Promoted after another participant's refund | Pending payment | Remove head and log PROMOTED |
| Any stored state | Register same ID | Same state | ALREADY_PROCESSED |
| Absent, Waitlisted, Enrolled, Cancelled, Rejected | Pay | Same state | NOT_PAYABLE |
| Absent, Locked, Rejected, Cancelled | Cancel | Same state | NOT_CANCELLABLE |

Time passing alone leaves the status locked. The implementation checks the deadline when pay is called. Cancelling a pending reservation releases its seat without promoting a waiter.
