# CampusPlan changelog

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
