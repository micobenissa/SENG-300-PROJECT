# CampusPlan design

We split CampusPlan into the CLI, application service, domain classes and storage. The CLI collects input and shows results. The service and domain classes check the rules.

The diagrams show our P3 code: the P2 baseline plus room closures, the versioned save format and replacement plans.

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

P3 keeps the same layers. Closures and the rescheduling history are new collections inside `AppState`. The closure check is one more `CandidateRule`. `ReplacementPlanner` works out what a move means for the participants, and the service turns a confirmed move into one command. `JsonStorage` gained a format version, migration of P1/P2 files and the backup before the first migrated save. Nothing in P3 made the CLI check a rule or made the domain depend on storage. The [change-impact analysis](change_impact.md) lists every file the two change requests touched.

## Whole-system class diagram

`AppState` contains students, rooms, availability and events. `DraftEvent` keeps its P1 name and now covers the whole life of an event: it is a DRAFT, then SCHEDULED in a room, or CANCELLED. P3 added `RoomClosure` and `RescheduleRecord` collections to the state. Full operation signatures are in our [interface contracts](#interface-contracts).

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
        +addClosure() RoomClosure
        +removeClosure(closureId) RoomClosure
        +eventsNeedingReplan() List
        +replacementSuggestions(eventId) SuggestionResult
        +previewReplacement() ReplacementPreview
        +confirmReplacement(preview) DraftEvent
        +reschedulingHistory(eventId) List
        +undo() String
        +redo() String
        +save()
    }
    class ReplacementPlanner {
        +preview(state, event, room, date, start) ReplacementPreview
    }
    class ReplacementPreview {
        +oldRoom
        +newRoom
        +eligible
        +losingEligibility
        +responsesToReset
        +timeChanged() boolean
    }
    class RoomOpenRule
    class SuggestionEngine {
        +suggest(state, event) SuggestionResult
        +suggestReplacements(state, event) SuggestionResult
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
        +FORMAT_VERSION = 3
        +load() AppState
        +save(state)
        +usesEarlierFormat() boolean
        +lastBackup() Optional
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
        +closures
        +reschedulingHistory
        +needsReplan(event) boolean
        +closuresAffecting(event) List
        +roomClosed() boolean
        +historyOf(eventId) List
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
        +movedTo() DraftEvent
        +overlaps() boolean
    }
    class RoomClosure {
        +id
        +roomId
        +date
        +start
        +end
        +overlaps() boolean
        +samePeriod() boolean
    }
    class RescheduleRecord {
        +eventId
        +old room, date, start, end
        +oldResponses
        +new room, date, start, end
        +timeChanged() boolean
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
    AppState "1" *-- "0..*" RoomClosure
    AppState "1" *-- "0..*" RescheduleRecord
    RescheduleRecord ..> DraftEvent : eventId
    CandidateRule <|.. RoomOpenRule
    RoomOpenRule ..> RoomClosure
    CampusPlanService ..> ReplacementPlanner
    ReplacementPlanner ..> ReplacementPreview
    ReplacementPlanner ..> Eligibility
```

Rooms also use the `Feature` enum: WHITEBOARD, PROJECTOR and ACCESSIBLE. `EventStatus` is DRAFT, SCHEDULED or CANCELLED and `AttendanceResponse` is PENDING, ACCEPTED or DECLINED.

## State and validation

We use records and copied collections so callers cannot change saved state through a returned list. Each service edit builds and validates a replacement before updating `state`. `AppState` checks duplicate IDs, emails and references, then merges availability for each student and date. If validation fails, the old state stays unchanged.

We use String IDs for both generated UUIDs and sample IDs such as `S1`. Edits keep the same ID. The CLI converts selected list numbers into these IDs. We fixed an earlier ID type mismatch in [PR #11](https://github.com/micobenissa/SENG-300-PROJECT/pull/11#issuecomment-6404010443).

The current/future-date policy is in the service, using an injected `Clock`. Putting it in record constructors would make a valid saved record stop loading as it ages. Tests use fixed clocks; production uses the computer's local date.

`AppState` also checks the schedule, so no state the app can hold or load is inconsistent. It rejects two scheduled events that overlap in the same room, a student who accepted two overlapping events, a student who accepted an event without availability for all of it, and a scheduled event in an unknown room. A saved file with such a conflict is reported as corrupt instead of loaded.

Every change goes through `CampusPlanService.commit`. It builds the complete replacement state first, so validation runs before anything is recorded. Only then is the change added to the undo history and installed as the current state.

P3 adds two collections to `AppState`. Closures must refer to a known room and have unique IDs, and the same room, date, start and end cannot be recorded twice. Closures may overlap each other and may overlap an existing reservation: that is how an event becomes flagged, so the state must allow it. Each rescheduling-history entry must refer to a known event and known rooms. The NEEDS_REPLAN flag is not a field. `AppState.needsReplan(event)` works it out from the closures each time, which is why undo, closure removal, cancellation and a restart can never leave a stale flag ([ADR 004](#adr-004-derive-needs_replan-and-keep-rescheduling-history-in-the-state)).

A move is built as one replacement state: the event with its new room and time (and reset or kept responses) plus the new history entry. `commit` then installs both together, so there is no moment when the reservation moved but the history did not.

## Persistence and errors

`JsonStorage` reads/writes UTF-8 JSON and validates loaded data through the domain constructors. It rejects duplicate JSON properties, trailing content, null integer fields and fractional numbers for integer fields. Missing files return empty state; corrupt files report an `IOException` and remain unchanged.

A save validates an existing file, writes a temporary file beside it, and uses atomic replacement. If replacement fails, the previous file stays intact and temporary output is cleaned up. The service keeps completed changes in memory. The CLI reports the failure and keeps its unsaved reminder.

From P3 a saved file starts with `"version": 3` and includes `closures` and `reschedulingHistory`. A file with no version is a P1/P2 file. `JsonStorage` loads it unchanged, adds the two empty collections in memory and remembers nothing else: the file on disk is only rewritten by a save. That first save copies the original to `<file>.p2-backup` before the atomic replacement. If the copy fails the save stops and the original is untouched. An existing backup is never overwritten. A version other than 3 is rejected. A P2 file that breaks a domain rule fails to load with "migration from the earlier format failed" and stays as it was ([ADR 002](#p3-revision-for-cr-01)).

`IllegalArgumentException` represents invalid input/references. `IOException` represents load/save failure. Startup stops for corrupt storage; recoverable menu errors return to the main menu. Viewing and failed forms do not mark a successful mutation.

## Design patterns

We use two patterns in our own code. **Command** makes each user change undoable and redoable as one operation. **Strategy** turns each scheduling rule into a small object, so the engine can explain and count rejections. P3 added the closure rule (`RoomOpenRule`) as one more strategy without changing how the engine filters, counts or ranks.

[ADR 003](#adr-003-command-for-undo-and-redo-and-strategy-rules-for-scheduling) explains the classes, tradeoffs, alternatives and tests for both patterns. The [pattern catalogue](pattern_catalogue.md) gives the source files and diagrams.

## Interface contracts

The P1, P2 and P3 signatures match `CampusPlanService`, `ReplacementPlanner` and `Storage` as delivered.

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

The constructor checks the rest: the date is inside the event's window, times are within 08:00-22:00 on 30-minute boundaries, and the length equals the duration. A draft's responses must all be PENDING. Once scheduled, responses can change. A CANCELLED event keeps its record and responses. P3 did not add NEEDS_REPLAN as a status because it is derived from closures. P3 added `movedTo(room, date, start)`, which keeps the responses for a room-only move and resets them all to PENDING when the date or start time changes.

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

### P3 closure operations

| Signature | Result and validation contract |
| --- | --- |
| `RoomClosure addClosure(String roomId, LocalDate date, LocalTime start, LocalTime end)` | The room must exist. The interval follows the availability rules: start before end, within 08:00-22:00, 30-minute boundaries. An exact duplicate for the room is rejected. An overlapping closure is accepted. Returns the closure with a generated ID. Existing events are not changed. One undoable step. |
| `RoomClosure removeClosure(String closureId)` | Removes one known closure. An unknown ID is rejected. One undoable step. |
| `List<RoomClosure> closures()` | Read-only, ordered by date, start, end, then room. |
| `boolean needsReplan(String eventId)` | True when the event is SCHEDULED and a current closure of its room overlaps its time. Derived on every call. |
| `List<RoomClosure> closuresAffecting(String eventId)` | The closures that cause the flag. Empty for drafts and cancelled events. |
| `List<DraftEvent> eventsNeedingReplan()` | SCHEDULED events that are flagged, in event-list order. They keep their room, time and responses. |

Closures also change two P2 operations. `suggestions` and `confirmSuggestion` run `RoomOpenRule`, so a closed room is not offered and cannot be booked; the rejection is counted with the room constraints. `recordResponse` rejects ACCEPTED for a flagged event and names the closed room. DECLINED and PENDING are unaffected.

### P3 replacement operations

| Signature | Result and validation contract |
| --- | --- |
| `SuggestionResult replacementSuggestions(String eventId)` | Read-only. The event must be SCHEDULED. Same candidates, rules and ranking as `suggestions`, using the event's original invitees, duration, features, minimum attendance and date window. The current room and start time is skipped. The event's own reservation and its own ACCEPTED responses are ignored; every other reservation, acceptance and closure applies. When empty, the result carries the room and attendance rejection counts. |
| `ReplacementPreview previewReplacement(String eventId, String roomId, LocalDate date, LocalTime start)` | Read-only. Rejects a draft or cancelled event, an unknown room, a time outside the window or opening hours, the current room and time, and any candidate the rules reject (with the first reason). Returns the old and new room and time, the invitees who can attend the new plan, the invitees who could attend the old plan but not the new one, and the non-PENDING responses that would reset (none when only the room changes). |
| `DraftEvent confirmReplacement(ReplacementPreview preview)` | Works the preview out again from the current state. If the proposal is now invalid, or the fresh preview differs from the one given, it is rejected and nothing changes. Otherwise one commit replaces the event (`movedTo`) and appends a `RescheduleRecord` with the old room, time and responses. One undo restores all of it. |
| `List<RescheduleRecord> reschedulingHistory(String eventId)` | Read-only, oldest first. The list and each entry's response map are unmodifiable. There is no operation that edits or removes an entry. |
| `ReplacementPlanner.preview(AppState, DraftEvent, Room, LocalDate, LocalTime)` | Package-private helper used by the service. It only reads the state and builds the participant part of the preview. It rejects an unscheduled event and an unchanged plan. Room validity is checked by the rules, not here. |

Cancelling a preview is simply not calling `confirmReplacement`, so it cannot change data. A plan restored by undo is flagged again if a closure still overlaps it, because the flag is derived.

### P3 storage contract

`Storage` gained one default method, `Optional<Path> lastBackup()`, which is empty for every storage except a `JsonStorage` whose last save migrated a P1/P2 file. `load()` still returns a complete valid state or throws. `JsonStorage.usesEarlierFormat()` lets `Main` tell the organizer before anything is written. `save()` either completes (after making the backup when one is needed) or throws with the previous file intact.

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

Accepted and implemented in P1. Commit `40d35ac` adds the fractional-number regression fix. **Revised in P3** for CR-01: see [P3 revision for CR-01](#p3-revision-for-cr-01) below.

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

#### P3 revision for CR-01

**What changed in the request.** CR-01 adds closures and rescheduling history to the saved data, asks for a format version, and requires a valid P2 file to load without manual edits, keep its IDs and responses, be backed up before the first migrated save, and never be overwritten when migration fails.

**Why the P1 decision was not enough.** In P1 and P2 the JSON was the `AppState` record written directly, and the P2 changelog recorded that `JsonStorage` did not change. That worked while new fields were optional. A P2 file has no `closures` or `reschedulingHistory`, and our state rejects missing collections, so the P2 loader could not read old files once the state grew. There was also no way to tell an old file from a damaged new one.

| Option | Tradeoff |
| --- | --- |
| Make the new collections optional in `AppState` | No storage change, but a new-format file that lost its closures would load silently as "no closures". The domain would also carry a storage concern. |
| A separate one-time converter tool | Keeps `JsonStorage` simple, but the brief wants the app to load a P2 file without manual steps. |
| Rewrite the file as soon as it is loaded | Simple, but it changes a file the user only opened, and a failure at that point risks the original. |
| Version field, migrate in memory on load, back up on the first save | More code in `JsonStorage` and one more failure path to test. The original is only ever copied, and only replaced by the same atomic step as before. |

**Revised decision.** `JsonStorage` now reads the JSON as a tree first. No `version` field means a P1/P2 file: it adds empty `closures` and `reschedulingHistory` and builds the state through the same domain constructors, so every existing check still runs and IDs and responses are untouched. `version: 3` is read as it is and must contain both collections. Any other version is an error. Loading never writes. `save` checks whether the file on disk is still in the earlier format; if so it copies it to `<file>.p2-backup` (or the next free `-2`, `-3` name) before the atomic replacement, and stops if the copy fails. The rest of ADR 002 (temporary file, atomic replacement, no fallback write, errors instead of empty state) is unchanged.

**Consequences.** `AppState` stays strict and knows nothing about versions. A P2 user loses nothing and gets a copy of their original. The backup needs disk space and one more file beside the data file, which the README explains. A future format change has a clear place to add a migration step: the version switch in `JsonStorage.read`.

**Validation.** `MigrationTest` loads the unchanged `sample-data/p2-sample.json`, checks IDs, responses and empty new collections, checks the file is not modified by loading, compares the backup byte for byte, checks only one backup is made, that an existing backup is kept, that a failed backup or failed replacement leaves the original, that broken P2 files and unknown versions are rejected unchanged, and that P1 files still load. `ClosureRestartTest` saves closures, a moved event, responses and history from a migrated file and reads them back. `ClosureConsoleTest` checks the menu reports the backup path.

### ADR 003 Command for undo and redo and Strategy rules for scheduling

#### Status

Accepted and implemented in P2. In P3 we will review it against the closure and rescheduling changes.

#### Context

P2 must undo and redo complete operations, including the related reservation and responses. It must also decide which rooms and times are valid, and explain each rejection with counts that do not overlap. P3 added closures and rescheduling without relaxing either requirement.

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

**Benefit:** each rule gives its own reason, can be tested alone, and P3 added `RoomOpenRule` to the list without changing how the engine filters, counts or ranks. **Cost:** a few small classes. **Simpler alternative:** one long method with an if-chain, which would mix the rules and make reasons and counts harder to keep apart. Ranking is a plain comparator because the order is fixed and not something we swap.

**Tests:** `SuggestionEngineTest` covers the section 3 examples (five of six eligible, minimum above the eligible count, a room too small, adjacent and overlapping reservations, a student already accepted elsewhere), the tie-break order, repeated searches, the top-five limit, non-overlapping rejection counts and the first failing rule. `SchedulingServiceTest` covers stale confirmation.

#### Consequences and review

Both patterns sit inside the application layer, so the CLI and storage changed very little.

**P3 review.** Both patterns held up under the two change requests.

- *Strategy.* The closure check is `RoomOpenRule`, a fifth `CandidateRule` placed with the other room rules, so its rejections are counted as room constraints and never double-counted with attendance. The engine needed one addition that is not a rule: replacement plans must leave out the event's current room and time, so `suggestReplacements` passes a skip test into the same loop. We did not make this a rule because a skipped candidate is not a rejection and must not appear in the counts.
- *Command.* A move changes the event, its responses and the history. Because `StateChangeCommand` stores whole states, the service builds one state with all three and commits it once. Undo and redo of a move, of adding a closure and of removing one needed no new command class. The cost noted in P2 (two full states per entry) is unchanged and still small for one organizer's data.

`RoomOpenRuleTest`, `ClosureServiceTest` and `ReplacementServiceTest` cover the new rule and the undo and redo of each P3 change.

### ADR 004 Derive NEEDS_REPLAN and keep rescheduling history in the state

#### Status

Accepted and implemented in P3 for CR-01 and CR-02.

#### Context

CR-01 needs every scheduled event that overlaps a closure to be flagged, to stay SCHEDULED, and to lose the flag when the last overlapping closure is removed. CR-02 needs the old plan and responses kept in a read-only history, undone and redone together with the move, and saved across restarts.

#### Alternatives

| Option | Tradeoff |
| --- | --- |
| A `NEEDS_REPLAN` status or a stored boolean on the event | Easy to display. But adding or removing a closure, undo, redo and loading a file would each have to update every affected event, and one missed path leaves a wrong flag. The brief also says the status stays SCHEDULED. |
| Derive the flag from closures when it is needed | Nothing to keep in step. Costs a scan of the closures for each event shown, which is trivial at this size. |
| Keep rescheduling history inside each event | The event record would grow and its equality would include its past. Every `DraftEvent` constructor and test would change. |
| Keep history as a list of entries in `AppState` | One new collection. It is saved, validated and undone with everything else. Looking up one event's history is a filter. |
| Keep history outside the state (a log file) | Would survive independently, but would not undo with the move and would need its own failure handling. |

#### Decision

The flag is derived: `AppState.needsReplan(event)` is true when the event is scheduled and any closure of its room overlaps its half-open interval. Closures and `RescheduleRecord` entries are two lists in `AppState`. A history entry holds the event ID, the old room, date, start, end and responses, and the new room, date, start and end. Entries are only appended, by `confirmReplacement`.

#### Consequences

Undoing a move restores the old plan and removes the history entry in the same step, and the restored plan is flagged again if the closure is still there, with no extra code. Overlapping closures act as their union because any one of them is enough to flag an event or reject a candidate. The save format had to change, which led to the ADR 002 revision. Displaying the flag costs a lookup per event; `SuggestionPerformanceTest` still passes its two-second limit with the closure rule in the engine.

#### Validation

`ClosureStateTest` covers the flag at the interval edges, in another room, for drafts and cancelled events, the union of overlapping closures and the reference checks. `ClosureServiceTest` covers the flag clearing only with the last overlapping closure and after cancellation. `ReplacementServiceTest` covers history order, read-only access, and undo and redo restoring plan, responses and history together. `ClosureRestartTest` covers the flag after a restart.
