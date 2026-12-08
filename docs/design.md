# CampusPlan design

We split CampusPlan into the CLI, application service, domain classes and storage. The CLI collects input and shows results. The service and domain classes check the rules.

The diagrams show our P2 code. The classes we still plan to add in P3 are labelled planned.

## Architecture

```mermaid
flowchart TB
    Main[Main - startup and wiring] --> CLI[ConsoleApp - input and output]
    CLI --> Service[CampusPlanService - application operations]
    CLI --> Csv[CsvFiles - writes the exported CSV file]
    Service --> Engine[SuggestionEngine - generate, filter and rank]
    Engine --> Rules[CandidateRule strategies - one rule each]
    Service --> History[CommandHistory - undo and redo]
    Service --> Domain[Domain records, Eligibility and AppState validation]
    Engine --> Domain
    Service --> Storage[Storage interface]
    JSON[JsonStorage - UTF-8 JSON and atomic replacement] -. implements .-> Storage
    Memory[InMemoryStorage - test storage] -. implements .-> Storage
    Service --> Clock[Clock - local date and fixed test date]
```

`Main` selects the save/seed paths and creates the service and CLI. The service owns the current `AppState`. Domain constructors check fields and relationships. The service receives `Storage`, so tests can replace JSON files with in-memory storage without changing business operations.

P2 adds scheduling (`SuggestionEngine` and its rules) and history (`CommandHistory`) inside the application layer. Calls still only go downward: the CLI calls the service, and the service calls the engine, history, domain and storage. The CLI does not check any rule. It only turns the service's results and errors into text. `JsonStorage` did not change for P2; the new event fields are saved and loaded through the same domain constructors. The one new persistence class, `CsvFiles`, writes text the service has already formatted.

## Whole-system class diagram

