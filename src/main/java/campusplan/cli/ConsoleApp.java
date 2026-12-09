package campusplan.cli;

import campusplan.application.CampusPlanService;
import campusplan.application.ReplacementPreview;
import campusplan.application.scheduling.Suggestion;
import campusplan.application.scheduling.SuggestionResult;
import campusplan.domain.AttendanceResponse;
import campusplan.domain.Availability;
import campusplan.domain.DraftEvent;
import campusplan.domain.EventStatus;
import campusplan.domain.Feature;
import campusplan.domain.RescheduleRecord;
import campusplan.domain.Room;
import campusplan.domain.RoomClosure;
import campusplan.domain.Student;
import campusplan.persistence.CsvFiles;
import campusplan.persistence.Storage;

import java.io.BufferedReader;
import java.io.EOFException;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Reader;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public final class ConsoleApp {
    private static final int BOX_WIDTH = 64;
    // the service owns the records; the menu just collects input and shows results
    private final CampusPlanService service;
    // sample data stays separate from the user's saved data
    private final Storage seed;
    private final BufferedReader input;
    private final PrintWriter out;
    // this stays true until the current changes have actually been saved
    private boolean dirty;

    public ConsoleApp(CampusPlanService service, Storage seed, Reader input, PrintWriter out) {
        this.service = service;
        this.seed = seed;
        // every menu reads from the same input, including the tests
        this.input = new BufferedReader(input);
        this.out = out;
    }

    public void run() throws IOException {
        boolean running = true;
        // each action returns here, so a bad entry does not end the app
        while (running) {
            try {
                printMainMenu();
                switch (read("Choice")) {
                    case "1" -> students();
                    case "2" -> rooms();
                    case "3" -> availability();
                    case "4" -> drafts();
                    case "5" -> loadSampleData();
                    case "6" -> save();
                    case "7" -> scheduling(); // open the scheduling menu
                    case "8" -> undo(); // go back one change
                    case "9" -> redo(); // put the last undone change back
                    // exit can return true when the user cancels the exit prompt
                    case "0" -> running = exit();
                    default -> out.println("Choose a listed option.");
                }
            } catch (EOFException end) {
                out.println("\nInput ended.");
                // input can end halfway through a form, so only save completed changes
                if (dirty) {
                    out.println("Saving pending changes before closing.");
                    try {
                        save();
                    } catch (IOException error) {
                        // there is no more input to retry with, so report the failed save
                        out.println("Pending changes could not be saved: " + error.getMessage());
                        out.flush();
                        throw error;
                    }
                }
                running = false;
            } catch (IllegalArgumentException error) {
                // show validation errors and let the next menu choice try again
                out.println("\n  Error: " + error.getMessage());
            } catch (IOException error) {
                // keep the app open so saving can be tried again
                out.println("\n  Storage error: " + error.getMessage());
                out.println("  Changes are still in memory. Try Save again or make a backup before restarting.");
            }
        }
        // flush the last message before returning control to the terminal
        out.println("CampusPlan closed.");
        out.flush();
    }

    private void printMainMenu() {
        heading("CampusPlan | P3");
        var state = service.state();
        // count all events here, including cancelled ones
        boxRow(String.format("%d students  /  %d rooms  /  %d events", state.students().size(),
                state.rooms().size(), state.events().size()));
        boxRow("Status: " + (dirty ? "Unsaved changes" : "No pending changes"));
        // count the scheduled events whose room is closed during their time
        int flagged = service.eventsNeedingReplan().size();
        if (flagged > 0) {
            // keep this on the first screen so a closure is not missed
            String count = flagged == 1 ? " event overlaps" : " events overlap";
            boxRow("NEEDS_REPLAN: " + flagged + count + " a room closure. See [7].");
        }
        if (state.isEmpty()) {
            boxRow("No saved records. Select [5] to load sample data.");
        }
        menuSection("WORKSPACE");
        option("1", "Students", "Create, edit and search");
        option("2", "Rooms", "Browse and filter");
        option("3", "Availability", "View and update times");
        option("4", "Draft events", "Create and edit plans");
        menuSection("SCHEDULING");
        option("7", "Scheduling", "Suggestions, closures, replans");
        option("8", "Undo", service.canUndo() ? "Reverse the last change" : "Nothing to undo");
        option("9", "Redo", service.canRedo() ? "Reapply the undone change" : "Nothing to redo");
        menuSection("DATA");
        option("5", "Load sample data");
        option("6", "Save changes");
        border();
        option("0", "Exit");
        border();
    }

    private void loadSampleData() throws IOException {
        var sample = seed.load();
        // a missing sample file loads as empty, which is not useful to import
        if (sample.isEmpty()) {
            throw new IllegalArgumentException("Sample data is empty or the sample file is missing.");
        }
        // the service stops samples from replacing records that are already there
        service.loadSeed(sample);
        // loading samples changes the session too, so they still need saving
        changed("Sample data loaded.");
    }

    private void students() throws IOException {
        heading("Students");
        option("1", "List students");
        option("2", "Create student");
        option("3", "Edit student");
        option("4", "Search students");
        border();
        option("0", "Back");
        border();
        out.println();
        switch (read("Choice")) {
            case "1" -> printStudents(service.state().students());
            case "2" -> {
                String name = read("Name");
                // let the service validate the email and create the student id
                Student student = service.createStudent(name, read("Email"));
                changed("Student created: " + student.id());
            }
            case "3" -> {
                // choose the record before asking for its replacement fields
                Student student = selectStudent();
                String name = read("Name [" + student.name() + "]");
                String email = read("Email [" + student.email() + "]");
                // blank fields keep the old values, and the student keeps the same id
                service.editStudent(student.id(), name.isEmpty() ? student.name() : name,
                        email.isEmpty() ? student.email() : email);
                changed("Student updated: " + student.id());
            }
            // search uses the current records, including edits that are not saved yet
            case "4" -> printStudents(service.searchStudents(read("Partial name or email")));
            case "0" -> { }
            default -> out.println("Choose a listed option.");
        }
    }

    private void rooms() throws IOException {
        heading("Rooms | open 08:00-22:00");
        option("1", "List rooms");
        option("2", "Filter rooms");
        border();
        option("0", "Back");
        border();
        out.println();
        String choice = read("Choice");
        // backing out should not ask for any filter values
        if (choice.equals("0")) {
            return;
        }
        if (!choice.equals("1") && !choice.equals("2")) {
            out.println("Choose a listed option.");
            return;
        }
        // listing uses the widest filter; only option 2 asks for restrictions
        int capacity = choice.equals("2") ? integer("Minimum capacity") : 1;
        Set<Feature> required = choice.equals("2") ? features() : Set.of();
        // the service checks capacity and makes sure every requested feature matches
        var matches = service.filterRooms(capacity, required);
        section("ROOM CATALOGUE");
        if (matches.isEmpty()) {
            out.println("No rooms match these requirements.");
        }
        // keep room ids visible even though this menu does not edit rooms
        for (var room : matches) {
            out.printf("    %s | %d seats | %s%n", room.name(), room.capacity(),
                    featureNames(room.features()));
            out.println("      ID: " + room.id());
            out.println();
        }
    }

    private void availability() throws IOException {
        heading("Availability");
        option("1", "View availability");
        option("2", "Replace one date");
        border();
        option("0", "Back");
        border();
        out.println();
        String choice = read("Choice");
        if (choice.equals("0")) {
            return;
        }
        if (!choice.equals("1") && !choice.equals("2")) {
            out.println("Choose a listed option.");
            return;
        }
        // both actions work on one selected student
        Student student = selectStudent();
        if (choice.equals("1")) {
            printAvailability(student);
        } else {
            replaceAvailability(student);
        }
    }

    private void printAvailability(Student student) {
        // show only this student's intervals, across all their recorded dates
        var intervals = service.state().availability().stream()
                .filter(interval -> interval.studentId().equals(student.id())).toList();
        section("AVAILABILITY / " + student.name());
        out.println("  Student ID: " + student.id());
        out.println();
        if (intervals.isEmpty()) {
            out.println("No availability recorded.");
        }
        // show the dates as well, since one student can have several days recorded
        if (!intervals.isEmpty()) {
            out.printf("    %-12s %s%n", "DATE", "AVAILABLE");
            out.printf("    %-12s %s%n", "----------", "-----------");
            intervals.forEach(interval -> out.printf("    %-12s %s-%s%n", interval.date(), interval.start(), interval.end()));
        }
    }

    private void replaceAvailability(Student student) throws IOException {
        // replacing one date leaves the student's other dates alone
        LocalDate date = date("Date (YYYY-MM-DD, today or later)");
        int count = integer("Number of intervals (0 clears this date)");
        // there are at most 28 half-hour slots between 08:00 and 22:00
        if (count < 0 || count > 28) {
            throw new IllegalArgumentException("Enter 0-28 intervals for one date.");
        }
        // finish reading the form first so bad input cannot leave half an update
        List<Availability> intervals = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            LocalTime start = time("Interval " + (i + 1) + " start (HH:MM)");
            LocalTime end = time("Interval " + (i + 1) + " end (HH:MM)");
            // the interval checks its times before it can reach the service
            intervals.add(new Availability(student.id(), date, start, end));
        }
        // an empty list clears the date; overlapping or touching intervals get merged
        var merged = service.setAvailability(student.id(), date, intervals);
        changed("Availability updated for " + student.name() + " on " + date + ".");
        // print the merged result so the user can see what was kept
        merged.forEach(interval -> out.printf("%s-%s%n", interval.start(), interval.end()));
    }

    private void drafts() throws IOException {
        heading("Draft events");
        option("1", "List drafts");
        option("2", "Create draft");
        option("3", "Edit draft");
        option("4", "View details");
        border();
        option("0", "Back");
        border();
        out.println();
        switch (read("Choice")) {
            case "1" -> printEvents();
            // the same form handles a new draft or an existing draft
            case "2" -> editDraft(null);
            case "3" -> editDraft(selectEvent());
            case "4" -> printEvent(selectEvent());
            case "0" -> { }
            default -> out.println("Choose a listed option.");
        }
    }

    private void editDraft(DraftEvent current) throws IOException {
        // show the old fields first when this is an edit
        if (current != null) {
            printEvent(current);
            out.println("Enter replacement planning fields below. The event ID stays the same.");
        }
        String title = read("Title");
        // the form uses menu numbers, then turns those into student ids
        List<String> invitees = readInviteeIds();
        LocalDate start = date("First date (YYYY-MM-DD, today or later)");
        LocalDate end = date("Last date (YYYY-MM-DD)");
        // keep all the planning fields local until the whole form has been read
        int duration = integer("Duration in minutes (30-180, steps of 30)");
        Set<Feature> required = features();
        int minimum = integer("Minimum attendance");
        // only a new draft gets a new id; editing passes the existing id back
        DraftEvent event = current == null
                ? service.createDraft(title, invitees, start, end, duration, required, minimum)
                : service.editDraft(current.id(), title, invitees, start, end, duration, required, minimum);
        // mark it changed only after the service accepts the completed form
        changed("Draft " + (current == null ? "created" : "updated") + ": " + event.id());
        printEvent(event);
    }

    private List<String> readInviteeIds() throws IOException {
        printStudents(service.state().students());
        out.println("  Choose 2-20 different students from the list above.");
        out.println("  Use the number before each name, not their ID, name or email.");
        out.println("  Example: 1,2 selects the first and second students.");
        String selected = read("Student list numbers, separated by commas");
        List<String> invitees = new ArrayList<>();
        // keep empty entries so a trailing comma is caught as bad input too
        for (String number : selected.split(",", -1)) {
            int index = parseInteger(number.trim(), "Student list number");
            // store the actual id, not the position shown in the menu
            invitees.add(at(service.state().students(), index, "student").id());
        }
        return invitees;
    }

    private Student selectStudent() throws IOException {
        // show the list again so the selection uses the current ordering
        printStudents(service.state().students());
        return at(service.state().students(), integer("Student number"), "student");
    }

    private DraftEvent selectEvent() throws IOException {
        // select from the current list, including newly created drafts
        printEvents();
        return at(service.state().events(), integer("Event number"), "event");
    }

    private <T> T at(List<T> items, int number, String kind) {
        // reject the menu number before using it as a list position
        if (number < 1 || number > items.size()) {
            throw new IllegalArgumentException("Choose a listed " + kind + " number.");
        }
        // menu numbers start at 1, but list positions start at 0
        return items.get(number - 1);
    }

    private void printStudents(List<Student> students) {
        section("STUDENT RECORDS");
        // an empty search or list should still give the user a clear result
        if (students.isEmpty()) {
            out.println("No students found.");
        }
        for (int i = 0; i < students.size(); i++) {
            var student = students.get(i);
            // the number is for choosing a row; the id belongs to the stored record
            out.printf("    %d. %s | %s%n", i + 1, student.name(), student.email());
            out.println("       ID: " + student.id());
            out.println();
        }
    }

    private void printEvents() {
        printEventList(service.state().events(), "EVENT RECORDS", "No events.");
    }

    // the filtered list uses this screen too
    private void printEventList(List<DraftEvent> events, String title, String emptyMessage) {
        section(title);
        if (events.isEmpty()) {
            out.println(emptyMessage);
        }
        for (int i = 0; i < events.size(); i++) {
            var event = events.get(i);
            // add the marker when the event's room is closed during its time
            String flag = service.needsReplan(event.id()) ? " | NEEDS_REPLAN" : "";
            out.printf("    %d. %s | %s%s%n", i + 1, event.title(), event.status(), flag);
            if (event.isScheduled()) {
                out.printf("       %s %s-%s | %s%n", event.scheduledDate(), event.startTime(), event.endTime(),
                        roomName(event.roomId()));
            } else {
                out.printf("       %s to %s | %d minutes%n", event.startDate(), event.endDate(), event.durationMinutes());
            }
            out.println("       ID: " + event.id());
            out.println();
        }
    }

    private String roomName(String roomId) {
        for (var room : service.state().rooms()) {
            if (room.id().equals(roomId)) {
                return room.name();
            }
        }
        return roomId; // still show the id if the room is missing
    }

    private void printEvent(DraftEvent event) {
        section(event.status() == EventStatus.DRAFT ? "DRAFT DETAILS" : "EVENT DETAILS");
        // show the id here too so an edited draft can be recognised later
        out.println("  Title: " + event.title());
        out.println("  ID: " + event.id());
        out.println("  Status: " + event.status());
        if (event.isScheduled()) {
            out.printf("  Scheduled: %s %s-%s in %s%n", event.scheduledDate(), event.startTime(), event.endTime(),
                    roomName(event.roomId()));
            // the flag comes from the current closures, so it is never saved with the event
            for (RoomClosure closure : service.closuresAffecting(event.id())) {
                // one line for each closure that overlaps the booking
                out.printf("  Flag: NEEDS_REPLAN (%s is closed %s-%s)%n", roomName(closure.roomId()),
                        closure.start(), closure.end());
            }
        }
        // count how many times this event has been moved before
        int moves = service.reschedulingHistory(event.id()).size();
        if (moves > 0) {
            String times = moves == 1 ? " time" : " times";
            out.println("  Rescheduled: " + moves + times + " (see rescheduling history)");
        }
        out.println();
        // show the planning window and constraints before the invitee responses
        out.printf("  Window: %s to %s | Duration: %d minutes%n", event.startDate(), event.endDate(), event.durationMinutes());
        out.printf("  Minimum attendance: %d of %d%n", event.minimumAttendance(), event.inviteeIds().size());
        out.println("  Required features: " + featureNames(event.requiredFeatures()));
        section("INVITEES");
        // a reply says what someone chose, availability says if they can make it
        for (String id : event.inviteeIds()) {
            out.println("    " + service.student(id).name() + " | " + event.responses().get(id));
        }
        var replies = event.responses().values();
        int accepted = Collections.frequency(replies, AttendanceResponse.ACCEPTED);
        int declined = Collections.frequency(replies, AttendanceResponse.DECLINED);
        int pending = Collections.frequency(replies, AttendanceResponse.PENDING);
        out.printf("%n  Responses: %d accepted, %d declined, %d pending%n", accepted, declined, pending);
        if (event.isScheduled()) { // availability needs an actual time to check
            var eligible = service.eligibleStudents(event.id());
            var eligibleNames = eligible.stream().map(Student::name).toList();
            String guestList = eligibleNames.isEmpty() ? "none" : String.join(", ", eligibleNames);
            out.printf("  Eligible to attend: %d of %d (%s)%n", eligible.size(),
                    event.inviteeIds().size(), guestList);
        }
    }

    private void scheduling() throws IOException {
        heading("Scheduling");
        option("1", "Suggest times and rooms", "For a draft");
        option("2", "Record a response", "Accept, decline, pending");
        option("3", "Cancel an event");
        option("4", "List events", "Filter by status and date");
        option("5", "Export a roster", "CSV file");
        option("6", "View event details");
        // the p3 options for closed rooms and moving events
        option("7", "Room closures", "Add, remove, affected events");
        option("8", "Reschedule an event", "Preview a replacement plan");
        option("9", "Rescheduling history", "Earlier plans of an event");
        border();
        option("0", "Back");
        border();
        out.println();
        switch (read("Choice")) {
            case "1" -> suggest();
            case "2" -> respond();
            case "3" -> cancel();
            case "4" -> listEvents();
            case "5" -> exportRoster();
            case "6" -> printEvent(selectEvent());
            // closures get their own small menu
            case "7" -> closures();
            case "8" -> reschedule();
            // history only needs the event, so pick one and print it
            case "9" -> printHistory(selectEvent());
            case "0" -> { } // zero returns to the main menu
            default -> out.println("Choose a listed option.");
        }
    }

    private void suggest() throws IOException {
        DraftEvent event = selectEvent();
        SuggestionResult result = service.suggestions(event.id());
        section("SUGGESTIONS / " + event.title());
        if (result.isEmpty()) {
            out.println("  " + result.noResultReport());
            return;
        }
        List<Suggestion> suggestions = result.suggestions(); // keep the order the planner gave us
        printSuggestions(suggestions);
        String choice = read("Suggestion number to book (blank to skip)");
        if (choice.isEmpty()) { // blank means they were just looking
            return;
        }
        Suggestion chosen = at(suggestions, parseInteger(choice, "Suggestion number"), "suggestion");
        var candidate = chosen.candidate();
        // send the room and date back for a final check
        DraftEvent scheduled = service.confirmSuggestion(event.id(), candidate.room().id(), candidate.date(),
                candidate.start());
        changed("Scheduled " + scheduled.title() + " in " + candidate.room().name() + " on "
                + scheduled.scheduledDate() + " " + scheduled.startTime() + "-" + scheduled.endTime()
                + ". Responses stay PENDING until recorded.");
    }

    // drafts and replacement plans list their options the same way
    private void printSuggestions(List<Suggestion> suggestions) {
        for (int i = 0; i < suggestions.size(); i++) {
            Suggestion suggestion = suggestions.get(i);
            var candidate = suggestion.candidate();
            // number each option so the user can pick it by its number
            out.printf("  %d. %s | %s %s-%s | %d seats%n", i + 1, candidate.room().name(), candidate.date(),
                    candidate.start(), candidate.end(), candidate.room().capacity());
            out.println("     " + suggestion.explanation());
            // list who is free for this room and time
            List<String> canAttend = suggestion.eligible().stream().map(Student::name).toList();
            out.println("     Can attend: " + names(canAttend));
            for (var ineligible : suggestion.ineligible()) {
                // give the reason beside each name
                out.println("     Cannot attend: " + ineligible.student().name() + " (" + ineligible.reason() + ")");
            }
            out.println();
        }
    }

    private void closures() throws IOException {
        heading("Room closures");
        option("1", "List closures");
        option("2", "Add a closure");
        option("3", "Remove a closure");
        option("4", "Events needing replan", "Scheduled events in a closed room");
        border();
        option("0", "Back");
        border();
        out.println();
        // each option is its own method so this menu stays short
        switch (read("Choice")) {
            case "1" -> printClosures();
            case "2" -> addClosure();
            case "3" -> removeClosure();
            case "4" -> printAffectedEvents();
            case "0" -> { }
            default -> out.println("Choose a listed option.");
        }
    }

    private void printClosures() {
        section("ROOM CLOSURES");
        List<RoomClosure> closures = service.closures();
        // still print something when there is nothing to list
        if (closures.isEmpty()) {
            out.println("No closures recorded.");
        }
        for (int i = 0; i < closures.size(); i++) {
            RoomClosure closure = closures.get(i);
            // show the room name instead of its id so the list is easy to read
            out.printf("    %d. %s | %s %s-%s%n", i + 1, roomName(closure.roomId()), closure.date(),
                    closure.start(), closure.end());
            out.println("       ID: " + closure.id());
            out.println();
        }
    }

    private void addClosure() throws IOException {
        List<Room> rooms = service.state().rooms();
        section("ROOMS");
        // there is nothing to close until some rooms are loaded
        if (rooms.isEmpty()) {
            out.println("No rooms. Load the sample data first.");
        }
        // number the rooms so the user can pick one by its number
        for (int i = 0; i < rooms.size(); i++) {
            out.printf("    %d. %s | %d seats%n", i + 1, rooms.get(i).name(), rooms.get(i).capacity());
        }
        out.println();
        Room room = at(rooms, integer("Room number"), "room");
        // read the whole form before changing anything
        LocalDate day = date("Date (YYYY-MM-DD)");
        LocalTime start = time("Closed from (HH:MM)");
        LocalTime end = time("Closed until (HH:MM)");
        // the service rejects a duplicate; a closure that only overlaps another one is allowed
        RoomClosure closure = service.addClosure(room.id(), day, start, end);
        changed("Closed " + room.name() + " on " + day + " " + start + "-" + end + ".");
        // only name the events this closure touches, not ones flagged by an older closure
        List<String> affected = new ArrayList<>();
        for (DraftEvent event : service.eventsNeedingReplan()) {
            if (service.closuresAffecting(event.id()).contains(closure)) {
                affected.add(event.title());
            }
        }
        if (affected.isEmpty()) {
            out.println("  No scheduled event is affected.");
        } else {
            // the events keep their room and replies until someone moves or cancels them
            out.println("  Flagged NEEDS_REPLAN: " + names(affected) + ". Reservations and responses were kept.");
        }
    }

    private void removeClosure() throws IOException {
        // show the list first so the user can see the numbers
        printClosures();
        RoomClosure closure = at(service.closures(), integer("Closure number"), "closure");
        service.removeClosure(closure.id());
        // removing the closure also clears any flag it caused
        changed("Removed the closure of " + roomName(closure.roomId()) + " on " + closure.date() + " "
                + closure.start() + "-" + closure.end() + ".");
    }

    private void printAffectedEvents() {
        // the service works out which scheduled events sit in a closed room
        List<DraftEvent> affected = service.eventsNeedingReplan();
        section("EVENTS NEEDING REPLAN");
        if (affected.isEmpty()) {
            out.println("No scheduled event overlaps a closure.");
        }
        for (int i = 0; i < affected.size(); i++) {
            DraftEvent event = affected.get(i);
            // every event here is scheduled and flagged, so say that on the first line
            out.printf("    %d. %s | SCHEDULED | NEEDS_REPLAN%n", i + 1, event.title());
            out.printf("       %s %s-%s | %s%n", event.scheduledDate(), event.startTime(), event.endTime(),
                    roomName(event.roomId()));
            // then list each closure that gets in the way
            for (RoomClosure closure : service.closuresAffecting(event.id())) {
                out.printf("       Closed %s-%s%n", closure.start(), closure.end());
            }
            out.println();
        }
    }

    private void reschedule() throws IOException {
        DraftEvent event = selectEvent();
        // the service refuses drafts and cancelled events, since they have no plan to move
        SuggestionResult result = service.replacementSuggestions(event.id());
        section("REPLACEMENT PLANS / " + event.title());
        // show the plan the event has right now before listing other options
        boolean flagged = service.needsReplan(event.id());
        String flag = flagged ? " | NEEDS_REPLAN" : "";
        out.printf("  Current plan: %s | %s %s-%s%s%n%n", roomName(event.roomId()), event.scheduledDate(),
                event.startTime(), event.endTime(), flag);
        if (result.isEmpty()) {
            // explain why nothing was found, then say what happens to the event
            out.println("  " + result.noResultReport());
            if (flagged) {
                out.println("  The event keeps its room and time and stays flagged NEEDS_REPLAN.");
            } else {
                out.println("  The event keeps its room and time.");
            }
            // with nowhere to move it, the only other choice is to cancel it
            String answer = read("Cancel \"" + event.title() + "\" instead? (yes/no)").toLowerCase(Locale.ROOT);
            if (answer.equals("yes") || answer.equals("y")) {
                // same as the cancel option, so the room is freed and replies are kept
                service.cancelEvent(event.id(), true);
                changed("Cancelled " + event.title() + ". Its room is free and its responses are kept.");
            } else {
                out.println("\n  Nothing was changed.");
            }
            return;
        }
        // list the other options the same way normal suggestions are shown
        List<Suggestion> suggestions = result.suggestions();
        printSuggestions(suggestions);
        String choice = read("Replacement number to preview (blank to keep the current plan)");
        // a blank answer keeps the event where it is
        if (choice.isEmpty()) {
            out.println("\n  Nothing was changed.");
            return;
        }
        // turn the menu number into the chosen room and time
        Suggestion chosen = at(suggestions, parseInteger(choice, "Replacement number"), "replacement");
        var candidate = chosen.candidate();
        // the preview only reads the data, so nothing changes until the user confirms
        ReplacementPreview preview = service.previewReplacement(event.id(), candidate.room().id(),
                candidate.date(), candidate.start());
        printPreview(preview);
        String answer = read("Confirm this replacement? (yes/no)").toLowerCase(Locale.ROOT);
        // anything other than yes backs out with no changes
        if (!answer.equals("yes") && !answer.equals("y")) {
            out.println("\n  Preview cancelled. Nothing was changed.");
            return;
        }
        // the service works the preview out again, so a plan that went stale is refused here
        DraftEvent moved = service.confirmReplacement(preview);
        // a new date or time resets the replies, a room-only move keeps them
        String responses = preview.timeChanged() ? "Every response was reset to PENDING."
                : "The time did not change, so responses were kept.";
        changed("Rescheduled " + moved.title() + " to " + preview.newRoom().name() + " on "
                + moved.scheduledDate() + " " + moved.startTime() + "-" + moved.endTime() + ". "
                + responses + " The old plan is in the rescheduling history.");
    }

    private void printPreview(ReplacementPreview preview) {
        section("PREVIEW / " + preview.title());
        // put the old and new plans one above the other so they are easy to compare
        out.printf("  Current:  %s | %s %s-%s%n", preview.oldRoom().name(), preview.oldDate(), preview.oldStart(),
                preview.oldEnd());
        out.printf("  Proposed: %s | %s %s-%s%n%n", preview.newRoom().name(), preview.newDate(), preview.newStart(),
                preview.newEnd());
        // who can come to the new plan, and who can come now but could not after the move
        List<String> canAttend = preview.eligible().stream().map(Student::name).toList();
        List<String> losing = preview.losingEligibility().stream().map(Student::name).toList();
        out.println("  Can attend the proposed plan: " + names(canAttend));
        out.println("  Would lose eligibility: " + names(losing));
        // explain what happens to the replies that were already recorded
        if (!preview.timeChanged()) {
            out.println("  Responses: kept, because only the room changes.");
        } else if (preview.responsesToReset().isEmpty()) {
            out.println("  Responses: all PENDING already, so none change.");
        } else {
            // list each reply that would go back to PENDING, with what it was before
            List<String> resets = new ArrayList<>();
            for (var reset : preview.responsesToReset()) {
                resets.add(reset.student().name() + " (" + reset.response() + ")");
            }
            out.println("  Responses reset to PENDING: " + names(resets));
        }
        out.println();
    }

    private void printHistory(DraftEvent event) {
        List<RescheduleRecord> history = service.reschedulingHistory(event.id());
        section("RESCHEDULING HISTORY / " + event.title());
        // drafts and events that never moved have no history yet
        if (history.isEmpty()) {
            out.println("  This event has not been rescheduled.");
        }
        for (int i = 0; i < history.size(); i++) {
            RescheduleRecord entry = history.get(i);
            // show where the event was and where it went for each move
            out.printf("  %d. Was: %s | %s %s-%s%n", i + 1, roomName(entry.oldRoomId()), entry.oldDate(),
                    entry.oldStart(), entry.oldEnd());
            out.printf("     Became: %s | %s %s-%s%n", roomName(entry.newRoomId()), entry.newDate(),
                    entry.newStart(), entry.newEnd());
            // list replies in invitee order so the same event always prints the same way
            List<String> replies = new ArrayList<>();
            for (String id : event.inviteeIds()) {
                if (entry.oldResponses().containsKey(id)) {
                    replies.add(service.student(id).name() + " " + entry.oldResponses().get(id));
                }
            }
            out.println("     Responses before the move: " + names(replies));
            // a time change reset the replies, a room-only move kept them
            if (entry.timeChanged()) {
                out.println("     Responses were reset to PENDING.");
            } else {
                out.println("     Room-only change, responses were kept.");
            }
            out.println();
        }
    }

    private void respond() throws IOException {
        DraftEvent event = selectEvent();
        if (!event.isScheduled()) {
            throw new IllegalArgumentException("Responses can only be recorded for a scheduled event.");
        }
        for (int i = 0; i < event.inviteeIds().size(); i++) {
            String id = event.inviteeIds().get(i);
            out.printf("    %d. %s | %s%n", i + 1, service.student(id).name(), event.responses().get(id));
        }
        // turn the menu number back into a student id
        String studentId = at(event.inviteeIds(), integer("Invitee number"), "invitee");
        String value = read("Response (ACCEPTED, DECLINED, PENDING)").toUpperCase(Locale.ROOT);
        AttendanceResponse response;
        try {
            response = AttendanceResponse.valueOf(value);
        } catch (IllegalArgumentException error) {
            throw new IllegalArgumentException("Response must be ACCEPTED, DECLINED or PENDING.");
        }
        service.recordResponse(event.id(), studentId, response);
        changed("Recorded " + response + " for " + service.student(studentId).name() + ".");
    }

    private void cancel() throws IOException {
        DraftEvent event = selectEvent();
        // include the title so they can double check
        String answer = read("Cancel \"" + event.title() + "\" and free its room? (yes/no)").toLowerCase(Locale.ROOT);
        if (!answer.equals("yes") && !answer.equals("y")) {
            out.println("\n  Cancellation declined. Nothing was changed.");
            return;
        }
        service.cancelEvent(event.id(), true);
        changed("Cancelled " + event.title() + ". Its room is free and its responses are kept.");
    }

    private void listEvents() throws IOException {
        String statusText = read("Status (DRAFT, SCHEDULED, CANCELLED; blank for all)").toUpperCase(Locale.ROOT);
        EventStatus status = null; // a blank filter stays null so the service includes every match
        if (!statusText.isEmpty()) {
            try {
                status = EventStatus.valueOf(statusText);
            } catch (IllegalArgumentException error) {
                throw new IllegalArgumentException("Status must be DRAFT, SCHEDULED or CANCELLED.");
            }
        }
        String dateText = read("Date (YYYY-MM-DD; blank for all)");
        LocalDate date = null;
        if (!dateText.isEmpty()) {
            try {
                date = LocalDate.parse(dateText);
            } catch (DateTimeParseException error) {
                throw new IllegalArgumentException("Use a valid date in YYYY-MM-DD format.");
            }
        }
        printEventList(service.listEvents(status, date), "EVENTS", "No events match.");
    }

    private void exportRoster() throws IOException {
        DraftEvent event = selectEvent();
        String csv = service.rosterCsv(event.id());
        String defaultPath = "exports/" + event.id() + ".csv"; // give each event its own default file
        String name = read("File path (blank for " + defaultPath + ")");
        Path path = Path.of(name.isEmpty() ? defaultPath : name);
        Path written = CsvFiles.write(path, csv);
        // exporting just reads the event, so there's nothing extra to save
        out.println("\n  Roster exported to " + written);
    }

    private void undo() {
        changed("Undid: " + service.undo()); // only mark it changed if undo worked
    }

    private void redo() {
        changed("Redid: " + service.redo());
    }

    private String names(List<String> names) {
        return names.isEmpty() ? "nobody" : String.join(", ", names);
    }

    private Set<Feature> features() throws IOException {
        String value = read("Features (WHITEBOARD, PROJECTOR, ACCESSIBLE; blank for none)");
        Set<Feature> result = EnumSet.noneOf(Feature.class);
        // leaving this blank means there are no required room features
        if (!value.isEmpty()) {
            for (String item : value.split(",", -1)) {
                try {
                    // accept different letter cases and spaces around each feature
                    result.add(Feature.valueOf(item.trim().toUpperCase(Locale.ROOT)));
                } catch (IllegalArgumentException error) {
                    // show which entry failed instead of exposing the enum error
                    throw new IllegalArgumentException("Unknown feature: " + item.trim());
                }
            }
        }
        return result;
    }

    private String featureNames(Set<Feature> features) {
        // keep the display order stable, even if the set was built in another order
        return features.isEmpty() ? "none" : features.stream().sorted().map(Enum::name)
                .reduce((first, next) -> first + ", " + next).orElse("none");
    }

    private LocalDate date(String prompt) throws IOException {
        try {
            return LocalDate.parse(read(prompt));
        } catch (DateTimeParseException error) {
            // turn the parser's message into the format the menu expects
            throw new IllegalArgumentException("Use a valid date in YYYY-MM-DD format.");
        }
    }

    private LocalTime time(String prompt) throws IOException {
        try {
            return LocalTime.parse(read(prompt));
        } catch (DateTimeParseException error) {
            // actual time boundaries are checked when the interval is created
            throw new IllegalArgumentException("Use a valid time in HH:MM format.");
        }
    }

    private int integer(String prompt) throws IOException {
        // reuse the same number check for menu selections and planning fields
        return parseInteger(read(prompt), prompt);
    }

    private int parseInteger(String value, String label) {
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException error) {
            // include the field name so the user knows which number was wrong
            throw new IllegalArgumentException(label + " must be a whole number.");
        }
    }

    private String read(String prompt) throws IOException {
        out.print("  " + prompt + " > ");
        // print the prompt before waiting for input, even without a newline
        out.flush();
        String line = input.readLine();
        // eof is different from a blank answer and is handled by the main loop
        if (line == null) {
            throw new EOFException();
        }
        // ignore accidental spaces around an answer
        return line.trim();
    }

    private void heading(String title) {
        // use one layout for the main menu and each submenu
        out.println();
        border();
        int padding = Math.max(0, (BOX_WIDTH - title.length()) / 2);
        boxRow(" ".repeat(padding) + title);
        border();
    }

    private void section(String title) {
        heading(title);
        out.println();
    }

    private void menuSection(String title) {
        border();
        boxRow(title);
    }

    private void border() {
        out.println("  +" + "-".repeat(BOX_WIDTH + 2) + "+");
    }

    private void boxRow(String text) {
        // wrap long record headings instead of letting them break the right border.
        while (text.length() > BOX_WIDTH) {
            int split = text.lastIndexOf(' ', BOX_WIDTH);
            if (split <= 0) {
                split = BOX_WIDTH;
            }
            out.printf("  | %-" + BOX_WIDTH + "s |%n", text.substring(0, split));
            text = text.substring(split).stripLeading();
        }
        out.printf("  | %-" + BOX_WIDTH + "s |%n", text);
    }

    private void option(String key, String label) {
        boxRow("  [" + key + "] " + label);
    }

    private void option(String key, String label, String description) {
        boxRow(String.format("  [%s] %-18s %s", key, label, description));
    }

    private void changed(String message) {
        // successful edits need a save, but viewing records does not
        dirty = true;
        out.println("\n  " + message);
    }

    private void save() throws IOException {
        service.save();
        // only clear this after saving works, so a failed save keeps the reminder
        dirty = false;
        out.println("\n  Saved.");
        // only the first save of a p2 file makes a backup, so tell the user where it went
        service.lastBackup().ifPresent(backup ->
                out.println("  The original P2 file was kept as " + backup + "."));
    }

    private boolean exit() throws IOException {
        // there is nothing to ask about when the session has no unsaved changes
        if (!dirty) {
            return false;
        }
        // true keeps the main loop running; false actually exits
        return switch (read("Save changes before exit? (yes/no/cancel)").toLowerCase(Locale.ROOT)) {
            case "yes", "y" -> {
                // if this fails, the main loop handles the error and stays open
                save();
                yield false;
            }
            case "no", "n" -> {
                // discard the session changes only when the user chooses to
                out.println("Closing without saving changes.");
                yield false;
            }
            // cancel or an unrecognised answer returns to the main menu
            default -> true;
        };
    }
}
