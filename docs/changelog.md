# CampusPlan changelog

## P3 (change, harden and deliver)

### Delivered features

Issue numbers below are the P3 checklist items. Replace each with its GitHub issue link once the issues are created.

| Requirement | What changed | Main files | Issue |
| --- | --- | --- | --- |
| FR-09 / CR-01 | Room closures with the availability interval rules. Exact duplicates rejected, overlapping closures kept and treated as their union, closures can be removed. | `domain/RoomClosure.java`, `domain/AppState.java`, `CampusPlanService.java` | P3-1, P3-2, P3-6 |
| FR-09 / CR-01 | Scheduled events that overlap a closure are listed with a derived NEEDS_REPLAN flag. They stay SCHEDULED and keep their room, responses and commitments. The flag clears when the last overlapping closure is removed, or the event is moved or cancelled. | `domain/AppState.java`, `CampusPlanService.java`, `cli/ConsoleApp.java` | P3-2, P3-6, P3-7 |
| FR-09 / CR-01 | A closed room is not suggested and cannot be booked. New ACCEPTED responses are rejected for a flagged event. | `application/scheduling/RoomOpenRule.java`, `SuggestionEngine.java`, `CampusPlanService.java` | P3-4, P3-6 |
| FR-09 / CR-01 | Save files carry `"version": 3`. Unedited P1 and P2 files load with all IDs and responses and empty closures and history. The original is copied to `<file>.p2-backup` before the first save in the new format. Migration and backup failures leave the original in place. | `persistence/JsonStorage.java`, `persistence/Storage.java`, `Main.java` | P3-2, P3-3 |
| FR-10 / CR-02 | Replacement plans for any scheduled event from its original constraints and date window, leaving out the current room and time and ignoring only its own reservation and acceptances. A no-result report when nothing qualifies. | `SuggestionEngine.java`, `CampusPlanService.java` | P3-4, P3-6 |
| FR-10 / CR-02 | A preview with the old and proposed plan, who can attend, who loses eligibility and which responses reset. | `application/ReplacementPlanner.java`, `application/ReplacementPreview.java` | P3-5 |
| FR-10 / CR-02 | Confirmation works the preview out again and rejects a stale one. A changed date or time resets every response to PENDING; a room-only change keeps them. The old plan and responses go into a read-only history. One undo restores plan, responses and history; redo reapplies them. | `CampusPlanService.java`, `domain/DraftEvent.java`, `domain/RescheduleRecord.java` | P3-2, P3-6 |
| FR-11 | Scheduling menu options 7 (Room closures), 8 (Reschedule an event) and 9 (Rescheduling history). NEEDS_REPLAN on the main menu, event lists and details. Migration and backup messages. | `cli/ConsoleApp.java`, `Main.java` | P3-7 |
| Data | `sample-data/p3-sample.json`: a P3 save with four closures, one moved event with its history, and that event flagged again. `p2-sample.json` is unchanged. | `sample-data/p3-sample.json` | P3-3 |
| Tests | 85 new tests for P3, plus the 20 extra `RoomTest` cases from the P1 feedback that were still missing on `main`. 299 in total. | `src/test/java/...` | P3-1 to P3-7 |

### Resolved defects and carried-over items