`AppState` contains students, rooms, availability and events. `DraftEvent` keeps its P1 name and now covers the whole life of an event: it is a DRAFT, then SCHEDULED in a room, or CANCELLED. P3 will add closures and rescheduling history (labelled planned). Full operation signatures are in our [interface contracts](#interface-contracts).

```mermaid
classDiagram
    class ConsoleApp {
        +run()
        -scheduling()
        -suggest()
        -respond()
        -undo()
        -redo()
    }
    class CampusPlanService {
        -state
        -clock
        +createDraft() DraftEvent
        +suggestions(eventId) SuggestionResult
        +confirmSuggestion() DraftEvent
        +cancelEvent() DraftEvent
        +recordResponse() DraftEvent
        +listEvents() List
        +rosterCsv(eventId) String
        +undo() String
        +redo() String
        +save()
    }
    class SuggestionEngine {
        +suggest(state, event) SuggestionResult
        +rejection(state, event, candidate) Optional
    }
    class CandidateRule {
        <<interface>>
        +name() String
        +kind() Kind
        +check(candidate, context) Optional
    }
    class RoomCapacityRule
    class RoomFeaturesRule
    class RoomFreeRule
    class MinimumAttendanceRule
    class PlanningContext {
        +attendance(date, start, end) Attendance
    }
    class Candidate {
        room
        date
        start
        end
    }
    class Suggestion {
        candidate
        eligible
        ineligible
        unusedSeats
    }
    class SuggestionResult {
        suggestions
        roomRejections
        attendanceRejections
    }
    class Command {
        <<interface>>
        +description() String
        +execute(current) AppState
        +undo() AppState
        +redo() AppState
    }
    class StateChangeCommand
    class CommandHistory {
        +execute(command, current) AppState
        +undo() AppState
        +redo() AppState
    }
    class Eligibility {
        +ineligibleReason() Optional
    }
    class RosterCsv {
        +format(event, students) String
    }
    class CsvFiles {
        +write(path, content) Path
    }
    class Storage {
        <<interface>>
        +load() AppState
        +save(state)
    }
    class JsonStorage {
        -path
        +load() AppState
        +save(state)
    }
    class InMemoryStorage {
        -state
        +load() AppState
        +save(state)
    }
    class AppState {
        +students
        +rooms
        +availability
        +events
    }
    class Student {
        +id
        +name
        +email
    }
    class Room {
        +id
        +name
        +capacity
        +features
    }
    class Availability {
        +studentId
        +date
        +start
        +end
        +covers() boolean
    }
    class DraftEvent {
        +id
        +title
        +inviteeIds
        +startDate
        +endDate
        +durationMinutes
        +requiredFeatures
        +minimumAttendance
        +status
        +responses
        +roomId
        +scheduledDate
        +startTime
        +endTime
        +scheduledAt() DraftEvent
        +cancelled() DraftEvent
        +withResponse() DraftEvent
        +overlaps() boolean
    }
    class RoomClosure {
        <<planned P3>>
        roomId
        date
        start
        end
    }
    class RescheduleEntry {
        <<planned P3>>
        previous plan
        previous responses
        replacement plan
    }
    ConsoleApp --> CampusPlanService
    ConsoleApp ..> CsvFiles
    CampusPlanService --> AppState
    CampusPlanService --> Storage
    CampusPlanService --> SuggestionEngine
    CampusPlanService --> CommandHistory
    CampusPlanService ..> RosterCsv
    CampusPlanService ..> Eligibility
    SuggestionEngine o-- CandidateRule
    CandidateRule <|.. RoomCapacityRule
    CandidateRule <|.. RoomFeaturesRule
    CandidateRule <|.. RoomFreeRule
    CandidateRule <|.. MinimumAttendanceRule
    SuggestionEngine ..> PlanningContext
    SuggestionEngine ..> SuggestionResult
    SuggestionResult *-- Suggestion
    Suggestion --> Candidate
    PlanningContext ..> Eligibility
    CommandHistory o-- Command
    Command <|.. StateChangeCommand
    Storage <|.. JsonStorage
    Storage <|.. InMemoryStorage
    AppState "1" *-- "0..*" Student
    AppState "1" *-- "0..*" Room
    AppState "1" *-- "0..*" Availability
    AppState "1" *-- "0..*" DraftEvent
    Availability --> Student : studentId
    DraftEvent --> Student : inviteeIds
    DraftEvent ..> Room : roomId when SCHEDULED
    RoomClosure ..> Room : roomId
    AppState ..> RoomClosure : planned P3 collection
    DraftEvent ..> RescheduleEntry : planned P3 history
```

Rooms also use the `Feature` enum: WHITEBOARD, PROJECTOR and ACCESSIBLE. `EventStatus` is DRAFT, SCHEDULED or CANCELLED and `AttendanceResponse` is PENDING, ACCEPTED or DECLINED.

## State and validation

We use records and copied collections so callers cannot change saved state through a returned list. Each service edit builds and validates a replacement before updating `state`. `AppState` checks duplicate IDs, emails and references, then merges availability for each student and date. If validation fails, the old state stays unchanged.

We use String IDs for both generated UUIDs and sample IDs such as `S1`. Edits keep the same ID. The CLI converts selected list numbers into these IDs. We fixed an earlier ID type mismatch in [PR #11](https://github.com/micobenissa/SENG-300-PROJECT/pull/11#issuecomment-6404010443).

The current/future-date policy is in the service, using an injected `Clock`. Putting it in record constructors would make a valid saved record stop loading as it ages. Tests use fixed clocks; production uses the computer's local date.

`AppState` also checks the schedule, so no state the app can hold or load is inconsistent. It rejects two scheduled events that overlap in the same room, a student who accepted two overlapping events, a student who accepted an event without availability for all of it, and a scheduled event in an unknown room. A saved file with such a conflict is reported as corrupt instead of loaded.

Every change goes through `CampusPlanService.commit`. It builds the complete replacement state first, so validation runs before anything is recorded. Only then is the change added to the undo history and installed as the current state.

## Persistence and errors

`JsonStorage` reads/writes UTF-8 JSON and validates loaded data through the domain constructors. It rejects duplicate JSON properties, trailing content, null integer fields and fractional numbers for integer fields. Missing files return empty state; corrupt files report an `IOException` and remain unchanged.

A save validates an existing file, writes a temporary file beside it, and uses atomic replacement. If replacement fails, the previous file stays intact and temporary output is cleaned up. The service keeps completed changes in memory. The CLI reports the failure and keeps its unsaved reminder.

`IllegalArgumentException` represents invalid input/references. `IOException` represents load/save failure. Startup stops for corrupt storage; recoverable menu errors return to the main menu. Viewing and failed forms do not mark a successful mutation.

## Design patterns

We use two patterns in our own code. **Command** makes each user change undoable and redoable as one operation. **Strategy** turns each scheduling rule into a small object, so the engine can explain and count rejections and P3 can add a closure rule without changing the engine.

[ADR 003](#adr-003-command-for-undo-and-redo-and-strategy-rules-for-scheduling) explains the classes, tradeoffs, alternatives and tests for both patterns. The [pattern catalogue](pattern_catalogue.md) gives the source files and diagrams.

## Interface contracts

The P1 and P2 signatures match `CampusPlanService` and `Storage`. The P3 signatures are still planned and define what those components will accept, return and reject, so we can work on them separately.

### Shared rules

- IDs are nonblank `String` values. Create operations generate them; edits keep them.
- Inputs must satisfy the [domain rules](requirements.md#domain-rules). Invalid mutations throw `IllegalArgumentException` and leave the old state unchanged.
- Returned records and collections cannot be changed by the caller. All edits go through the service.
- The service owns the current state; menus do not replace it directly. P1 changes are in memory until `save()` succeeds.
- File failures use `IOException`. A failed save preserves the prior valid file and does not erase the service's unsaved state.
- One operator uses one local application instance. Concurrent writers are outside scope.

### Existing application operations

The public class is [CampusPlanService](../src/main/java/campusplan/application/CampusPlanService.java). Default construction loads from the supplied `Storage`; the overload also accepts a `Clock` for deterministic tests.

| Signature | Result and contract |
| --- | --- |
| `AppState state()` | Current immutable snapshot; does not mutate or save. |
| `Student student(String id)` | Existing record, or invalid-reference error. |
| `DraftEvent event(String id)` | Existing draft, or invalid-reference error. |
| `Student createStudent(String name, String email)` | Valid unique student under a new UUID String ID. |
| `Student editStudent(String id, String name, String email)` | Replaces that student under the same ID; duplicate/invalid fields change nothing. |
| `List<Student> searchStudents(String query)` | Case-insensitive partial name/email matches. Empty text lists all; null is rejected. |
| `List<Room> filterRooms(int minimumCapacity, Set<Feature> requiredFeatures)` | Rooms with capacity at least the request and every required feature. Capacity 1-100; a nonnull empty feature set means none. |
| `List<Availability> setAvailability(String studentId, LocalDate date, List<Availability> intervals)` | Replace only that student's date and return the merged intervals for it. Every interval must match the selected student/date. Empty list clears the date. Past dates are rejected for user changes. |
| `DraftEvent createDraft(String title, List<String> inviteeIds, LocalDate startDate, LocalDate endDate, int durationMinutes, Set<Feature> requiredFeatures, int minimumAttendance)` | Validate the whole draft and references, generate an ID, and initialize DRAFT/PENDING. Start must be today or later. |
| `DraftEvent editDraft(String id, String title, List<String> inviteeIds, LocalDate startDate, LocalDate endDate, int durationMinutes, Set<Feature> requiredFeatures, int minimumAttendance)` | Validate and replace all planning fields under the same ID. Each replacement invitee has PENDING response in P1. |
| `void loadSeed(AppState seed)` | Import a validated nonnull state only if all current domain collections are empty. Does not automatically save. |
| `void save()` | Persist the current state through Storage; propagate file failure for the CLI to report/retry. |

In P2, every successful mutation above is recorded as one undoable change. `setAvailability` also rejects an edit that would remove time a student has ACCEPTED, and `editDraft` rejects an event that is no longer a DRAFT. `loadSeed` clears the history and is not undoable.

`Student.matches()` is a lower-level record helper which rejects blank search text. The CLI uses the service search contract above, which permits an empty query to list all.

### Existing storage interface

```java
public interface Storage {
    AppState load() throws IOException;
    void save(AppState state) throws IOException;
}
```

`load()` returns a complete valid state. `JsonStorage` treats a missing path as empty and rejects corrupt/domain-invalid files. `save()` receives an immutable nonnull state and either completes or reports failure while preserving the previous valid file. `InMemoryStorage` stores that same kind of immutable snapshot without file I/O.

### P2 event model

We kept the class name `DraftEvent` instead of adding a separate `Event` class, so the P1 code and saved files still fit. It gained four optional fields: `roomId`, `scheduledDate`, `startTime` and `endTime`. They are present exactly when the status is SCHEDULED. A DRAFT or CANCELLED event has none, and cancelling clears them, which frees the room.

The constructor checks the rest: the date is inside the event's window, times are within 08:00-22:00 on 30-minute boundaries, and the length equals the duration. A draft's responses must all be PENDING. Once scheduled, responses can change. A CANCELLED event keeps its record and responses. P3 will not add NEEDS_REPLAN as a status because it is derived from closures.

### P2 scheduling operations

| Signature | Result and validation contract |
| --- | --- |
| `SuggestionResult suggestions(String eventId)` | Read-only. The event must be a DRAFT. Returns up to five `Suggestion`s ranked by eligible count (high first), date/time, unused seats, then room ID, plus counts of candidates rejected for room constraints and for attendance. Room failures are counted first so the counts do not overlap. Each suggestion lists the room, interval, eligible names, and each ineligible name with a reason. |
| `DraftEvent confirmSuggestion(String eventId, String roomId, LocalDate date, LocalTime start)` | Checks the date window and opening hours, then runs every rule again against the current state. A stale or invalid choice is rejected with the first failing reason and nothing changes. On success the event is SCHEDULED with the room reserved and all responses PENDING. |
| `DraftEvent cancelEvent(String eventId, boolean confirmed)` | Only a SCHEDULED event. `confirmed` must be true, so a declined prompt changes nothing. The event becomes CANCELLED, frees its room and commitments, and keeps its record and responses. A cancelled event cannot be scheduled again. |
| `DraftEvent recordResponse(String eventId, String studentId, AttendanceResponse response)` | Only an invitee of a SCHEDULED event. ACCEPTED needs availability for the whole time and no overlapping ACCEPTED event elsewhere. PENDING and DECLINED release the commitment. Repeating the current response returns without a history entry. |
| `List<Student> eligibleStudents(String eventId)` | Invitees who could attend a SCHEDULED event now. This is separate from their responses. |
| `List<DraftEvent> listEvents(EventStatus status, LocalDate date)` | Read-only. `null` means no filter. Ordered by date, then start time, then title. |
| `String rosterCsv(String eventId)` | Roster text with the header `student_id,name,email,response`. Fields with commas, quotes or line breaks are quoted. It changes nothing and does not enter history. |
| `CsvFiles.write(Path path, String content)` | Writes the exported text as UTF-8 and returns the absolute path. I/O failure propagates as `IOException`. |

Choosing a suggestion does not reserve it. Instead of a version counter, `confirmSuggestion` recomputes the rules, so it never trusts displayed counts. Suggestions are not saved. Eligibility (availability covers the whole interval and no overlapping ACCEPTED attendance at another SCHEDULED event) lives in `Eligibility` and is shared by suggestions and response entry. Ranking and half-open conflict rules are in [requirements](requirements.md#later-release-acceptance).

### P2 reversible operations

| Signature | Contract |
| --- | --- |
| `boolean canUndo()` and `boolean canRedo()` | Whether the history has an entry to reverse or reapply. |
| `String undo()` | Restores the complete previous state, including related reservations and responses, moves the entry to redo and returns its description. An empty history is rejected. |
| `String redo()` | Reapplies the entry's original result and returns its description. An empty redo list is rejected. |

`CommandHistory` keeps the latest 50 successful changes (the brief requires at least 20). A new successful change after an undo clears redo. A change that is rejected, a view, an export, a declined confirmation and a repeated response are not recorded. `loadSeed` clears the history. Saving after an undo writes the restored state. History is for the current session only and starts empty after a restart.

### Planned P3 operations

| Signature | Contract |
| --- | --- |
| `RoomClosure addClosure(String roomId, LocalDate date, LocalTime start, LocalTime end)` | Validate the room and interval; reject an exact duplicate. Overlapping closures are allowed and act as their union. |
| `void removeClosure(String closureId)` | Remove one known closure and recompute affected-event flags. |
| `List<Event> affectedEvents()` | Scheduled plans intersecting a current closure, retaining their current reservations and responses. |
| `ReplacementPreview previewReplacement(String eventId, Suggestion proposal)` | Read-only old/new plan, eligible students, students losing eligibility and responses that would reset. Ignore only this event's own current commitments while evaluating alternatives; exclude its identical plan. |
| `Event confirmReplacement(ReplacementPreview preview)` | Revalidate and atomically replace plan/reservation plus history. Changed date/time resets every response to PENDING; a room-only change preserves responses. Failure changes nothing. |

P3 storage adds an explicit format version, closures and rescheduling history. Load valid P2 data without manual changes, retain IDs/responses, and initialize new collections empty. Back up the original before the first migrated save. Migration errors must not overwrite it. Undo/redo restores the complete prior plan, responses and history; a restored plan may still need replanning under existing closures.

## Architecture decisions

### ADR 001 Separate the CLI from application rules

#### Status

Accepted and implemented in P1.

#### Context

We needed to test the rules without running the CLI. Keeping the rules inside menus would also make them harder to reuse when adding scheduling.

#### Alternatives

| Option | Tradeoff |
| --- | --- |
| Put everything in the CLI | Fewer initial classes, but rules, storage and prompts become coupled. |
| Let menus edit shared lists | Easy to start; invalid or partial updates can leak into current state. |
| Use an application service with validated domain snapshots | More explicit boundaries, but operations can be tested and reused without the UI. |

#### Decision

We put input/output in `ConsoleApp`, operations in `CampusPlanService`, validation in the domain records and `AppState`, and file access behind `Storage`. Menus pass complete inputs to the service. We update the state only after the replacement passes validation.

Inject a `Clock` for the current/future-date policy. Keep that policy at the service boundary so historical JSON can still load; use fixed clocks in tests.

#### Consequences

The CLI can change its layout without changing the rules. Invalid edits leave existing state untouched, and service tests do not need menu input. We must keep prompts and domain errors consistent and avoid duplicating business operations in the CLI.

#### Validation

`CampusPlanServiceTest` covers operations and state preservation through test storage. `ConsoleAppTest` covers delegation and end-to-end forms. `PastDateTest` covers deterministic dates and historical reloads. [PR #14](https://github.com/micobenissa/SENG-300-PROJECT/pull/14) connects the domain and storage; [PR #15](https://github.com/micobenissa/SENG-300-PROJECT/pull/15) adds the CLI.

### ADR 002 Preserve valid state when storage fails

#### Status

Accepted and implemented in P1. Commit `40d35ac` adds the fractional-number regression fix.

#### Context

We needed records to survive a restart. A missing file should start empty, but a corrupt file should show an error. A failed save must keep the previous valid file and let the user retry.

#### Alternatives

| Option | Tradeoff |
| --- | --- |
| Write directly over the destination | Simple, but a partial write can destroy the valid save. |
| Replace bad input with empty state | Makes startup appear successful while hiding lost/corrupt data. |
| Use a storage interface and atomic replacement | Adds a temporary file and explicit errors; protects the old save. |

#### Decision

We use `Storage` with two implementations: `InMemoryStorage` for tests and `JsonStorage` for files. Jackson and its Java-time module read and write our UTF-8 JSON.

Missing storage returns empty state. Invalid JSON, references or domain values produce a clear load error. Reject trailing tokens, duplicate properties, invalid null integer values and fractional tokens for integer fields.

On save, validate an existing file, write a temporary file in the same directory, then atomically replace the destination. If atomic replacement is unsupported or fails, report the error rather than falling back to a riskier write. Keep unsaved state in memory and remove temporary output.

#### Consequences

Normal restart preserves IDs and relationships. Corrupt files remain available for recovery, and a failed save can be retried. A filesystem must support atomic replacement; there is no multi-writer conflict management because concurrent users are outside scope. The README must explain backups and custom data paths.

#### Failure found and fixed

Disabling general scalar coercion did not stop Jackson from converting `180.9` to integer `180` before domain validation. Capacity `100.9` and attendance above the invited count had the same problem. We disabled `ACCEPT_FLOAT_AS_INT` and added three regression cases checking load/save rejection and unchanged file bytes.

`JsonStorageTest.fractionalIntegersAreRejectedWithoutOverwritingStorage` covers the fix. Our original persistence work is in [PR #14](https://github.com/micobenissa/SENG-300-PROJECT/pull/14).

#### Validation

`JsonStorageTest` checks UTF-8 round trips, IDs, invalid data, corrupt-file protection and simulated failed atomic replacement. `ConsoleAppTest` checks that a failed save leaves changes in memory. Independent packaged-JAR checks also forced a real Windows file-replacement failure and verified the previous file remained intact.

### ADR 003 Command for undo and redo and Strategy rules for scheduling

#### Status

Accepted and implemented in P2. In P3 we will review it against the closure and rescheduling changes.

#### Context

P2 must undo and redo complete operations, including the related reservation and responses. It must also decide which rooms and times are valid, and explain each rejection with counts that do not overlap. P3 will add closures and rescheduling without relaxing either requirement.

#### Command for undo and redo

**Problem:** undo must restore the event, its room reservation and its responses together, and a new change must clear redo.

**Participants and files:** `Command` (interface), `StateChangeCommand` (a command holding the validated state before and after one change) and `CommandHistory` (the undo and redo stacks), all in `application/history`. `CampusPlanService.commit` creates a command for every successful change and installs the state the history returns.

```mermaid
classDiagram
    class CampusPlanService {
        -commit(description, next)
    }
    class CommandHistory {
        +execute(command, current) AppState
        +undo() AppState
        +redo() AppState
    }
    class Command {
        <<interface>>
        +description() String
        +execute(current) AppState
        +undo() AppState
        +redo() AppState
    }
    class StateChangeCommand {
        -before
        -after
    }
    CampusPlanService --> CommandHistory
    CommandHistory o-- Command
    Command <|.. StateChangeCommand
```

The service builds and validates the complete next state before creating the command, so a rejected change never reaches the history. The command remembers the state before and after, so one undo restores every related part, and redo reuses the original result so generated IDs stay the same. The history keeps the latest 50 changes and clears redo on a new change. Exports, failed forms, declined confirmations and seed loading add nothing.

**Benefit:** one undo restores the full state, and each entry has a description for messages such as "Undid: Create draft Study group". **Cost:** every entry keeps two state references (cheap, because `AppState` is immutable), and all changes must go through `commit`. **Simpler alternative:** a plain stack of previous states would also work. We chose Command because each change has a name and a uniform execute, undo and redo interface that P3 rescheduling can extend. Because our commands only wrap snapshots, the pattern is thin here.

**Tests:** `CommandHistoryTest` (run, undo, redo, clear, failure, capacity) and `UndoRedoTest` (undo after scheduling restores the room and responses together, redo keeps IDs, a new change clears redo, failures and exports are skipped, 20+ changes reverse, saving after undo persists the restored state).

#### Strategy for scheduling rules

**Problem:** a candidate room and time must pass several independent checks in a fixed order, and each rejection needs a reason that can be counted. P3 adds a closure check.

**Participants and files:** `CandidateRule` (the strategy interface) with `RoomCapacityRule`, `RoomFeaturesRule`, `RoomFreeRule` and `MinimumAttendanceRule`, used by `SuggestionEngine`, all in `application/scheduling`. `PlanningContext` gives the rules the event, state and eligibility. P1 room filtering stays a direct service predicate and is not claimed as this pattern.

```mermaid
classDiagram
    class SuggestionEngine {
        -rules
        +suggest(state, event) SuggestionResult
        +rejection(state, event, candidate) Optional
    }
    class CandidateRule {
        <<interface>>
        +name() String
        +kind() Kind
        +check(candidate, context) Optional
    }
    class RoomCapacityRule
    class RoomFeaturesRule
    class RoomFreeRule
    class MinimumAttendanceRule
    SuggestionEngine o-- CandidateRule
    CandidateRule <|.. RoomCapacityRule
    CandidateRule <|.. RoomFeaturesRule
    CandidateRule <|.. RoomFreeRule
    CandidateRule <|.. MinimumAttendanceRule
```

The engine lists every 30-minute start in the date window and opening hours for every room. Each candidate runs through the ordered rules and stops at the first rejection. The room rules come first, so each rejected candidate is counted once, under the first rule it failed, and the room and attendance counts never overlap. Survivors are ranked by eligible count, date/time, unused seats and room ID. `confirmSuggestion` calls the same rules through `SuggestionEngine.rejection`, so the list and the confirmation cannot disagree.

**Benefit:** each rule gives its own reason, can be tested alone, and P3 adds a `RoomClosedRule` to the list without changing the engine. **Cost:** a few small classes. **Simpler alternative:** one long method with an if-chain, which would mix the rules and make reasons and counts harder to keep apart. Ranking is a plain comparator because the order is fixed and not something we swap.

**Tests:** `SuggestionEngineTest` covers the section 3 examples (five of six eligible, minimum above the eligible count, a room too small, adjacent and overlapping reservations, a student already accepted elsewhere), the tie-break order, repeated searches, the top-five limit, non-overlapping rejection counts and the first failing rule. `SchedulingServiceTest` covers stale confirmation.

#### Consequences and review

Both patterns sit inside the application layer, so the CLI and storage changed very little. In P3 we will review this decision against the closure and rescheduling changes and record what changed.
