# P3 change-impact analysis

This covers the two change requests issued after P2: CR-01 (room closures, affected events and migration) and CR-02 (preview and confirm a replacement plan). It lists what each one touches, the revised acceptance criteria, the migration approach and the decisions we changed.

## Summary

| | CR-01 | CR-02 |
| --- | --- | --- |
| New data | Closures for a room, date and time. A format version in the save file. | A read-only rescheduling history. |
| New behaviour | Flag scheduled events that overlap a closure. Block new bookings of a closed room and new acceptances for a flagged event. Load P2 files and back them up before the first save. | Offer alternatives for a scheduled event, preview the effect, confirm with revalidation, reset or keep responses, undo and redo the whole change. |
| Requirement | FR-09 | FR-10 |
| Layers touched | Domain, scheduling rules, service, storage, CLI | Domain, scheduling engine, service, CLI |
| Existing behaviour that changes | Suggestions and booking skip closed rooms. ACCEPTED is rejected for a flagged event. The save file gains a version and two collections. | A scheduled event's room and time can now change (in P2 they were fixed). |

## Impact by file

| File | Change | Why | Risk |
| --- | --- | --- | --- |
| `domain/RoomClosure.java` (new) | Record with the availability interval rules, `overlaps` and `samePeriod`. | CR-01 data. | Low. New file. |
| `domain/RescheduleRecord.java` (new) | Record holding the old plan, old responses and new plan. | CR-02 history. | Low. New file. |
| `domain/AppState.java` | Two new lists, their validation, `needsReplan`, `closuresAffecting`, `roomClosed`, `historyOf`. The four-list constructor is kept. | Closures and history must be saved, validated and undone with everything else. | Medium. Every test builds an `AppState`; keeping the old constructor means none of them had to change. |
| `domain/DraftEvent.java` | `movedTo(room, date, start)`. | The response reset rule belongs with the event. | Low. One new method; no field changed. |
| `application/scheduling/RoomOpenRule.java` (new) | A fifth `CandidateRule`. | Closures block new scheduling. | Low. The engine already takes a list of rules. |
| `application/scheduling/SuggestionEngine.java` | `standard()` includes the new rule. `suggestReplacements` skips the current plan. | CR-02 alternatives exclude the current room and time. | Medium. The rejection counts must still add up; covered by `RoomOpenRuleTest`. |
| `application/ReplacementPreview.java`, `ReplacementPlanner.java` (new) | The preview data and the code that works out eligibility, lost eligibility and response resets. | CR-02 preview. | Low. Read-only. |
| `application/CampusPlanService.java` | Closure operations, replacement operations, the ACCEPTED block for flagged events, `lastBackup`. `confirmSuggestion` shares its candidate check with the preview. | The service is where every rule is enforced. | High. Most P2 operations live here. All P1 and P2 service and CLI tests still pass. |
| `persistence/JsonStorage.java` | Version field, migration on load, backup before the first migrated save. | CR-01 migration. | High. A mistake here loses data. Covered by `MigrationTest` with real files. |
| `persistence/Storage.java` | Default method `lastBackup()`. | Lets the CLI report the backup without knowing the storage type. | Low. `InMemoryStorage` needs no change. |
| `cli/ConsoleApp.java`, `Main.java` | Room closures menu, Reschedule, Rescheduling history, the NEEDS_REPLAN marker on lists and details, the migration notice. | Every workflow must run through the interface. | Medium. Menu numbers 1-6 under Scheduling are unchanged, so the P2 demo steps still work. |
| `sample-data/p3-sample.json` (new) | A P3 save with closures, a moved event and its history. | Demo and tests. `p2-sample.json` is unchanged. | Low. |

Not changed: `Student`, `Room`, `Availability`, `Eligibility`, `PlanningContext`, the four P2 rules, `RosterCsv`, `CsvFiles`, `InMemoryStorage`, `CommandHistory`, `StateChangeCommand`, `Command`.

## Requirements that needed a decision

