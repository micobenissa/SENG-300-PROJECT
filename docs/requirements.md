# CampusPlan requirements

We built CampusPlan for one organizer to manage fictional students and plan events on one computer. P1 includes student records, room filtering, availability, draft events and JSON storage. P2 adds scheduling suggestions, room reservations, attendance responses, roster export and undo/redo. P3 adds room closures, the NEEDS_REPLAN flag, migration of P2 save files and replacement plans with a read-only rescheduling history. Real invitations, university bookings and accounts are outside our scope.

We based these requirements on sections 2-9 of the project brief and the [client's answers](#client-questions-and-decisions).

## Release scope

| ID | Release | Required result |
| --- | --- | --- |
| FR-01 | P1 | Create, view, edit and search students; display/filter the room catalogue; validate fields and unique emails. |
| FR-02 | P1 | Enter/update availability and create/view/edit drafts; reject invalid intervals, references and limits. |
| FR-03 | P1 | Save/reload students, rooms, availability and drafts with stable IDs; handle missing/corrupt storage. |
| FR-04 | P2 | Generate and explain the top five valid scheduling suggestions, including ranking and no-result counts. |
| FR-05 | P2 | Revalidate confirmation, reserve a room, reject conflicts atomically and cancel with confirmation. |
| FR-06 | P2 | Record PENDING/ACCEPTED/DECLINED; enforce full availability and accepted-participant conflicts. |
| FR-07 | P2 | List by date/status, show event details and export a correctly quoted UTF-8 roster CSV. |
| FR-08 | P2 | Undo/redo at least 20 successful mutations as complete operations; failed actions and exports do not enter history. |
| FR-09 | P3 | Record/remove closures, identify affected scheduled events and migrate valid P2 files. Implemented (CR-01). |
| FR-10 | P3 | Preview/revalidate/confirm replacements, preserve history and undo/redo the complete change. Implemented (CR-02). |
| FR-11 | P3 | Deliver the integrated app, clear errors, user guide, repeatable release and known limitations. |

## Domain rules

| Area | Rules |
| --- | --- |
| Students | Generated immutable ID. Trimmed name: 1-100 characters. Email: exactly one `@`, nonempty text on both sides, no whitespace; compare after trim and lowercase. Partial name/email search. No physical deletion. |
| Rooms | Immutable ID; unique name ignoring case; trimmed name 1-60 characters; capacity 1-100; any subset of WHITEBOARD, PROJECTOR and ACCESSIBLE. Catalogue comes from seed JSON. |
| Availability | One student and date, start before end, within 08:00-22:00, on exact 30-minute boundaries. Merge overlapping/adjacent intervals for the same student/date. Missing availability means unavailable. |
| Time | Use local dates/times without conversion. Intervals are half-open, so an end at 14:00 does not overlap a start at 14:00. Full-event coverage is needed for availability. |
| Drafts | Immutable ID; title 1-100 characters; 2-20 distinct existing invitees; inclusive 1-7 day window; duration 30-180 minutes in steps of 30; required room features; minimum attendance 2 through invitee count. |
| Responses | Each new invitee starts PENDING. Availability is not acceptance. From P2 the organizer records PENDING, ACCEPTED or DECLINED for a scheduled event. |
| Storage | All domain collections as UTF-8 JSON through a storage interface. Missing file starts empty; corrupt data is reported and kept. A failed save must preserve the previous valid file. |
| Closures (P3) | One room and date, start before end, within 08:00-22:00, on exact 30-minute boundaries: the same interval rules as availability. An exact duplicate (same room, date, start and end) is rejected. Overlapping closures may coexist and act as their union. A closure can be removed. |
| NEEDS_REPLAN (P3) | A scheduled event whose room is closed for any part of its time is flagged. The flag is worked out from the current closures and is never saved. The event stays SCHEDULED, keeps its room and keeps its responses and accepted commitments until it is moved or cancelled. Removing the last overlapping closure, moving the event or cancelling it clears the flag. |
| Closure effects (P3) | A closed room is never suggested and cannot be booked. A flagged event accepts no new ACCEPTED response; DECLINED and PENDING are still allowed and existing responses stay recorded. |
| Replacement plans (P3) | Offered for any scheduled event, using its original invitees, duration, features, minimum attendance and date window. The current room and time is left out. Only this event's own reservation and accepted commitments are ignored; all other reservations, accepted commitments and closures apply. |
| Rescheduling (P3) | Confirmation works the preview out again and changes the reservation, responses and history as one step. A changed date or start time resets every response to PENDING. A room-only change keeps every response. The old plan and its responses go into a read-only rescheduling history. |
| Storage version (P3) | Saved files carry `"version": 3`. A file without a version is a P1/P2 file: it loads without edits, keeps every ID and response, and starts with no closures and no history. The original is copied beside the file before the first save in the new format. Any other version is rejected. |
| Samples | At least 12 students, 6 varied rooms, 7 days of varied availability and 3 events, plus valid-result and no-result scenarios. |

We reject past dates when entering or editing availability and drafts. Previously saved records still load after their dates pass. Our reason is recorded in the [client decisions](#client-questions-and-decisions).

## Use cases

### UC-01 Manage students

**Actor:** organizer. **Before:** the app is running with a valid state.

1. Open Students and choose Create, Edit, List or Search.
2. For Create, enter a name and email. For Edit, choose a listed student and enter replacements; blank fields keep previous values.
3. The service validates the record and email uniqueness. A new student gets a generated ID; an edit keeps the old ID.
4. List/Search shows matching records. A successful mutation marks the session unsaved.

**Alternatives:** a duplicate or invalid email/name is rejected; an unknown student selection is rejected; a search with no matches reports that result. An invalid mutation keeps the previous state. **After:** a valid replacement is in memory and can be saved.

### UC-02 Browse and filter rooms

**Actor:** organizer. **Before:** the catalogue is loaded from valid saved or seed data.

1. Open Rooms and choose List or Filter.
2. For Filter, enter a minimum capacity and zero or more required features.
3. Show rooms meeting the capacity and every requested feature, with their IDs.

**Alternatives:** unknown features and capacity outside 1-100 are rejected. No matches produces a clear message. A missing catalogue can be loaded through the empty-state seed workflow. **After:** no domain data changes.

### UC-03 Replace availability for a date

**Actor:** organizer. **Before:** the chosen student exists.

1. Open Availability, choose Replace one date, and select the student.
2. Enter a current/future date and 0-28 intervals. Zero clears that date.
3. Enter each start/end using 30-minute boundaries within opening hours.
4. Validate the complete replacement, then merge overlapping/adjacent intervals and show the result.

**Alternatives:** an invalid date/time, nonpositive interval, bad reference or past date is rejected. No part of an incomplete form is applied. Other students and dates are preserved. **After:** only the selected student's selected date is replaced; the session is unsaved.

### UC-04 Create a draft

**Actor:** organizer. **Before:** at least two student records exist.

1. Open Draft events and choose Create.
2. Enter a title and 2-20 distinct student list numbers.
3. Enter the earliest/latest possible dates, duration, required room features and minimum attendance.
4. Validate all limits and references, then add a new DRAFT with a generated ID and PENDING responses.

**Alternatives:** duplicate/missing invitees, an invalid window, duration or minimum are rejected. The same first/last date is allowed. Missing availability does not prevent an invitation. **After:** the draft exists in memory; no room or student time is reserved.

### UC-05 View and edit a draft

**Actor:** organizer. **Before:** the selected draft exists.

1. Open Draft events and choose Details or Edit.
2. Details shows the ID, window, duration, required features, minimum and invitees/responses.
3. Edit shows the existing plan, collects replacement planning fields and validates them as one operation.
4. Replace the draft under the same ID. Minimum attendance may change if it remains valid.

**Alternatives:** an unknown draft or invalid replacement is rejected without changing the old draft. An expired draft must be moved to a current/future window when edited. **After:** viewing changes nothing; a valid edit marks the session unsaved.

### UC-06 Save, restart and recover storage

**Actor:** organizer. **Before:** the app has a selected data-file path.

1. On startup, load and validate the JSON state, or start empty if the file is missing.
2. If empty, optionally load sample data through the menu.
3. Save completed edits. Write a temporary file beside the destination and replace the destination atomically.
4. Restart with the same path and see the same IDs and records.

**Alternatives:** corrupt storage stops startup and remains unchanged. Seed loading into nonempty state is rejected. A failed save leaves the previous file and in-memory edits available. On exit, the operator can save, discard or cancel. End of input saves completed changes, not an unfinished record. **After:** a successful save is durable; failed operations do not silently overwrite data.

### UC-07 Record a room closure and see what it affects

**Actor:** organizer. **Before:** the room catalogue is loaded.

1. Open Scheduling, Room closures, and choose Add a closure.
2. Choose a listed room and enter the date and the closed-from and closed-until times.
3. The service validates the interval and rejects an exact duplicate. An overlapping closure is accepted.
4. The app names each scheduled event the new closure overlaps. Those events are flagged NEEDS_REPLAN in the event list, the details screen and the main menu.
5. Events needing replan lists every flagged event with the closures that touch it. Remove a closure deletes one closure.

**Alternatives:** an unknown room, a bad date, a time off the 30-minute mark, a time outside 08:00-22:00 or an end before the start is rejected and nothing changes. Removing one of two overlapping closures leaves the event flagged; removing the last one clears the flag. **After:** existing reservations and responses are unchanged; the closure blocks new bookings of that room and new acceptances for the flagged event; the session is unsaved.

### UC-08 Replace the plan of a scheduled event

**Actor:** organizer. **Before:** the selected event is SCHEDULED (flagged or not).

1. Open Scheduling and choose Reschedule an event, then select the event.
2. The app shows the current plan and up to five alternatives, ranked like normal suggestions, each with who can and cannot attend and why.
3. Choose an alternative to preview. The preview shows the old and proposed room and time, the invitees who can attend, the invitees who would lose eligibility and the responses that would reset.
4. Answer yes to confirm. The service works the preview out again; if it still matches, it moves the reservation, resets or keeps the responses and adds the old plan to the history, all as one change.
5. Rescheduling history shows each earlier plan of the event with the responses recorded at that time.

**Alternatives:** a blank choice or answering no changes nothing. If no alternative qualifies, the app reports the room and attendance rejection counts and offers to cancel the event; answering no leaves it scheduled (and flagged, if it was). If the proposed room was booked or closed, or the event's plan, responses or attendance changed after the preview, confirmation is rejected and nothing changes. A draft or cancelled event cannot be rescheduled. **After:** one undo restores the old plan, its responses and the history together; redo reapplies the move.

### UC-09 Open a P2 save file in P3

**Actor:** organizer. **Before:** the data file was saved by the P2 release and has not been edited.

1. Start the app with the P2 file. The app says the file is in the earlier format and where the original will be kept.
2. The app loads every student, room, availability interval and event with the same IDs and responses. Closures and rescheduling history start empty.
3. Save. The app first copies the original beside it (`<file>.p2-backup`), then writes the new format with a version number, and reports the backup path.
4. Later saves write the new format directly and make no more backups.

**Alternatives:** a P2 file that cannot be read or breaks a domain rule stops startup with an error that names the problem; the file is not changed. If the backup cannot be written, the save stops and the original stays in place. An existing backup is never overwritten: the next free name is used. A file with an unknown version is rejected. **After:** the data file is in the new format and the original P2 file is still on disk.

## Acceptance criteria

| ID | Given / when | Expected result |
| --- | --- | --- |
| AC-01 | A student exists; create/edit another with the same normalized email. | Reject the duplicate and preserve existing records. |
| AC-02 | Rooms have varied capacities/features; request capacity 6, WHITEBOARD and ACCESSIBLE. | Show only rooms meeting all three conditions. |
| AC-03 | One student has unsorted overlapping/adjacent intervals on a date. | Merge them without crossing students or dates; reject invalid replacements atomically. |
| AC-04 | Create/edit a draft at the allowed boundaries and then try an invalid limit/reference. | Valid draft has stable identity and PENDING responses; invalid input changes nothing. |
| AC-05 | A three-invitee draft has minimum 2; edit its minimum to 3 and restart after saving. | Keep its ID and reload minimum 3. A minimum of 4 is rejected. |
| AC-06 | Save a UTF-8 name, availability and a draft, then restart. | Reload all collections and preserve IDs and relationships. |
| AC-07 | The save file is missing, corrupt, or cannot be atomically replaced. | Start empty only for missing data; report other failures without destroying the old file. |
| AC-08 | Enter yesterday, today and tomorrow for new availability/drafts. | Reject yesterday, allow today/tomorrow, and still load older valid files. |
| AC-09 | Six invitees, five available for the whole interval, minimum four, and a room with enough seats and features. | The candidate lists the five eligible names and the reason the sixth cannot attend. With five eligible and minimum six, or a room that holds five when six are invited, the candidate is excluded. |
| AC-10 | Candidates have equal eligible counts, or no candidate qualifies. | Rank by eligible count, date/time, unused seats, then room ID; repeated searches give the same order; show at most five. With none, report separate room and attendance rejection counts that add up to the candidates checked. |
| AC-11 | Two events are booked in one room at 13:00-14:00 and 14:00-15:00, then another overlaps. A suggestion is confirmed after the room was taken. | Adjacent bookings are allowed. A real overlap or stale suggestion is rejected with a reason and nothing changes. |
| AC-12 | Cancel a scheduled event, answering no and then yes. | No changes after no. After yes the room is free, the record and responses are kept, and the event cannot be scheduled again. |
| AC-13 | A student accepts an event, then tries to accept an overlapping one, or edits availability to remove the accepted time. | The overlapping acceptance and the availability edit are rejected with the affected event named. DECLINED or PENDING releases the time. |
| AC-14 | List events by status and date; export a roster whose name contains a comma and a quote. | Listing follows date, time, title. The CSV header is `student_id,name,email,response` and the field is correctly quoted. |
| AC-15 | Make 20 or more changes, schedule an event, undo it, redo it, then make a new change. Also try a failed change and an export. | All 20 reverse; undoing a booking restores the draft and frees the room; redo reapplies it; a new change clears redo; failures and exports are not undo steps; saving after undo keeps the restored state. |

### P3 acceptance criteria

Each row is written as Given / When / Then. The test classes for each are in [traceability.csv](traceability.csv).

| ID | Given | When | Then |
| --- | --- | --- | --- |
| AC-16 | A room and a date. | Add closures on the opening-hour edges, then ones with end before start, zero length, outside 08:00-22:00 or off the 30-minute mark. | The valid closures are recorded with generated IDs. Each invalid one is rejected with a reason and nothing changes. |
| AC-17 | A closure exists for a room. | Add the same room, date, start and end again, then one that only overlaps it, then the same time in another room. | The exact duplicate is rejected. The overlapping closure and the other room's closure are kept. The room is closed for the union of the overlapping closures. |
| AC-18 | An event is SCHEDULED in a room with one ACCEPTED and one DECLINED response. | Add a closure that overlaps part of its time. | The event is still SCHEDULED in the same room and time with the same responses. It is listed as NEEDS_REPLAN with the closure that touches it. A closure that only touches the start or end, or is for another room, does not flag it. |
| AC-19 | An event is flagged by two overlapping closures. | Remove one closure, then the other. Separately, cancel a flagged event. | The event stays flagged while one closure still overlaps it and is cleared when the last one is removed. Cancelling clears the flag and the reservation; the closure and the responses remain. |
| AC-20 | A room is closed for an interval. | Ask for suggestions for a draft, confirm a suggestion in the closed room, and record ACCEPTED, DECLINED and PENDING for a flagged event. | The closed room is not suggested and the rejection is counted as a room constraint. The booking is rejected and the draft is unchanged. ACCEPTED is rejected with the closed room named; DECLINED and PENDING are recorded; an earlier ACCEPTED stays a commitment. |
| AC-21 | A valid P2 save file, unedited. | Load it, then save twice. | Loading keeps all IDs and responses and gives empty closures and history without changing the file. The first save copies the original byte for byte to a backup and writes `"version": 3`. The second save makes no backup. |
| AC-22 | A P2 file with an unknown room or response, or cut off halfway; a file with version 4; a disk that cannot write the backup. | Load or save. | Each load fails with an error that says the file was not changed, and the bytes on disk are the same. A failed backup stops the save and leaves the original. An existing backup is not overwritten. |
| AC-23 | A scheduled event that needs a whiteboard, with other events booked and accepted by some of its invitees. | Ask for replacement plans. | Alternatives use the original constraints and date window. The current room and time is not offered. Another event's reservation and another event's ACCEPTED response still exclude a candidate or a student; this event's own do not. Closed rooms are excluded. |
| AC-24 | A scheduled event with ACCEPTED and DECLINED responses, and one invitee who is only free at the current time. | Preview a move to a later time, then a move to another room at the same time. | The first preview shows both plans, the invitees who can attend, the one who loses eligibility and both responses to reset. The second shows no resets. Neither preview changes any data or adds an undo step. |
| AC-25 | A previewed replacement. | Confirm a changed time; separately confirm a room-only change. | The reservation moves, the old slot is free and the event keeps its ID and SCHEDULED status. A changed time sets every response to PENDING. A room-only change keeps every response. One history entry holds the old room, time and responses. |
| AC-26 | A preview was shown. | Before confirming, another event books the proposed room, or the room is closed, or a response or availability changes, or the event is cancelled. Or the organizer answers no. | Confirmation is rejected with a reason (or simply not done) and the event, its responses, the history and the undo stack are exactly as before. |
| AC-27 | No room and time qualifies for a flagged event. | Ask for replacement plans. | The app reports the candidates checked and the room and attendance rejection counts, changes nothing, and lets the event stay flagged or be cancelled. |
| AC-28 | An event was moved out of a closed room after responses were recorded. | Undo, then redo, then undo and make a new change. | Undo restores the old room, time, responses and an empty history in one step, and the event is flagged again because the closure still exists. Redo reapplies the whole move. A new change after undo clears redo. A rejected move is not an undo step. |
| AC-29 | Closures, a moved event, its history and new responses, saved to a file. | Restart with that file. | The closures, the current plan, the current responses and the history are all loaded. The flag is worked out again. Saving after an undo keeps the restored plan. |
| AC-30 | The packaged app and a P2 file. | Run the whole flow through the menus: close a room, see the flag, preview and cancel, preview and confirm, view the history, undo, redo, save and restart. | Every step works through the CLI with clear messages, and the saved file reloads to the same state. |

## Quality requirements

| ID | Measure | Evidence / release |
| --- | --- | --- |
| NFR-01 | Clean build and tests work with JDK 21 using documented wrapper commands. | Our Maven Wrapper build passes; commands are in the README and results are in the test report. |
| NFR-02 | Invalid mutations keep existing records/reservations unchanged. | P1 state-preservation tests; extend to reservations in P2. |
| NFR-03 | Suggestions for 20 invitees, 20 rooms, 7 days and 100 events finish within 2 seconds over each of 10 measured runs, excluding startup. | P2 benchmark with machine/JDK details and individual timings. |
| NFR-04 | Application operations can run without the UI. | Service tests with in-memory storage and a fixed clock. |
| NFR-05 | Normal restart keeps data; failed saves report errors and preserve the previous valid file. | Real JSON round trips and failed-replacement tests. |

## Later-release acceptance

P2 suggestions must hold every invitee in the room, provide all required features, avoid scheduled room conflicts, and meet the chosen eligible-attendance threshold. Eligibility requires full availability and no overlapping ACCEPTED attendance elsewhere. Rank by eligible count descending, date/time ascending, unused seats ascending, then room ID ascending. Show at most five, names/reasons, and separate nonoverlapping room/attendance rejection counts when none qualify.

Confirmation revalidates the proposal. Cancellation frees commitments but retains the record/responses. PENDING/DECLINED do not reserve student time. Reject availability edits that invalidate accepted attendance. Roster CSV must quote commas, quotes and line breaks. Undo/redo must restore complete state, support at least 20 operations, skip failures/exports and clear redo after a new mutation.

These P3 rules are now implemented and covered by AC-16 to AC-30. P3 closures can overlap and act as their union; exact duplicates are rejected. Affected scheduled events retain reservations and receive a derived NEEDS_REPLAN flag. P2 files must migrate without losing IDs/responses and be backed up before the first migrated save. Replacement previews show impacts; failed/cancelled previews change nothing. A changed date/time resets all responses; a room-only change preserves them. History, closures and responses survive restart, and undo/redo restores the complete rescheduling change.

## Client questions and decisions

Our TA, Mahfuzur Rahman Emon, answered these questions as the client. We used the email replies to make the following decisions.

### Questions answered

| Question | TA answer | Our decision |
| --- | --- | --- |
| Can availability be entered for past dates? | Either allowing or rejecting is permitted. Current/future dates are recommended. | Reject new entries and edits before today. Keep valid historical files loadable. |
| Is the date window start/end or start plus a number of days? | Either works if it covers 1-7 consecutive days. | Use inclusive start/end dates. The same date twice means one day. |
| Must the operator be able to add rooms? | Load the seed catalogue and support display/filtering. Adding/editing rooms is optional. | Keep the room catalogue read-only. |
| Can minimum attendance change while the event is a draft? | Yes, if it remains within the specified limits. | Allow the draft edit to change it, from 2 up to the invitee count. |
| Can the four-minute demo be edited and narrated? | Yes, if it stays within four minutes and accurately shows the working app. | Keep the recording below four minutes and show the working P1 slice. |
| Are PRs, issues and commits enough for the worklog? | The follow-up says they are sufficient. | Use Git evidence for the worklog rather than duplicating it. Each member still needs their required individual evidence. |

### Other decisions

| Decision | Reason and check |
| --- | --- |
| Use String IDs throughout | The service generates UUID strings and the seed uses IDs such as `S1`. One type avoids broken references between components. See [PR #11](https://github.com/micobenissa/SENG-300-PROJECT/pull/11) and `StudentTest`. |
| Select invitees by list number | The operator can choose visible records without typing an ID. Numbers are converted to stored IDs; duplicates and missing references are rejected. |
| Ask for minimum attendance | This is the organizer's required threshold, not a calculated response count. For two invitees the only valid answer is 2. The brief's six-invitee/minimum-four example shows why it cannot always equal the invitee count. |
| Save explicitly | Completed edits stay in memory until Save. Exiting asks whether to save, discard or cancel. A failed save can be retried. |
| Load seed only into empty state | This is required by the brief and avoids replacing existing records. Missing storage itself starts empty. |
| Keep responses PENDING in P1 | Availability and responses are separate facts. Response entry and acceptance conflicts belong to P2. |
| No delete-draft or unload action | Neither is a required P1 workflow. The README explains backup/reset instead. |

### P3 decisions

| Decision | Reason and check |
| --- | --- |
| The NEEDS_REPLAN flag is derived, not stored | The brief says the flag is "derived from current closures" and the status stays SCHEDULED. Working it out each time means it can never disagree with the closures after an undo, a removal or a restart. `ClosureStateTest`, `ClosureRestartTest`. |
| Closures may be recorded for any date | The brief gives closures the interval rules of availability. Our past-date rule was our own choice for new availability and drafts. A closure on a date that has passed does no harm, and it lets the saved samples (dated October 2026) show an affected event. |
| A flagged event still holds its room and commitments | The brief says existing reservations and responses remain recorded. So the room stays reserved and an accepted student is still busy until the organizer moves or cancels the event. `ClosureServiceTest`. |
| Only new ACCEPTED responses are blocked on a flagged event | "Closures block ... acceptance of attendance for affected events." Declining or going back to PENDING reserves nothing, so it stays allowed. |
| A preview is compared with a fresh one at confirmation | Confirmation must revalidate. Comparing the whole preview also catches changes the rules would still allow, such as a response recorded after the preview that would be reset without having been shown. `ReplacementServiceTest`. |
| Replacement plans may use the event's original window even if it has passed | The brief fixes the window to the original one. The past-date rule only applies to creating or editing availability and drafts. |
| The backup is `<file>.p2-backup`, then `-2`, `-3` | The original must be kept before the first migrated save, and an older backup must not be lost either. `MigrationTest`. |
| Version is one integer, currently 3 | P1 and P2 wrote no version, so "absent" identifies them. We use 3 to match the release. Unknown versions are rejected instead of guessed at. |

### Assumptions and open points

- We apply the same current/future policy to new draft windows as to availability. The TA's explicit answer covers availability; the draft policy is our additional design choice.
- An old valid record is not corrupt just because time passed. Historical data can reload, but a new edit must use a valid current/future date. To reuse an expired draft, move its window forward.
- We use the computer's local date to decide today. Stored dates and times are not converted between time zones.
- P3 ownership is in the [plan](plan.md#p3-ownership).
- Room closures have no reason or note field. The brief asks only for room, date and times.
- Undo history is still not saved, so a move cannot be undone after a restart. The rescheduling history is saved and shows the earlier plan.