| Item | Fix | Regression test |
| --- | --- | --- |
| The expanded `RoomTest` (21 cases, issue [#25](https://github.com/micobenissa/SENG-300-PROJECT/issues/25)) never reached `main`, so the P2 total was 194 instead of 214. | Added with P3-1. | `RoomTest` |
| The P2 `p2` tag was not pushed. | Tag the last P2 merge (`32018fb`) before merging P3 work. See the checklist. | n/a |

Add each defect found during P3 integration here, with its issue and the test that covers it.

### Design changes

- **Storage is versioned.** `JsonStorage` now reads a tree, checks `version`, migrates earlier files in memory and backs up before the first migrated save. This revises [ADR 002](design.md#p3-revision-for-cr-01). In P2 this file was listed under "Not changed".
- **The state has two more collections.** `closures` and `reschedulingHistory`. The four-list `AppState` constructor is kept so P1 and P2 code and tests still compile.
- **NEEDS_REPLAN is derived.** It is never stored and is not an `EventStatus`. See [ADR 004](design.md#adr-004-derive-needs_replan-and-keep-rescheduling-history-in-the-state).
- **A fifth scheduling rule.** `RoomOpenRule` joins the room rules. The engine also gained `suggestReplacements`.
- **A scheduled event can move.** `DraftEvent.movedTo` replaces the P2 rule that the room and time were fixed once scheduled. The planning fields are still fixed.
- **Stale previews.** Confirmation compares the given preview with a fresh one instead of keeping a version counter, the same approach as stale suggestions in P2.
- **Behaviour that changed.** `suggestions` and `confirmSuggestion` reject closed rooms. `recordResponse` rejects ACCEPTED for a flagged event. The main menu title is `CampusPlan | P3`.
- **Documents.** Requirements (UC-07 to UC-09, AC-16 to AC-30), design (diagram, contracts, ADR 002 revision, ADR 003 review, ADR 004), pattern catalogue, plan, traceability, README user guide, test report, and the new [change-impact analysis](change_impact.md).

### Not changed

`Student`, `Room`, `Availability`, `Eligibility`, `PlanningContext`, the four P2 scheduling rules, `RosterCsv`, `CsvFiles`, `InMemoryStorage` and the three history classes.

## P2 (build and integrate)

### Delivered features

| Requirement | What changed | Main files | Issue |
| --- | --- | --- | --- |
| FR-04 | Top five scheduling suggestions with eligible and ineligible names, reasons, ranking and a no-result report with separate room and attendance counts. | `application/scheduling/*`, `domain/Eligibility.java` | [#25](https://github.com/micobenissa/SENG-300-PROJECT/issues/25), [#21](https://github.com/micobenissa/SENG-300-PROJECT/issues/21) |
| FR-05 | Booking a suggestion revalidates it and reserves the room. Cancelling needs confirmation, frees the room and keeps the record and responses. | `CampusPlanService.java`, `domain/DraftEvent.java`, `domain/AppState.java` | [#31](https://github.com/micobenissa/SENG-300-PROJECT/issues/31), [#29](https://github.com/micobenissa/SENG-300-PROJECT/issues/29) |
| FR-06 | Record PENDING, ACCEPTED and DECLINED. Reject overlapping acceptances and availability edits that would break an accepted response. | `CampusPlanService.java`, `domain/Eligibility.java` | [#31](https://github.com/micobenissa/SENG-300-PROJECT/issues/31), [#21](https://github.com/micobenissa/SENG-300-PROJECT/issues/21) |
| FR-07 | List events by status and date. Export a roster as UTF-8 CSV with correct quoting. | `CampusPlanService.java`, `application/RosterCsv.java`, `persistence/CsvFiles.java` | [#22](https://github.com/micobenissa/SENG-300-PROJECT/issues/22), [#31](https://github.com/micobenissa/SENG-300-PROJECT/issues/31) |
| FR-08 | Undo and redo with Command objects. At least 20 steps; failures and exports are not recorded; a new change clears redo. | `application/history/*`, `CampusPlanService.java` | [#31](https://github.com/micobenissa/SENG-300-PROJECT/issues/31) |
| CLI | Scheduling menu (7), Undo (8) and Redo (9). | `cli/ConsoleApp.java` | [#32](https://github.com/micobenissa/SENG-300-PROJECT/issues/32) |
| Data | P2 sample file with one scheduled event, kept for P3 migration tests. | `sample-data/p2-sample.json` | [#30](https://github.com/micobenissa/SENG-300-PROJECT/issues/30) |
| Tests | 70 new tests, including the NFR-03 benchmark and a scripted run of the demo flow. | `src/test/java/...` | [#29](https://github.com/micobenissa/SENG-300-PROJECT/issues/29), [#30](https://github.com/micobenissa/SENG-300-PROJECT/issues/30), [#21](https://github.com/micobenissa/SENG-300-PROJECT/issues/21), [#25](https://github.com/micobenissa/SENG-300-PROJECT/issues/25), [#31](https://github.com/micobenissa/SENG-300-PROJECT/issues/31), [#32](https://github.com/micobenissa/SENG-300-PROJECT/issues/32) |

### Response to P1 feedback

| Finding | What changed | Main files | Issue |
| --- | --- | --- | --- |
| Release record and traceability matrix must use the brief's file names and formats | `docs/release.md` became plain-text `docs/release.txt`; `docs/traceability.md` became `docs/traceability.csv`. Links updated in the README and plan. | `docs/release.txt`, `docs/traceability.csv` | [#33](https://github.com/micobenissa/SENG-300-PROJECT/issues/33) |
| `AvailabilityTest` and `RoomTest` had one test method each | 56 new domain test cases for bad ranges, the 30-minute mark, opening-hours and capacity boundaries, and overlapping, adjacent and separate intervals and room bookings. No application code changed. | `src/test/java/campusplan/domain/AvailabilityTest.java`, `src/test/java/campusplan/domain/RoomTest.java` | [#21](https://github.com/micobenissa/SENG-300-PROJECT/issues/21), [#25](https://github.com/micobenissa/SENG-300-PROJECT/issues/25); P1 issues [#4](https://github.com/micobenissa/SENG-300-PROJECT/issues/4), [#3](https://github.com/micobenissa/SENG-300-PROJECT/issues/3) |

### Resolved defects

None recorded yet. Add each defect found and fixed during P2 integration, with its issue and the regression test that covers it.

### Design changes

- **One event class.** We kept `DraftEvent` and added optional room and time fields instead of creating a separate `Event` and `ScheduledPlan`. This keeps P1 code and saved files working. The fields are present exactly when the status is SCHEDULED.
- **Stricter state.** `AppState` rejects overlapping reservations in one room, overlapping accepted events for one student and accepted attendance without full availability. A saved file with such a conflict is reported as corrupt.
- **Pattern names.** The planned `HistoryManager` and `RoomPolicy` became `CommandHistory` with `StateChangeCommand`, and `CandidateRule` strategies. [ADR 003](design.md#adr-003-command-for-undo-and-redo-and-strategy-rules-for-scheduling) is updated to match.
- **Stale suggestions.** We recompute the rules at confirmation instead of keeping a version counter.
- **P1 behaviour that changed.** `setAvailability` rejects edits that remove accepted time. `editDraft` accepts only drafts. All successful mutations are now undoable.
- **Documents.** Design, plan, requirements, traceability, README and the test report were updated. Added the pattern catalogue and this changelog.

### Not changed

`JsonStorage` and the `Storage` interface. The new event fields are saved through the existing JSON mapping, and P1 files still load as drafts.
