# P1, P2 and P3 tests

This report covers all three releases. The P2 tests are listed in [P2 tests](#p2-tests) and the P3 tests in [P3 tests](#p3-tests). The sections up to [Coverage and limits](#coverage-and-limits) describe the P1 release, and the paragraph below is the P1 run. The reports in `generated/` are from the P3 release run on 9 December 2026: **299 tests passed** (see [P3 results](#p3-results)).

P1: we ran `.\mvnw.cmd clean verify` on 26 October 2026 using JDK 21 and Maven 3.9.11 on Windows 11 Home `10.0.26200`. All **88 tests passed**, with no failures, errors or skipped tests. The reports were regenerated from tested source commit `b161358302bf3a1630749cf1bd0faf09da387c4b`.

## Run the checks

From the project root:

```powershell
.\mvnw.cmd clean verify
```

For the service, date and storage tests only:

```powershell
.\mvnw.cmd "-Dtest=CampusPlanServiceTest,JsonStorageTest,PastDateTest" test
```

Close the CLI before rebuilding because Windows can lock the running JAR. On macOS/Linux, use `./mvnw` instead of `.\mvnw.cmd`.

## Included reports

- [JUnit test results](generated/tests/surefire.html)
- [JaCoCo coverage](generated/coverage/index.html)
- [Coverage XML](generated/coverage/jacoco.xml) and [CSV](generated/coverage/jacoco.csv)
- Raw JUnit XML files in `generated/junit/`.

These reports are from the P3 release run at commit `1934de98a86421004fb7de1b38c19da94f88e05a`. Maven and JaCoCo produce the HTML reports automatically. We included their supporting files so the reports open locally. The written report is this Markdown file. Running `verify` again creates new reports under `target/reports/`, `target/surefire-reports/` and `target/site/jacoco/`.

## Test strategy

We test the domain rules first, then the service and storage, then the CLI workflows.

| Layer | What we test |
| --- | --- |
| Domain | Student and room limits, duplicate emails/IDs, references, interval boundaries and merging, draft limits and PENDING responses. |
| Application | Create/edit/search/filter, replacing one date of availability, seed loading, saving and keeping the old state after invalid input. |
| Storage | Real JSON round trips in temporary folders, UTF-8, stable IDs, missing/corrupt files and failed replacement. |
| CLI | Scripted input for the P1 workflows, invalid forms, empty input, save/discard/cancel and seed errors. |
| Packaged app | Starting the JAR, saving and restarting, corrupt files, backup/reset and a Windows file-lock save failure. |

We use boundary values and invalid inputs rather than testing only the sample data. These include capacities 0/1/100/101, 1/2/20/21 invitees, 1/7/8-day windows, invalid duration steps, minimum attendance outside the invitee count, and times at 08:00 and 22:00. We also test adjacent/overlapping intervals, incomplete coverage, malformed emails and unknown references.

Date tests use fixed clocks. We check yesterday, today and tomorrow, preserve the old state after a rejected edit, and reload older saved records.

## Test IDs

These are the IDs used in the `test_ids` column of [traceability.csv](../traceability.csv). Each row of the CSV also describes its tests in the `test_description` column.

| ID | Test class / key behaviour |
| --- | --- |
| T01 | [StudentTest](../../src/test/java/campusplan/domain/StudentTest.java): names/IDs, email partitions, edits and partial search |
| T02 | [RoomTest](../../src/test/java/campusplan/domain/RoomTest.java): capacity 0/1/100/101 and negative, name 1/60/61 characters, blank fields, immutable features, same-room booking overlap and back-to-back bookings |
| T03 | [AvailabilityTest](../../src/test/java/campusplan/domain/AvailabilityTest.java): end before start, zero length, off the 30-minute mark, 08:00/22:00 boundaries, half-open coverage, overlapping/adjacent/separate intervals |
| T04 | [DraftEventTest](../../src/test/java/campusplan/domain/DraftEventTest.java): invitees, dates, duration, minimum and responses |
| T05 | [AppStateTest](../../src/test/java/campusplan/domain/AppStateTest.java): duplicates, references, merging and immutable lists |
| T06 | [CampusPlanServiceTest](../../src/test/java/campusplan/application/CampusPlanServiceTest.java): operations and atomic rejection |
| T07 | [JsonStorageTest](../../src/test/java/campusplan/persistence/JsonStorageTest.java): round trips, corruption, decimal rejection and failed replacement |
| T08 | [SampleDataTest](../../src/test/java/campusplan/persistence/SampleDataTest.java): seed counts and no-result dataset |
| T09 | [ConsoleAppTest](../../src/test/java/campusplan/cli/ConsoleAppTest.java): working slice, edits, errors, EOF, save/exit and seed handling |
| T10 | [PastDateTest](../../src/test/java/campusplan/application/PastDateTest.java): yesterday/today/future, local-date clock and historical restart |
| T11 | [SuggestionEngineTest](../../src/test/java/campusplan/application/scheduling/SuggestionEngineTest.java): section 3 examples, ranking, tie-break and rejection counts |
| T12 | [SchedulingServiceTest](../../src/test/java/campusplan/application/SchedulingServiceTest.java): confirm, stale choice, cancel, responses, availability guard, listing and CSV |
| T13 | [UndoRedoTest](../../src/test/java/campusplan/application/UndoRedoTest.java) and [CommandHistoryTest](../../src/test/java/campusplan/application/history/CommandHistoryTest.java): undo/redo of 20+ operations, redo cleared by a new change, failures not recorded |
| T14 | [SuggestionPerformanceTest](../../src/test/java/campusplan/application/SuggestionPerformanceTest.java): 20 invitees, 20 rooms, 7 days, 100 events, 10 timed runs under 2 seconds |
| T15 | [ScheduledEventTest](../../src/test/java/campusplan/domain/ScheduledEventTest.java): scheduled-event fields, room overlap and accepted-attendance checks |
| T16 | [ScheduledStorageTest](../../src/test/java/campusplan/persistence/ScheduledStorageTest.java): P2 round trip, P1 file still loads, conflicting file rejected and not overwritten |
| T17 | [SchedulingConsoleTest](../../src/test/java/campusplan/cli/SchedulingConsoleTest.java): demo flow and the full P2 flow through the menus |

| T18 | [RoomClosureTest](../../src/test/java/campusplan/domain/RoomClosureTest.java): closure interval rules, half-open overlap and same-period comparison |
| T19 | [ClosureStateTest](../../src/test/java/campusplan/domain/ClosureStateTest.java): closures and history in the state, the derived NEEDS_REPLAN flag, response reset on a move |
| T20 | [RoomOpenRuleTest](../../src/test/java/campusplan/application/scheduling/RoomOpenRuleTest.java): closed rooms in suggestions and replacement suggestions |
| T21 | [ReplacementServiceTest](../../src/test/java/campusplan/application/ReplacementServiceTest.java): alternatives, preview, confirm, stale previews, history, undo and redo |
| T22 | [ClosureServiceTest](../../src/test/java/campusplan/application/ClosureServiceTest.java): closure operations, affected events, blocked booking and acceptance, undo and redo |
| T23 | [MigrationTest](../../src/test/java/campusplan/persistence/MigrationTest.java): P2 file migration, backup, failures and versions |
| T24 | [ClosureRestartTest](../../src/test/java/campusplan/persistence/ClosureRestartTest.java): closures, history and responses after a restart |
| T25 | [ClosureConsoleTest](../../src/test/java/campusplan/cli/ClosureConsoleTest.java): the P3 menus and the full P3 flow |
| T26 | [ReplacementPlannerTest](../../src/test/java/campusplan/application/ReplacementPlannerTest.java): eligibility, lost eligibility and response resets for a proposed move |

M01-M04 are the reproducible [acceptance checks](#acceptance-checks) below. M05 and M06 are the [P3 acceptance checks](#p3-acceptance-checks). The [generated results](#generated-test-results) record our test results.

## Regression tests

| Problem | What we changed and tested |
| --- | --- |
| Student IDs used `int` while the other components used String | We changed the student ID type and added `StudentTest.seedAndGeneratedStringIdsSurviveEdits`. The fix is [fad5ed5](https://github.com/micobenissa/SENG-300-PROJECT/commit/fad5ed593ec71301a98da74b1a16ca636ea62f13). |
| Jackson converted decimal values into integers before validation | We disabled `ACCEPT_FLOAT_AS_INT`. `JsonStorageTest.fractionalIntegersAreRejectedWithoutOverwritingStorage` checks capacity, duration and minimum attendance, including unchanged file bytes. |
| Date checks could break older saves or fail as time passed | We put the current-date check in the service and injected a `Clock`. `PastDateTest` covers fixed dates, rejected edits and historical reloads. |
| A failed save could damage the old file | We write a temporary file and replace the destination atomically. `failedAtomicReplacementKeepsPreviousValidBytesAndRemovesTemporaryFile` checks the old bytes and cleanup. We also tested a real Windows replacement failure. |

## Acceptance checks

We ran these checks using the packaged JAR and separate trial save files. All passed.

### M01 Main P1 workflows and restart

Start with a missing `--data` path and load the seed through option 5. Create, edit and search a student, then try a duplicate email with different case/spaces. Enter overlapping and adjacent availability, filter rooms by capacity/features, create a draft, save and restart using the same path.

**Result:** the duplicate was rejected, intervals merged, filters returned matching rooms, and saved IDs and records survived restart. Invalid input left the existing state unchanged.

### M02 Storage errors and backup/reset

Launch with malformed JSON at a trial `--data` path. Repeat with null/missing-field data, unknown references and decimal values in whole-number fields. Try a failed save replacement. For reset, close the app, rename a valid save to a backup, and restart using the original path.

**Result:** bad files were rejected with an error and kept unchanged. Failed replacement preserved the old file and current edits. A missing save started empty and offered seed loading.

### M03 Edit a draft minimum

Create a three-invitee draft with minimum 2 and a current/future window. Save, note its ID, change the minimum to 3, save and restart. Then try minimum 4.

**Result:** the ID stayed the same and minimum 3 reloaded. Minimum 4 was rejected without changing the draft. Responses stayed PENDING.

### M04 Sample scenarios

Check the counts in both sample files. In `seed.json`, E1 has six invitees, a 120-minute duration, minimum four and WHITEBOARD. On its fixture date, S1-S5 are available from 12:00-14:00 and Cedar 101 holds all six invitees. `no-result.json` has no availability.

**Result:** sample counts and references passed. A separate calculation found 15 valid E1 candidates and 90 E3 candidates in the main seed, and zero for every event in the no-result file. These checks validate our sample data; scheduling itself is planned for P2.

## P1 test results

The P1 JUnit XML recorded the following totals. Parameterized test cases count as separate tests.

| Test class | Tests | Failures | Errors | Skipped |
| --- | ---: | ---: | ---: | ---: |
| [CampusPlanServiceTest](../../src/test/java/campusplan/application/CampusPlanServiceTest.java) | 10 | 0 | 0 | 0 |
| [PastDateTest](../../src/test/java/campusplan/application/PastDateTest.java) | 6 | 0 | 0 | 0 |
| [ConsoleAppTest](../../src/test/java/campusplan/cli/ConsoleAppTest.java) | 8 | 0 | 0 | 0 |
| [AppStateTest](../../src/test/java/campusplan/domain/AppStateTest.java) | 3 | 0 | 0 | 0 |
| [AvailabilityTest](../../src/test/java/campusplan/domain/AvailabilityTest.java) | 9 | 0 | 0 | 0 |
| [DraftEventTest](../../src/test/java/campusplan/domain/DraftEventTest.java) | 3 | 0 | 0 | 0 |
| [RoomTest](../../src/test/java/campusplan/domain/RoomTest.java) | 1 | 0 | 0 | 0 |
| [StudentTest](../../src/test/java/campusplan/domain/StudentTest.java) | 32 | 0 | 0 | 0 |
| [JsonStorageTest](../../src/test/java/campusplan/persistence/JsonStorageTest.java) | 15 | 0 | 0 | 0 |
| [SampleDataTest](../../src/test/java/campusplan/persistence/SampleDataTest.java) | 1 | 0 | 0 | 0 |
| **Total** | **88** | **0** | **0** | **0** |

## Coverage and limits

These values came from the P1 JaCoCo report. The P3 reports in `generated/` have replaced it; the P3 figures are under [P3 coverage](#p3-coverage).

| Package | Lines covered | Line coverage | Branches covered | Branch coverage |
| --- | ---: | ---: | ---: | ---: |
| `campusplan/domain` | 152/152 | 100.0% | 140/142 | 98.6% |
| `campusplan/cli` | 270/310 | 87.1% | 76/105 | 72.4% |
| `campusplan` | 0/36 | 0.0% | 0/12 | 0.0% |
| `campusplan/application` | 71/73 | 97.3% | 44/44 | 100.0% |
| `campusplan/persistence` | 43/43 | 100.0% | 6/6 | 100.0% |

The two missed domain branches are short-circuit paths in `AppState.isEmpty`. The two missed application lines are the default-clock constructor. The packaged-JAR checks exercise production startup and `Main`, but those separate processes are not included in the unit-test coverage.

The uncovered CLI branches include some back/invalid/empty-list paths, malformed-time recovery, EOF save failure and long-heading wrapping. Our tests cover the main P1 workflows and failure paths.

## P2 tests

P2 adds 70 automated tests. After the P1 feedback we also expanded two P1 test classes by 56 cases, so the full suite is now **214 tests** (88 + 56 + 70). They all run under `verify`.

| Layer | Test class | Tests | What it covers |
| --- | --- | ---: | --- |
| Domain (P1 feedback) | [AvailabilityTest](../../src/test/java/campusplan/domain/AvailabilityTest.java) | 45 (was 9) | End before start, zero length, off the 30-minute mark by a minute, second or nanosecond, 08:00 and 22:00 edges, half-open coverage, overlapping/adjacent/contained/separate intervals, order independence |
| Domain (P1 feedback) | [RoomTest](../../src/test/java/campusplan/domain/RoomTest.java) | 21 (was 1) | Capacity 0/1/100/101 and negative, names of 1/60/61 characters and trimming, blank fields, features, overlapping and back-to-back bookings in one room, other room or day, cancelled booking |
| Domain | [ScheduledEventTest](../../src/test/java/campusplan/domain/ScheduledEventTest.java) | 10 | Scheduled-event fields, half-open overlap, same-room conflicts, accepted-attendance checks |
| Application | [SuggestionEngineTest](../../src/test/java/campusplan/application/scheduling/SuggestionEngineTest.java) | 12 | Section 3 examples, ranking, tie-break order, repeated searches, top five, non-overlapping rejection counts |
| Application | [SchedulingServiceTest](../../src/test/java/campusplan/application/SchedulingServiceTest.java) | 18 | Confirm and stale choices, cancel, responses, availability guard, listing, CSV quoting |
| Application | [UndoRedoTest](../../src/test/java/campusplan/application/UndoRedoTest.java) | 12 | Undo after scheduling, redo, new change clears redo, failures/exports skipped, 20+ operations, save after undo |
| Application | [CommandHistoryTest](../../src/test/java/campusplan/application/history/CommandHistoryTest.java) | 5 | History stacks, failed command, capacity |
| Performance | [SuggestionPerformanceTest](../../src/test/java/campusplan/application/SuggestionPerformanceTest.java) | 1 | NFR-03: 20 invitees, 20 rooms, 7 days, 100 events, 10 runs under 2 seconds |
| Storage | [ScheduledStorageTest](../../src/test/java/campusplan/persistence/ScheduledStorageTest.java) | 4 | P2 round trip, P1 file still loads, conflicting or inconsistent file rejected |
| CLI | [SchedulingConsoleTest](../../src/test/java/campusplan/cli/SchedulingConsoleTest.java) | 8 | Demo flow, bad minimum changes nothing, full P2 flow with restart, rejected acceptance, cancel yes/no, no-result report |

Regression tests required by the brief: cancel, failed validation, undo after scheduling, redo after undo, and a new mutation after undo each have a named test above.

**P2 integration run (29 November 2026).** `.\mvnw.cmd clean verify` on `main` at commit `27f30fd2659de2d49356bb22d690524fe3347675`, before tagging. Eclipse Temurin OpenJDK 21.0.12.1+1, Maven 3.9.11 (wrapper), Windows 11 (amd64), locale en_CA, UTF-8. Finished 2026-11-29 20:25:32 -07:00.

| Result | Value |
| --- | --- |
| Tests run | 194 |
| Failures, errors, skipped | 0, 0, 0 |
| Build | BUILD SUCCESS |
| NFR-03 slowest of 10 runs | 303 ms (limit 2,000 ms) |

The total is 194, not 214, because the expanded `RoomTest` (21 cases, [#25](https://github.com/micobenissa/SENG-300-PROJECT/issues/25)) was not yet on `main`; that run still had the single P1 `RoomTest` case. Every other class matched the expected counts, including `AvailabilityTest` with 45.

**P2 release.** No `p2` tag was created, and the full suite was not rerun after [#25](https://github.com/micobenissa/SENG-300-PROJECT/issues/25) merged, so the 29 November run above is the only recorded P2 build. All the P2 code and tests, including the expanded `RoomTest`, are part of the P3 release run (299 tests); see [P3 results](#p3-results).

## P3 tests

P3 adds 85 automated tests for the two change requests. With the 20 extra `RoomTest` cases from the P1 feedback, which had not reached `main` in P2, the full suite is **299 tests** (194 on `main` after P2 + 20 + 85). They all run under `verify`.

| Layer | Test class | Tests | What it covers |
| --- | --- | ---: | --- |
| Domain | [RoomClosureTest](../../src/test/java/campusplan/domain/RoomClosureTest.java) | 15 | Closure intervals on the 08:00 and 22:00 edges, end before start, zero length, off the 30-minute mark by a minute, second or nanosecond, missing fields, half-open overlap, same room and date only, same-period comparison |
| Domain | [ClosureStateTest](../../src/test/java/campusplan/domain/ClosureStateTest.java) | 7 | A closure over an existing reservation is allowed and flags the event; the flag at interval edges, in another room, for drafts and cancelled events; union of overlapping closures; duplicate, unknown-room and repeated-ID rejection; `movedTo` resets or keeps responses; history entries and their reference checks |
| Application | [RoomOpenRuleTest](../../src/test/java/campusplan/application/scheduling/RoomOpenRuleTest.java) | 6 | A closed room is not suggested and is counted as a room rejection; the reason names the room and time; overlapping closures block their union; replacements leave out the current plan and ignore only the event's own booking and acceptances; replacements respect closures and can be empty |
| Application | [ReplacementPlannerTest](../../src/test/java/campusplan/application/ReplacementPlannerTest.java) | 6 | Who can attend, who loses eligibility and which responses reset for a time change and a room-only change; own and other acceptances; nothing to reset; invalid previews; equal previews for equal states |
| Application | [ClosureServiceTest](../../src/test/java/campusplan/application/ClosureServiceTest.java) | 13 | Add, duplicate, overlap and invalid closures; reservation and responses kept; flag cleared only with the last overlapping closure; closed room not suggested or bookable; stale suggestion; ACCEPTED blocked, DECLINED and PENDING allowed; flagged event still holds its room and commitments; cancel; ordering; undo and redo |
| Application | [ReplacementServiceTest](../../src/test/java/campusplan/application/ReplacementServiceTest.java) | 18 | Alternatives from the original constraints; other reservations and acceptances apply; no-result report then cancel; preview content; invalid proposals; time change resets every response; room-only change keeps them; history; cancelled preview; room taken; closure, response, availability or cancellation after the preview; confirm twice; undo and redo as one step; restored plan flagged again; new change clears redo; failed move not recorded |
| Storage | [MigrationTest](../../src/test/java/campusplan/persistence/MigrationTest.java) | 11 | The unchanged P2 sample loads with IDs and responses; loading does not write; byte-identical backup before the first save; one backup only; an existing backup is kept; failed backup; failed replacement; three broken P2 files; six unknown versions; versioned file missing a collection; P1 and missing files; the P3 sample |
| Storage | [ClosureRestartTest](../../src/test/java/campusplan/persistence/ClosureRestartTest.java) | 2 | Closures, a moved event, its history and new responses saved from a migrated file and read back; the flag after a restart; save after undo |
| CLI | [ClosureConsoleTest](../../src/test/java/campusplan/cli/ClosureConsoleTest.java) | 7 | Closure flags an event and shows on every screen; bad input and duplicates; preview cancelled; room-only move; full P3 flow with history, undo, redo, save and restart; no alternatives, then keep or cancel; drafts cannot be rescheduled; the menu reports the P2 backup |
| Domain (P1 feedback) | [RoomTest](../../src/test/java/campusplan/domain/RoomTest.java) | 21 (was 1 on `main`) | The expanded class described under P2 tests, now merged |

The existing `SchedulingConsoleTest` has one changed assertion: the main menu title is now `CampusPlan | P3`. No other P1 or P2 test changed, and all of them pass.

**Regression tests the brief names for P3.** Migration from the P2 data format: `MigrationTest.theP2SampleLoadsWithoutEditsKeepingIdsAndResponsesWithNoClosuresOrHistory` and `theFirstSaveBacksUpTheOriginalAndWritesTheNewFormatOnce`. Failed rescheduling rollback: `ReplacementServiceTest.aPreviewWhoseRoomWasTakenIsRejectedAndNothingChanges`, `aPreviewGoesStaleWhenAClosureAResponseOrAvailabilityChanges` and `aFailedMoveDoesNotEnterTheUndoHistory`.

### P3 acceptance checks

**M05 Migrate a P2 file with the packaged JAR.** Copy `sample-data/p2-sample.json` to a trial path and start the app with `--data`. The app says the file is in the P1/P2 format and names the backup. Close Cedar 101 on 2026-10-24 from 12:00 to 13:00: "Project planning" is flagged NEEDS_REPLAN. Save. **Result:** the file starts with `"version" : 3`, a `.p2-backup` file sits beside it, and `cmp` shows the backup is identical to the original sample.

**M06 Replan through the menus.** Continuing from M05: choose Scheduling, Reschedule an event, pick "Project planning", preview the first alternative (Maple 202 at the same time), answer no, then repeat and answer yes. View the rescheduling history, undo, redo, save and restart. **Result:** the preview showed both plans, the five invitees who can attend, nobody losing eligibility and "Responses: kept, because only the room changes". No changed nothing. Yes moved the event and kept S1 and S2 ACCEPTED and S3 DECLINED. Undo flagged the event again; redo cleared it. After the restart the closure, the new room and the history entry were all present.

### P3 coverage

From the JaCoCo report of the development run below. The release run's own coverage report is in [generated/coverage](generated/coverage/index.html).

| Package | Lines covered | Line coverage | Branches covered | Branch coverage |
| --- | ---: | ---: | ---: | ---: |
| `campusplan/domain` | 303/304 | 99.7% | 296/318 | 93.1% |
| `campusplan/application` | 291/293 | 99.3% | 162/170 | 95.3% |
| `campusplan/application/scheduling` | 115/115 | 100.0% | 37/38 | 97.4% |
| `campusplan/application/history` | 39/39 | 100.0% | 12/12 | 100.0% |
| `campusplan/persistence` | 87/88 | 98.9% | 31/36 | 86.1% |
| `campusplan/cli` | 551/601 | 91.7% | 182/227 | 80.2% |
| `campusplan` | 0/42 | 0.0% | 0/14 | 0.0% |

The missed domain line is the `oldStart`/`newStart` ordering check in `RescheduleRecord`, which the service can never trigger because it builds entries from valid events. Most missed domain branches are the null and short-circuit paths of record validation that were already uncovered in P2. The two missed application lines are the default-clock constructor. The missed persistence line is the "expected a JSON object" branch after a successful tree conversion. `Main` runs as a separate process in the packaged-JAR checks (M05, M06), so it shows as 0% here. The uncovered CLI branches are mostly back and invalid-choice paths in older menus.

### P3 results

**Development run (4 December 2026).** `./mvnw clean verify` on the P3 reference build, OpenJDK 21.0.13, Maven 3.9.11 (wrapper), Linux.

| Result | Value |
| --- | --- |
| Tests run | 299 |
| Failures, errors, skipped | 0, 0, 0 |
| Build | BUILD SUCCESS |
| NFR-03 slowest of 10 runs | 58 ms on the first run, 40 ms on a second (limit 2,000 ms), with five rules in the engine |

Each step of the work was also built on its own in merge order: 229, 236, 247, 253, 259, 292 and 299 tests, all passing.

**P3 release run (9 December 2026).** `.\mvnw.cmd clean verify` on `main` at commit `1934de98a86421004fb7de1b38c19da94f88e05a`, the commit tagged `p3`. Eclipse Temurin OpenJDK 21.0.12.1+1, Maven 3.9.11 (wrapper), Windows 11 (10.0, amd64), locale en_CA, UTF-8. Finished 2026-12-09 21:05:52 -06:00. The reports in `generated/` are from this run.

| Result | Value |
| --- | --- |
| Tests run | 299, in 27 test classes |
| Failures, errors, skipped | 0, 0, 0 |
| Build | BUILD SUCCESS |
| NFR-03 slowest of 10 runs | 55 ms (limit 2,000 ms) |

Every test class ran the number of tests listed in the tables above, including `RoomTest` with 21 and `MigrationTest` with 11.

`SuggestionPerformanceTest` prints only the slowest of its ten runs, so the individual run times were not recorded. NFR-03 asks for individual timings; this is a known gap in the evidence. The slowest run, 55 ms, is well under the 2-second limit.