| Question the change requests left open | Decision |
| --- | --- |
| Is NEEDS_REPLAN a status? | No. The brief says the status stays SCHEDULED and the flag is derived from current closures. We compute it. |
| Can a closure be added over an existing reservation? | Yes. That is how an event becomes affected. The state allows it and flags the event. |
| Does a closure block DECLINED or PENDING? | No. Only new ACCEPTED responses. Existing responses stay recorded. |
| Must a closure date be today or later? | No. Closures follow the interval rules only. |
| What makes a preview stale? | Anything that changes what the preview showed: the proposal no longer passing the rules, or a different old plan, eligible list, lost-eligibility list or reset list. |
| What is saved in the history? | The old room, date, start, end and all responses at that moment, plus the new room, date, start and end. |
| What counts as "the first migrated save"? | The first save while the file on disk still has no version. After that the file is in the new format. |

## Revised acceptance criteria

P1 and P2 criteria AC-01 to AC-15 are unchanged except where a closure now applies:

- AC-09 and AC-10 (suggestions): a closed room is one more room rejection. The counts still add up to the candidates checked.
- AC-11 (stale suggestion): a room closed after the suggestion was shown also makes it stale.
- AC-13 (acceptance): ACCEPTED is also rejected while the event is flagged.
- AC-06 and AC-07 (storage): the saved file has a version and two more collections. Missing and corrupt handling is the same.

New criteria AC-16 to AC-30 are in [requirements.md](requirements.md#p3-acceptance-criteria). AC-16 to AC-22 cover CR-01, AC-23 to AC-29 cover CR-02 and AC-30 is the integrated flow for FR-11.

## Migration approach

1. **Detect.** A save file with no `version` field is a P1 or P2 file. P3 writes `"version": 3`.
2. **Load without writing.** Read the JSON, add empty `closures` and `reschedulingHistory` in memory, and build the state through the normal domain constructors. IDs, responses, rooms and times are read exactly as stored. The file is not touched.
3. **Tell the organizer.** On startup the app says the file is in the earlier format and what the backup will be called.
4. **Back up, then save.** The first save copies the original to `<file>.p2-backup` (or `-2`, `-3` if that name exists) and then replaces the file atomically with the new format.
5. **Fail safe.** If the P2 file cannot be read or breaks a rule, loading fails with the reason and the file is unchanged. If the backup cannot be written, the save stops and the original stays. If the replacement fails after the backup, the original is still in place and the backup is an extra copy.
6. **Stay strict afterwards.** A versioned file must contain both collections. A version other than 3 is rejected.

Tested with the real `sample-data/p2-sample.json`, which has not been edited since P2.

## Decisions revised

| Decision | P2 position | P3 revision |
| --- | --- | --- |
| [ADR 002](design.md#p3-revision-for-cr-01) storage | `JsonStorage` writes the state record directly and did not change in P2. | `JsonStorage` owns a format version, migrates earlier files on load and backs up before the first migrated save. |
| [ADR 003](design.md#adr-003-command-for-undo-and-redo-and-strategy-rules-for-scheduling) patterns | Planned a closure rule and expected undo to cover rescheduling. | Confirmed: `RoomOpenRule` was added as a strategy, and a move is one command. One thing was not a rule: skipping the current plan in replacement suggestions. |
| [ADR 004](design.md#adr-004-derive-needs_replan-and-keep-rescheduling-history-in-the-state) (new) | Not decided. | Derive the flag; keep closures and history in `AppState`. |
| Planning fields after scheduling | "Once scheduled, its planning fields stay fixed in P2." | The room and time can change through a confirmed replacement. Title, invitees, duration, features, minimum and window are still fixed. |

## Regression risk and how we checked it

- All P1 and P2 tests run unchanged except one assertion on the menu title (`CampusPlan | P2` became `P3`).
- The P2 sample file is loaded by `MigrationTest`, `ClosureRestartTest` and `ClosureConsoleTest`.
- NFR-03 still passes with five rules in the engine.
- Each step of the P3 work was built and tested on its own in merge order; ensured that tests were performed correctly and without error before each merge into main.