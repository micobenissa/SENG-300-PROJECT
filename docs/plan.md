# CampusPlan plan

For P1, we built student records, room filtering, availability, draft events and JSON storage. P2 adds scheduling and undo/redo. P3 adds closures, migration of P2 files and rescheduling.

## P1 ownership and evidence

We split the implementation by feature. The issues and PRs below link to each person's work.

| Member | P1 area | Issue and implementation evidence |
| --- | --- | --- |
| AbduMalek Ben Issa | Project setup, build, CLI and integration | [#1](https://github.com/micobenissa/SENG-300-PROJECT/issues/1), [PR #9](https://github.com/micobenissa/SENG-300-PROJECT/pull/9); [#7](https://github.com/micobenissa/SENG-300-PROJECT/issues/7), [PR #15](https://github.com/micobenissa/SENG-300-PROJECT/pull/15) |
| Divakar Gaba | Student records, validation and tests | [#2](https://github.com/micobenissa/SENG-300-PROJECT/issues/2), [PR #11](https://github.com/micobenissa/SENG-300-PROJECT/pull/11), fix `fad5ed5` |
| Selina Vuong | Room catalogue domain rules and tests | [#3](https://github.com/micobenissa/SENG-300-PROJECT/issues/3), [PR #10](https://github.com/micobenissa/SENG-300-PROJECT/pull/10) |
| Saarim Ali | Availability boundaries and tests | [#4](https://github.com/micobenissa/SENG-300-PROJECT/issues/4), [PR #12](https://github.com/micobenissa/SENG-300-PROJECT/pull/12) |
| Sardar Waheed | Draft events, responses and AppState | [#5](https://github.com/micobenissa/SENG-300-PROJECT/issues/5), [PR #13](https://github.com/micobenissa/SENG-300-PROJECT/pull/13) |
| Abdullah Warraich | Service operations, storage and integration tests | [#6](https://github.com/micobenissa/SENG-300-PROJECT/issues/6), [PR #14](https://github.com/micobenissa/SENG-300-PROJECT/pull/14) |
| Raman Raut | Sample datasets and final checks | [#8](https://github.com/micobenissa/SENG-300-PROJECT/issues/8), [PR #16](https://github.com/micobenissa/SENG-300-PROJECT/pull/16) |

## Backlog

All FR and NFR items are required. We prioritized FR-01 to FR-03 for P1 and kept the later features in the next two iterations.

| Item | Priority / release | Acceptance and current position |
| --- | --- | --- |
| FR-01 | Must / P1 | Student operations and room filtering pass; AC-01/02. |
| FR-02 | Must / P1 | Availability and draft validation/editing pass; AC-03/04/05/08. |
| FR-03 | Must / P1 | Save/restart and failure protection pass; AC-06/07. |
| FR-04 | Must / P2 | Top five explained suggestions, exact tie-break order and no-result categories. Implemented; AC-09/10. |
| FR-05 | Must / P2 | Revalidated confirmation/cancellation with atomic reservations. Implemented; AC-11/12. |
| FR-06 | Must / P2 | Response entry, accepted conflicts and invalidating-availability protection. Implemented; AC-13. |
| FR-07 | Must / P2 | Date/status listing and escaped UTF-8 roster export. Implemented; AC-14. |
| FR-08 | Must / P2 | At least 20 complete undo/redo operations and redo invalidation. Implemented; AC-15. |
| FR-09 | Must / P3 | Closure union, affected events and safe P2-file migration. Planned. |
| FR-10 | Must / P3 | Explained previews, atomic replacement, response/history handling and reversal. Planned. |
| FR-11 | Must / P3 | Integrated acceptance suite, final guide and reproducible handover. Planned. |
| NFR-01 | Must / every release | JDK 21 wrapper build passes; repeat the build from the final release tag. |
| NFR-02 | Must / every release | P1 invalid-state preservation passes; extend to scheduled reservations/history. |
| NFR-03 | Must / P2 | Specified maximum-size suggestion case over 10 runs, each under 2 seconds excluding startup. Benchmark test written; record timings from the tagged build. |
| NFR-04 | Must / every release | Service operations tested without the CLI; retain this boundary in later releases. |
| NFR-05 | Must / every release | Restart/failed-save protection passes; extend to P3 migration and history. |

The [requirements](requirements.md) give the rules and acceptance criteria. [Traceability](traceability.csv) links each requirement to the code and tests.

## Iteration schedule

| Iteration | Work | Acceptance criteria |
| --- | --- | --- |
| P1, weeks 1-3 | Client questions, use cases, architecture, contracts, student/room/availability/draft features and JSON storage | FR-01 to FR-03 work through the CLI; invalid input leaves records unchanged; saved records survive restart. Our 88 tests pass. |
| P2, weeks 4-5 | Extend the event model, add suggestions, confirmation, cancellation, responses, event lists, roster export and undo/redo | FR-04 to FR-08 meet the ranking, conflict, export and history rules. Implemented. |
| P2, week 6 | Integration tests, performance test, P2 sample file, release and demo | Run all regressions and the 10-run benchmark. Retain a P2 save for migration tests. Brief deadline: 16 November 2026. |
| P3, week 7 | Change-impact analysis, revised acceptance criteria, migration plan and an updated ADR | Explain the changes needed for closures and rescheduling before implementing them. Done: [change_impact.md](change_impact.md), AC-16 to AC-30, ADR 002 revision and ADR 004. |
| P3, week 8 | Closures, affected events, replacement previews and confirmation | FR-09 and FR-10 preserve reservations, responses and history correctly, including failed changes and undo. Implemented. |
| P3, week 9 | Full regression tests, updated diagrams, user guide and final handover | FR-11, migration tests and final demonstrations are complete. Brief deadline: 9 December 2026. |

## P2 status

**Delivered.** FR-04 to FR-08 are implemented through the CLI: Scheduling (menu 7) for suggestions, booking, responses, cancellation, listing and roster export, plus Undo (8) and Redo (9). The two patterns are Command for undo/redo and Strategy rules for scheduling ([ADR 003](design.md#adr-003-command-for-undo-and-redo-and-strategy-rules-for-scheduling)). [`sample-data/p2-sample.json`](../sample-data/p2-sample.json) is the saved P2 file we keep for P3 migration tests. Details are in the [changelog](changelog.md).

**TA feedback.** We had not received TA feedback on P1 when we started P2, so we continued against the published requirements. The P1 rubric feedback arrived on 20 November 2026. These are the findings and what we did about them. Each one is also recorded, with its action and evidence, in the existing issue on the board.

| TA finding | Action taken | Evidence | Issue |
| --- | --- | --- | --- |
| Submit `release.txt` and `traceability.csv` using the exact file names and formats in the brief; we had supplied `.md` versions. | Replaced `docs/release.md` with a plain-text [`docs/release.txt`](release.txt) that leads with the repository URL, tag, commit hash, Java version and test date for P1 and P2. Replaced `docs/traceability.md` with [`docs/traceability.csv`](traceability.csv), with one row per requirement and acceptance scenario and a `test_classes` column listing each test file. Updated every link. | The two files; the README documentation table | [#33](https://github.com/micobenissa/SENG-300-PROJECT/issues/33) |
| `AvailabilityTest` and `RoomTest` each had a single test method. Add explicit bad-range, overlap and boundary cases at the domain level. | Split both classes into named tests and kept every earlier case. `AvailabilityTest`: end before start, zero length, off the 30-minute mark (minutes, seconds, nanoseconds), opening-hours edges, half-open coverage, and overlapping, adjacent, contained and separate intervals. `RoomTest`: capacity 0/1/100/101 and negative, name 1/60/61 characters, blank fields, features, and overlapping, back-to-back and cancelled bookings of one room. | [AvailabilityTest](../src/test/java/campusplan/domain/AvailabilityTest.java) (45 cases, was 9), [RoomTest](../src/test/java/campusplan/domain/RoomTest.java) (21 cases, was 1) | [#21](https://github.com/micobenissa/SENG-300-PROJECT/issues/21), [#25](https://github.com/micobenissa/SENG-300-PROJECT/issues/25); P1 issues [#4](https://github.com/micobenissa/SENG-300-PROJECT/issues/4), [#3](https://github.com/micobenissa/SENG-300-PROJECT/issues/3) |

**Known limitations and remaining work.**

| Item | Severity | Plan |
| --- | --- | --- |
| Undo history is lost on restart. The brief allows this. | Low | Document in the user guide in P3. |
| New availability and drafts must be dated today or later (our P1 rule). The sample file's dates have passed, so demos that need new availability use future dates, and the seeded drafts remain plannable. | Medium | Confirm this rule with the TA or relax it; record the answer in the issue board. |
| The CLI writes the roster file through `CsvFiles` in the persistence package. Rules are not involved. | Low | Keep as is unless the TA wants file writing behind the service. |
| Closures, replacement previews and data-format migration are not started. | Planned | P3 backlog, FR-09 to FR-11. |
| The brief also names `requirements.pdf`, `design.pdf`, `plan.pdf` and `pattern_catalogue.pdf`; ours are Markdown. The TA did not flag these, but the same file-name rule may apply. | Medium | Confirm with the TA, or export the Markdown documents to PDF with those names before submitting. |

**Five main risks after P2.** These update the P1 risk table below with what we learned while integrating P2 and what P3 will add.

| Risk | Impact | Mitigation and owner |
| --- | --- | --- |
| `main` falls behind the reference files | The tagged build is missing work that the documents describe. Our 29 November run had 194 tests instead of 214 because the expanded `RoomTest` from [#25](https://github.com/micobenissa/SENG-300-PROJECT/issues/25) was not merged yet. | Merge every P2 issue, then rerun `.\mvnw.cmd clean verify` on a fresh clone and check the total is 214 before tagging `p2`. Raman Raut. |
| Files change when they are copied into a branch | A file that differs from the reference does not compile or tests the wrong thing. A pasted `ScheduledStorageTest` lost its JUnit import and failed the build. | Copy files instead of pasting text, run the listed tests before every push, and have the reviewer compare the PR with the reference file. Each PR's reviewer. |
| P3 data changes break P2 saves | Saved plans with scheduled events stop loading after closures are added (FR-09). | Keep `sample-data/p2-sample.json` unchanged and add a migration test that loads it before changing the format. Abdullah Warraich and Raman Raut. |
| Rescheduling is only partly undone | Undoing a closure or replacement restores the room but not the responses, or the reverse (FR-10, FR-08). | Make every P3 change one `commit` through `CommandHistory`, add the closure check as a new `CandidateRule`, and test undo and redo of the whole change. Abdullah Warraich and Selina Vuong. |
| Submission files do not match the brief | Marks are lost for file names or formats, as happened with `release.txt` and `traceability.csv` in P1. | Check every file against the brief's submission list before tagging. Confirm with the TA whether the Markdown documents must be PDFs. Raman Raut. |

**P2 retrospective.** See the [P2 retrospective](#p2-retrospective) at the end of this plan.

## P3 status

**Delivered.** FR-09 and FR-10 are implemented through the CLI under Scheduling: Room closures (7), Reschedule an event (8) and Rescheduling history (9). Flagged events show NEEDS_REPLAN on the main menu, in event lists and in event details. P2 save files load without edits and are backed up before the first save in the new format. Details are in the [changelog](changelog.md) and the [change-impact analysis](change_impact.md).


### Known limitations after P3

| Item | Severity | Note |
| --- | --- | --- |
| Undo history is lost on restart. The brief allows this. | Low | The saved rescheduling history still shows each earlier plan. |
| New availability and drafts must be dated today or later. The sample files are dated October 2026, so demos that need new availability use future dates. | Medium | Closures and replacement plans are not restricted this way, so the samples can still show a closure and a replan. |
| A closure has no reason text and cannot be edited, only removed and added again. | Low | The brief asks for room, date and times only. |
| The roster CSV is written by the CLI through `CsvFiles`. | Low | Unchanged from P2. |
| One backup file is made per migrated data file and is never deleted by the app. | Low | The README tells the user where it is. |
| Requirements, design, plan and pattern catalogue are Markdown; the brief names PDFs. | Medium | Confirm with the TA or export to PDF before submitting. |

### Five main risks for the P3 release

| Risk | Impact | Mitigation and owner |
| --- | --- | --- |
| A P3 file is pasted into the wrong step or changed while copying | The branch does not compile, or a later step fails. | Copy whole files from the reference repository in the checklist order and run the listed tests before pushing. Each PR's reviewer. |
| P3-2 changes the state and the save format together | If only half is merged, P1 and P2 files stop loading. | `AppState`, `DraftEvent`, `RescheduleRecord`, `JsonStorage` and `Storage` go in one PR; the reviewer runs the full build. Sardar and Abdullah. |
| The migration damages a real save | An organizer loses a P2 plan. | `MigrationTest` uses the unchanged `p2-sample.json`; a backup is made before the first save; failures leave the original. Raman. |
| The tagged build differs from the documents | Totals or behaviour in the report do not match. | After P3-7 merges, build a fresh clone, check for 299 tests, then record the results in P3-8 before tagging. Divakar (coordinator) and Raman. |
| Individual understanding of copied work | A member cannot explain their part in the individual demonstration. | Each owner reads and runs their files and tests before opening the PR, and the reviewer asks one question about the code in the review. Everyone. |

## Proposed next owners

This is our proposed split for P2/P3, including release coordination. These assignments are subject to change if problems arise or anyone's availability changes. We will agree on any changes as a group.

| Area | P2 lead | P3 continuation |
| --- | --- | --- |
| Scheduling enumeration/ranking and benchmark support | Saarim | Apply closure eligibility to alternatives |
| Room reservation/conflict rules | Selina | Closures and affected-event detection |
| Event lifecycle, listing and roster export | Sardar | Replacement plans and read-only rescheduling history |
| Participant responses/conflicts | Divakar | Response-reset and accepted-attendance regressions |
| Persistence and command/history infrastructure | Abdullah | Versioned migration, backups and complete reversal |
| CLI workflows and integration | AbduMalek | Closure/preview/confirmation screens and integration |
| Acceptance datasets, release checks and demo | Raman | Migration fixtures, integrated acceptance and handover |

We propose Raman for P2 release coordination and Divakar for P3 so the role rotates. Each member will also own tests and review another member's work.

## Dependencies

1. Agree the shared event, ID and time contracts before adding P2 operations.
2. Extend `DraftEvent` into `Event`/`ScheduledPlan` before confirmation and response entry.
3. Build eligibility and ranking before confirmation. Confirmation must rerun the same checks.
4. Route successful edits through the history manager before adding undo/redo.
5. Keep a real P2 save for the P3 migration tests.
6. Add closures before replacement suggestions, then test response resets, rollback and undo together.

## Five main risks

| Risk | Impact | Mitigation and owner |
| --- | --- | --- |
| Shared model contracts diverge | Components stop compiling or references break. | Keep String IDs and explicit contracts; integrate early. Divakar/Abdullah. PR #11 already exposed this risk. |
| Save or migration damages valid data | Plans are lost across restart. | Validate JSON, use atomic replacement/backups and failure tests. Abdullah. |
| Time/window/conflict boundaries are wrong | Adjacent events conflict, invalid intervals pass, or availability is overcounted. | Fixed clocks, inclusive-window limits and half-open/full-coverage tests. Saarim/Selina. |
| Compound changes cannot be reversed coherently | Undo restores only part of a reservation or reschedule. | Immutable before/after state, one history entry and rollback tests. Abdullah/Sardar. |
| Integration and release evidence fall behind code | A working local app differs from the tagged/submitted version. | Small reviewed PRs, linked tests, final clone check, release record and recording check. Raman/AbduMalek. |

For NFR-03, we will test 20 invitees, 20 rooms, a seven-day window and 100 events. We will record all 10 timings and the machine/JDK used. Each run must finish within two seconds, excluding startup.

## Review evidence

Our P1 work is in PRs #9-#16. Reviews helped us catch an ID mismatch before integration: Selina found that the student code used `int` IDs, while the other components used String IDs. Divakar fixed it in [fad5ed5](https://github.com/micobenissa/SENG-300-PROJECT/commit/fad5ed593ec71301a98da74b1a16ca636ea62f13), and Selina merged the corrected PR.

| PR | Recorded review |
| --- | --- |
| [#9 setup](https://github.com/micobenissa/SENG-300-PROJECT/pull/9) | Divakar approved and included local build evidence. |
| [#10 rooms](https://github.com/micobenissa/SENG-300-PROJECT/pull/10) | Saarim approved. |
| [#11 students](https://github.com/micobenissa/SENG-300-PROJECT/pull/11) | Selina identified the ID mismatch, Divakar corrected it, and Selina merged the updated PR. |
| [#12 availability](https://github.com/micobenissa/SENG-300-PROJECT/pull/12) | Sardar approved. |
| [#13 drafts](https://github.com/micobenissa/SENG-300-PROJECT/pull/13) | Abdullah approved. |
| [#14 service/storage](https://github.com/micobenissa/SENG-300-PROJECT/pull/14) | AbduMalek approved. |
| [#15 CLI](https://github.com/micobenissa/SENG-300-PROJECT/pull/15#issuecomment-6406542926) | Raman confirmed it was good to merge in a PR comment. |
| [#16 samples](https://github.com/micobenissa/SENG-300-PROJECT/pull/16#issuecomment-6406873931) | Divakar recorded passing tests and approval in a PR comment. |

## Working agreements

Our process is to track tasks in issues, use feature branches and PRs, and include the issue link, changes and test results in each PR. Another teammate must review and approve code before it is merged. Changes made after review need another check. Main must stay buildable and protected from direct pushes.

We will keep weekly decisions and blockers in the issue board and raise unresolved blockers to the TA within two teaching days. The TA confirmed that PRs, issues and commits are sufficient worklog evidence. Each member still submits their private evidence summary.

## P1 retrospective

### What worked

Splitting the work by feature gave us clear owners for the domain classes, service, CLI and sample data. We could test the domain and service without running the menus. The storage and CLI tests then checked how the parts worked together, including saving and restarting.

### What we fixed

The String/int ID mismatch showed why we need shared types before working on separate components. We also found that Jackson accepted decimal values such as `180.9` for whole-number fields. We disabled that conversion and added regression tests. Our date checks now reject new past dates while still loading older saves, and fixed clocks keep those tests repeatable.

### What we will change for P2

We will agree shared contracts earlier, update the docs with each feature and review the final changed code before merging. We will add ranking, conflict and undo tests before connecting the P2 workflows to the CLI.

## P2 retrospective

### What worked

Agreeing on shared contracts earlier, as we planned after P1, made the work easier to organize. Each issue had clear files and a fixed merge order, so people could work on their own parts without waiting on each other. Keeping a more consistent pace through P2 also helped, because it left more room to finish and check each part.

### What we fixed

The P1 feedback took a long time to arrive. Without it, we were unsure whether our P1 approach would need to change, and that uncertainty put the team under pressure for most of P2. When it arrived, we changed `release.txt` and `traceability.csv` to the formats in the brief and added the missing range, overlap and boundary tests to `AvailabilityTest` and `RoomTest`.

### What we will change for P3

We will check grades and feedback regularly so we can act on them as soon as they are posted, since this was the biggest problem we had in P2. We will also start P3 earlier to give ourselves more time.

## P3 retrospective

### What worked
Working on P3 as soon as possible made things much more manageable on time, as with the semester winding down, between studying for finals and working on this course, maximizing our window of time was the best way to approach p3.

### What we fixed
Despite giving ourselves a maximum amount of time for p3, the fact is that time was constrained for the whole team. We tackled this issue by imposing a stricter schedule that would ensure everyone would have their parts done on time. This schedule helped the team coordinate efficiently and effectively, allowing us to make the most value of our already limited time.

### What we would change for future development
If we were to hypothetically continue maintaining this software, the main change we would implement is the stricter scheduling on a long-term basis. Allocating strict time slots make for clear boundaries on what is expected of each team member, which keeps work organized, streamlined, and effective.