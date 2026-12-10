# CampusPlan pattern catalogue (P2, updated for P3)

We use two object-oriented design patterns in our own code. Each entry gives the problem, the participants with their source files, the benefits and costs, a simpler alternative, a small UML diagram and the tests that show the behaviour. The decision is recorded in [ADR 003](design.md#adr-003-command-for-undo-and-redo-and-strategy-rules-for-scheduling).

## 1. Command: undo and redo

**Problem.** A user change can touch several things at once. Booking a suggestion changes the event, reserves a room and keeps the responses. Undo must put all of them back together, and a new change after an undo must clear redo.

**Participants and source files** (all in `src/main/java/campusplan/application/history/` unless noted)

| Role | Class | Responsibility |
| --- | --- | --- |
| Command | `Command.java` | One change that can `execute`, `undo` and `redo`, with a `description`. |
| Concrete command | `StateChangeCommand.java` | Holds the validated state before and after one change. |
| Invoker | `CommandHistory.java` | Undo and redo stacks; runs a command, clears redo, keeps the latest 50. |
| Client | `../CampusPlanService.java` (`commit`) | Builds the next state, wraps it in a command and installs the state the history returns. |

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

**Benefits.** One undo restores every related part of an operation. Redo reuses the original result, so generated IDs do not change. Each entry has a name for messages such as "Undid: Schedule Study group in Cedar 101". Rejected changes never reach the history, because the service validates the whole next state before it creates a command.

**Costs.** Each entry keeps two state references. This is cheap because `AppState` is immutable. Every change must go through `commit`, or it would not be undoable.

**Simpler alternative.** A plain stack of earlier states. It would work as well. We chose Command because each change has a name and a uniform execute/undo/redo interface that P3 rescheduling can reuse. Our commands only wrap snapshots, so the pattern is thin here.

**Tests.** [CommandHistoryTest](../src/test/java/campusplan/application/history/CommandHistoryTest.java): run/undo/redo, a new command clears redo, a failing command is not recorded, capacity, undo before execute. [UndoRedoTest](../src/test/java/campusplan/application/UndoRedoTest.java): undo after scheduling restores the draft and frees the room, redo keeps IDs, a new change clears redo, failures and exports are not recorded, at least 20 operations, saving after undo keeps the restored state.

## 2. Strategy: scheduling rules

**Problem.** A candidate room and time must pass several independent checks in a fixed order. Each rejection needs its own reason, and the counts of room rejections and attendance rejections must not overlap. P3 added one more check, room closures.

**Participants and source files** (all in `src/main/java/campusplan/application/scheduling/`)

| Role | Class | Responsibility |
| --- | --- | --- |
| Strategy | `CandidateRule.java` | One rule: `check(candidate, context)` returns a rejection reason or nothing, and says whether it is a room or attendance rule. |
| Concrete strategies | `RoomCapacityRule`, `RoomFeaturesRule`, `RoomFreeRule`, `RoomOpenRule` (P3), `MinimumAttendanceRule` | The room holds every invitee, has every feature, has no overlapping reservation, is not closed at that time, and enough invitees can attend. |
| Context | `SuggestionEngine.java` | Holds the ordered rules, lists the candidates, stops at the first failing rule, counts rejections and ranks survivors. |
| Supporting | `PlanningContext`, `Candidate`, `Suggestion`, `SuggestionResult` | The data the rules read and the results the engine returns. |

```mermaid
classDiagram
    class SuggestionEngine {
        -rules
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
    class RoomOpenRule
    class MinimumAttendanceRule
    SuggestionEngine o-- CandidateRule
    CandidateRule <|.. RoomOpenRule
    CandidateRule <|.. RoomCapacityRule
    CandidateRule <|.. RoomFeaturesRule
    CandidateRule <|.. RoomFreeRule
    CandidateRule <|.. MinimumAttendanceRule
```

**Benefits.** Each rule gives its own reason and can be tested alone. The room rules come first, so every rejected candidate is counted once, under the first rule it failed, and the two counts add up to the candidates checked. Confirmation calls the same rules through `SuggestionEngine.rejection`, so the suggestion list and the booking check cannot disagree. P3 adds a closure rule to the list without changing the engine.

**Costs.** Five small classes and an interface instead of one method.

**Simpler alternative.** One long method with an if-chain. It would be shorter today, but it would mix the rules together and make reasons and counts harder to keep apart. Ranking is a plain comparator, because its order is fixed by the brief and we do not swap it.

**Tests.** [SuggestionEngineTest](../src/test/java/campusplan/application/scheduling/SuggestionEngineTest.java): the section 3 examples (six invitees with five eligible and minimum four, five eligible with minimum six, a room that holds five for six invitees, adjacent and overlapping reservations, a student who accepted elsewhere), the tie-break order, repeated searches, the top-five limit, non-overlapping rejection counts and the first failing rule. [SchedulingServiceTest](../src/test/java/campusplan/application/SchedulingServiceTest.java): a stale suggestion is rejected at confirmation and nothing changes.

## 3. How the patterns handled the P3 change requests

**Strategy and CR-01.** Closures needed one new class, [RoomOpenRule](../src/main/java/campusplan/application/scheduling/RoomOpenRule.java), and one line in `SuggestionEngine.standard()`. It is a room rule, so a closed room is counted with the room rejections and never with attendance. Booking a draft, previewing a replacement and confirming one all go through `SuggestionEngine.rejection`, so the closure check applies to each of them without being written three times. Overlapping closures act as their union because the rule rejects a candidate as soon as any one closure overlaps it.

**Strategy and CR-02.** Replacement plans reuse the same rules and ranking through `suggestReplacements`. The rules already ignored the event being planned, which is exactly "ignore only this event's own reservation and accepted commitments". The one thing we did not make a rule is leaving out the current room and time: that candidate is skipped, not rejected, so it must not appear in the rejection counts.

**Command and CR-02.** Moving an event changes its reservation and its responses and adds a history entry. The service builds one state containing all three and commits it as one [StateChangeCommand](../src/main/java/campusplan/application/history/StateChangeCommand.java). Undo therefore restores the old plan, the old responses and the history together, and redo reapplies them, with no new command class. Adding and removing a closure are also single commands. A rejected or cancelled preview never reaches `commit`, so it is not an undo step.

**Tests added for the patterns in P3.**

- [RoomOpenRuleTest](../src/test/java/campusplan/application/scheduling/RoomOpenRuleTest.java): a closed room is rejected and counted as a room constraint, half-open edges, the union of overlapping closures, replacements leave out the current plan and ignore only the event's own booking and acceptances.
- [ClosureServiceTest](../src/test/java/campusplan/application/ClosureServiceTest.java): adding and removing a closure can be undone and redone, and failed closures are not undo steps.
- [ReplacementServiceTest](../src/test/java/campusplan/application/ReplacementServiceTest.java): undo restores plan, responses and history as one step, redo reapplies them, a new change after undo clears redo, a failed move is not an undo step, and a plan restored by undo is flagged again.
