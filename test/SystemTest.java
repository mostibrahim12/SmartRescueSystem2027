import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;

/**
 * Plain-Java test of the logic and data tiers (no JUnit needed).
 * Runs every use case end to end against temporary data folders.
 *
 *   javac -d out src/*.java test/SystemTest.java
 *   java -cp out SystemTest
 */
public class SystemTest {

    private static int passed = 0;
    private static final EmergencyOperator OPERATOR = new EmergencyOperator("Omar Hassan", "");
    private static final Paramedic MEDIC = new Paramedic("Nour Adel", "");

    public static void main(String[] args) throws Exception {
        useCases();
        statusAndAmbulanceRules();
        transferRules();
        inputValidation();
        hospitalUpdates();
        fileLoading();
        saveFailures();
        System.out.println("\nAll " + passed + " checks passed.");
    }

    // ------------------------------------------------------------------ every use case end to end

    private static void useCases() throws IOException {
        section("Use cases");
        File dir = freshDir("test-data-tmp");
        EmergencySystem sys = new EmergencySystem(new FileManager(dir.getPath()));
        check(sys.getAmbulances().size() == 5, "default fleet of 5 ambulances");
        check(sys.getHospitals().size() == 4, "default 4 hospitals");

        // Inheritance
        Person p = new Reporter("Sara Ali", "01001234567");
        check(p.getRole().equals("Reporter"), "Reporter role");
        check(OPERATOR.getRole().equals("Emergency Operator"), "Operator role");
        check(MEDIC.getRole().equals("Paramedic"), "Paramedic role");

        // Report Emergency + Generate Incident ID
        Emergency e1 = sys.reportEmergency((Reporter) p, "Tahrir Sq.", "Car crash, 2 injured", "Accident", "High", 2);
        Emergency e2 = sys.reportEmergency(new Reporter("Ali", ""), "Zamalek", "Kitchen fire", "Fire", "Critical", 3);
        String year = String.valueOf(LocalDateTime.now().getYear());
        check(e1.getIncidentId().equals("INC-" + year + "-0001") && e2.getIncidentId().endsWith("-0002"),
                "incident ids generated");
        check(e1.getStatus() == EmergencyStatus.REPORTED, "new emergency is REPORTED");
        expectFail(() -> sys.reportEmergency((Reporter) p, "", "x", "Fire", "Low", 1), "empty location rejected");

        // Assign before verify must fail
        expectFail(() -> sys.assignAmbulance(e1.getIncidentId()), "cannot assign unverified emergency");

        // Verify (records the operator) + Assign (+ Check availability)
        expectFail(() -> sys.verifyEmergency(e1.getIncidentId(), null), "verify needs an operator");
        sys.verifyEmergency(e1.getIncidentId(), OPERATOR);
        check(e1.getOperator() != null && e1.getOperator().getName().equals("Omar Hassan"), "operator recorded on verify");
        expectFail(() -> sys.verifyEmergency(e1.getIncidentId(), OPERATOR), "cannot verify twice");
        sys.assignAmbulance(e1.getIncidentId());
        check(e1.getStatus() == EmergencyStatus.RESPONDING && e1.getAmbulance() != null, "ambulance assigned");
        check(!e1.getAmbulance().isAvailable(), "assigned ambulance is busy");
        check(sys.countAvailableAmbulances() == 4, "4 ambulances left");

        // View Assigned Emergency
        String unit = e1.getAmbulance().getAmbulanceId();
        check(sys.getAssignedEmergencies(unit).size() == 1, "team sees its assigned emergency");

        // Status updates must move forward; paramedic is recorded
        sys.updateStatus(e1.getIncidentId(), EmergencyStatus.ON_SCENE, MEDIC);
        check(e1.getParamedic() != null && e1.getParamedic().getName().equals("Nour Adel"), "paramedic recorded");
        expectFail(() -> sys.updateStatus(e1.getIncidentId(), EmergencyStatus.RESPONDING), "status cannot go back");

        // Find Suitable Hospital: Accident -> Trauma first
        ArrayList<Hospital> suitable = sys.findSuitableHospitals(e1.getIncidentId());
        check(suitable.get(0).getSpecialty().equals("Trauma"), "trauma center suggested first for accident");

        // Transfer Patient
        Hospital trauma = suitable.get(0);
        int before = trauma.getAvailableBeds();
        sys.transferPatient(e1.getIncidentId(), trauma);
        check(trauma.getAvailableBeds() == before - 2, "beds reduced after transfer");
        expectFail(() -> sys.transferPatient(e1.getIncidentId(), trauma), "cannot transfer twice");

        // Resolve frees the ambulance
        sys.updateStatus(e1.getIncidentId(), EmergencyStatus.RESOLVED, MEDIC);
        check(sys.countAvailableAmbulances() == 5, "ambulance freed when RESOLVED");

        // Fire with 3 patients: burns unit preferred
        sys.verifyEmergency(e2.getIncidentId(), OPERATOR);
        sys.assignAmbulance(e2.getIncidentId());
        check(sys.findSuitableHospitals(e2.getIncidentId()).get(0).getSpecialty().equals("Burns"), "burns unit first for fire");

        // Search (also by operator name)
        check(sys.searchEmergency("zamalek").size() == 1, "search by location");
        check(sys.searchEmergency("sara").size() == 1, "search by reporter");
        check(sys.searchEmergency("omar").size() == 2, "search by operator");
        check(sys.searchEmergency("").size() == 2, "empty search returns all");

        // Update hospital info
        sys.updateHospital("City General Hospital", 7);
        check(sys.findHospital("City General Hospital").getAvailableBeds() == 7, "hospital beds updated");
        expectFail(() -> sys.updateHospital("City General Hospital", -1), "negative beds rejected");

        // Close
        sys.closeEmergency(e1.getIncidentId());
        check(e1.getStatus() == EmergencyStatus.CLOSED, "emergency closed");
        check(!sys.getAssignedEmergencies(unit).contains(e1), "closed emergency hidden from team");

        // Persistence: reload everything from the files
        EmergencySystem reloaded = new EmergencySystem(new FileManager(dir.getPath()));
        check(reloaded.getEmergencies().size() == 2, "emergencies reloaded");
        Emergency r1 = reloaded.getEmergency(e1.getIncidentId());
        check(r1.getStatus() == EmergencyStatus.CLOSED && r1.getHospital() != null
                && r1.getHospital().getName().equals(trauma.getName()), "status and hospital persisted");
        check(r1.getOperator().getName().equals("Omar Hassan") && r1.getParamedic().getName().equals("Nour Adel"),
                "operator and paramedic persisted");
        check(reloaded.findHospital("City General Hospital").getAvailableBeds() == 7, "hospital beds persisted");
        check(reloaded.countAvailableAmbulances() == 4, "busy ambulance (e2) restored as unavailable");
        check(reloaded.getEmergency(e2.getIncidentId()).getAmbulance()
                == reloaded.findAmbulance(e2.getAmbulance().getAmbulanceId()), "ambulance objects re-linked");
        check(reloaded.getLoadWarnings().isEmpty(), "no warnings for clean files");
        Emergency e3 = reloaded.reportEmergency(new Reporter("Xavier", ""), "a|b", "line1\nline2", "Other", "Low", 0);
        check(e3.getIncidentId().endsWith("-0003"), "id counter continues after reload");
        check(new EmergencySystem(new FileManager(dir.getPath())).getEmergencies().size() == 3, "special characters saved safely");
        deleteDir(dir);
    }

    // ------------------------------------------------------------------ ambulance availability

    private static void statusAndAmbulanceRules() throws IOException {
        section("Status and ambulance rules");
        File dir = freshDir("test-data-tmp");
        EmergencySystem sys = new EmergencySystem(new FileManager(dir.getPath()));

        // Regression: closing a RESOLVED emergency must not free an ambulance that was re-dispatched
        Emergency done = dispatched(sys, "Medical", 1);
        Ambulance reused = done.getAmbulance();
        sys.updateStatus(done.getIncidentId(), EmergencyStatus.RESOLVED, MEDIC);
        check(reused.isAvailable(), "ambulance freed when its emergency is RESOLVED");
        Emergency next = null;
        while (sys.countAvailableAmbulances() > 0) {      // send every free unit out again
            Emergency n = dispatched(sys, "Medical", 1);
            if (n.getAmbulance() == reused) next = n;
        }
        check(next != null && !reused.isAvailable(), "freed ambulance re-dispatched to a new emergency");
        sys.closeEmergency(done.getIncidentId());
        check(!reused.isAvailable() && sys.countAvailableAmbulances() == 0,
                "closing the RESOLVED emergency keeps the re-dispatched ambulance busy");
        Emergency extra = verified(sys, "Fire", 1);
        expectFail(() -> sys.assignAmbulance(extra.getIncidentId()), "busy ambulance cannot be assigned twice");
        check(new EmergencySystem(new FileManager(dir.getPath())).countAvailableAmbulances() == 0,
                "ambulance availability correct after reload");

        // Closing an active emergency frees its ambulance; closing before dispatch is allowed
        sys.closeEmergency(next.getIncidentId());
        check(reused.isAvailable(), "closing an active emergency frees its ambulance");
        Emergency early = sys.reportEmergency(new Reporter("Mona Samir", ""), "Maadi", "False alarm call", "Other", "Low", 0);
        sys.closeEmergency(early.getIncidentId());
        check(early.getStatus() == EmergencyStatus.CLOSED, "REPORTED emergency can be closed");
        expectFail(() -> sys.updateStatus(early.getIncidentId(), EmergencyStatus.RESOLVED), "CLOSED cannot change");
        final String closedId = next.getIncidentId();
        expectFail(() -> sys.checkStatusChange(closedId, EmergencyStatus.ON_SCENE), "checkStatusChange rejects a closed emergency");
        deleteDir(dir);
    }

    // ------------------------------------------------------------------ transfer rules

    private static void transferRules() throws IOException {
        section("Transfer rules");
        File dir = freshDir("test-data-tmp");
        EmergencySystem sys = new EmergencySystem(new FileManager(dir.getPath()));

        Emergency resolved = dispatched(sys, "Accident", 2);
        sys.updateStatus(resolved.getIncidentId(), EmergencyStatus.RESOLVED, MEDIC);
        Hospital general = sys.findHospital("City General Hospital");
        int beds = general.getAvailableBeds();
        expectFail(() -> sys.transferPatient(resolved.getIncidentId(), general), "no transfer after RESOLVED");
        check(general.getAvailableBeds() == beds, "beds unchanged after refused transfer");

        Emergency active = dispatched(sys, "Fire", 1);
        expectFail(() -> sys.transferPatient(active.getIncidentId(), new Hospital("Ghost Clinic", 10, 10, "General")),
                "transfer to a hospital not in the system rejected");
        sys.transferPatient(active.getIncidentId(), general);   // RESPONDING is allowed
        check(active.getHospital() == general, "transfer while RESPONDING works");

        Emergency none = dispatched(sys, "Other", 0);
        expectFail(() -> sys.transferPatient(none.getIncidentId(), general), "no transfer for 0 patients");

        Emergency tooMany = dispatched(sys, "Medical", 50);
        check(sys.findSuitableHospitals(tooMany.getIncidentId()).isEmpty(), "no hospital for more patients than capacity");
        deleteDir(dir);
    }

    // ------------------------------------------------------------------ input validation

    private static void inputValidation() throws IOException {
        section("Input validation");
        File dir = freshDir("test-data-tmp");
        EmergencySystem sys = new EmergencySystem(new FileManager(dir.getPath()));

        expectFail(() -> sys.reportEmergency(new Reporter("123 !!", ""), "Giza", "Car crash", "Accident", "Low", 1), "name with digits/symbols rejected");
        expectFail(() -> sys.reportEmergency(new Reporter("A", ""), "Giza", "Car crash", "Accident", "Low", 1), "one-letter name rejected");
        expectFail(() -> sys.reportEmergency(new Reporter("Ali", "abc"), "Giza", "Car crash", "Accident", "Low", 1), "phone with letters rejected");
        expectFail(() -> sys.reportEmergency(new Reporter("Ali", "0100"), "Giza", "Car crash", "Accident", "Low", 1), "too-short phone rejected");
        expectFail(() -> sys.reportEmergency(new Reporter("Ali", ""), "12", "Car crash", "Accident", "Low", 1), "too-short location rejected");
        expectFail(() -> sys.reportEmergency(new Reporter("Ali", ""), "Giza", "1234567", "Accident", "Low", 1), "description without words rejected");
        expectFail(() -> sys.reportEmergency(new Reporter("Ali", ""), "Giza", "Car crash", "Earthquake", "Low", 1), "unknown type rejected");
        expectFail(() -> sys.reportEmergency(new Reporter("Ali", ""), "Giza", "Car crash", "Accident", "Extreme", 1), "unknown severity rejected");
        expectFail(() -> sys.reportEmergency(new Reporter("Ali", ""), "Giza", "Car crash", "Accident", "Low", 501), "too many patients rejected");
        expectFail(() -> sys.reportEmergency(new Reporter("Ali", ""), "Giza", "Car crash", "Accident", "Low", -1), "negative patients rejected");
        check(sys.getEmergencies().isEmpty(), "nothing saved by rejected reports");

        Emergency ok = sys.reportEmergency(new Reporter("  Hana   O'Brien-Mostafa ", "+20 100-123-4567"),
                "Giza", "Car crash", "accident", "high", 1);
        check(ok.getReporter().getName().equals("Hana O'Brien-Mostafa"), "name trimmed and spaces collapsed");
        check(ok.getReporter().getPhone().equals("+201001234567"), "phone normalised");
        check(ok.getType().equals("Accident") && ok.getSeverity().equals("High"), "type and severity normalised");

        Emergency arabic = sys.reportEmergency(new Reporter("منى سمير", ""), "ميدان التحرير", "حريق في المطبخ", "Fire", "Low", 1);
        check(arabic.getReporter().getName().equals("منى سمير"), "Arabic name accepted");
        Emergency back = new EmergencySystem(new FileManager(dir.getPath())).getEmergency(arabic.getIncidentId());
        check(back.getReporter().getName().equals("منى سمير") && back.getLocation().equals("ميدان التحرير"),
                "Arabic text survives save and reload (UTF-8)");

        expectFail(() -> sys.verifyEmergency(ok.getIncidentId(), new EmergencyOperator("007", "")), "invalid operator name rejected");
        check(ok.getStatus() == EmergencyStatus.REPORTED, "failed verify changes nothing");
        deleteDir(dir);
    }

    // ------------------------------------------------------------------ hospital info

    private static void hospitalUpdates() throws IOException {
        section("Hospital info");
        File dir = freshDir("test-data-tmp");
        EmergencySystem sys = new EmergencySystem(new FileManager(dir.getPath()));

        sys.updateHospital("Northside Burns Unit", 20, 9, "trauma");
        Hospital h = sys.findHospital("Northside Burns Unit");
        check(h.getAvailableBeds() == 20 && h.getEmergencyCapacity() == 9 && h.getSpecialty().equals("Trauma"),
                "beds, capacity and specialty updated");
        expectFail(() -> sys.updateHospital("Northside Burns Unit", 5, -1, "General"), "negative capacity rejected");
        expectFail(() -> sys.updateHospital("Northside Burns Unit", 5, 5, "Dentistry"), "unknown specialty rejected");
        expectFail(() -> sys.updateHospital("Nowhere Hospital", 5), "unknown hospital rejected");
        check(h.getAvailableBeds() == 20 && h.getEmergencyCapacity() == 9, "rejected update changes nothing");
        Hospital r = new EmergencySystem(new FileManager(dir.getPath())).findHospital("Northside Burns Unit");
        check(r.getEmergencyCapacity() == 9 && r.getSpecialty().equals("Trauma"), "capacity and specialty persisted");
        expectFail(() -> new Hospital("Bad", -5, 1, "General"), "Hospital rejects negative beds");
        deleteDir(dir);
    }

    // ------------------------------------------------------------------ loading files

    private static void fileLoading() throws Exception {
        section("Loading data files");
        String year = String.valueOf(LocalDateTime.now().getYear());

        // Old 12-field format + ids from another year + a missing ambulance and hospital
        File dir = freshDir("test-data-tmp");
        write(dir, "hospitals.txt", "# name|beds|capacity|specialty\nOnly One|5|5|General\n");
        write(dir, "ambulances.txt", "AMB-01\nAMB-01\nAMB-02\n");
        write(dir, "emergencies.txt",
                "INC-2020-0042|Old Rd|Old incident|2020-01-01T10:00|Medical|Low|1|RESOLVED|AMB-09|Gone Hospital|Ali Hassan|\n");
        EmergencySystem sys = new EmergencySystem(new FileManager(dir.getPath()));
        check(sys.getEmergencies().size() == 1, "old 12-field line still loads");
        check(sys.getAmbulances().size() == 3, "duplicate ambulance skipped, missing one added");
        check(sys.getLoadWarnings().size() == 3, "warnings for duplicate ambulance, missing ambulance and missing hospital");
        Emergency n = sys.reportEmergency(new Reporter("Ali Hassan", ""), "Giza", "New incident", "Other", "Low", 1);
        check(n.getIncidentId().equals("INC-" + year + "-0001"), "numbering restarts each year");

        // Two active emergencies on one ambulance (data written by the old bug)
        write(dir, "emergencies.txt",
                "INC-2026-0001|A St|Incident one|2026-11-20T08:15|Medical|Low|1|RESPONDING|AMB-01||Ali Hassan|||\n"
                        + "INC-2026-0002|B St|Incident two|2026-11-20T09:15|Medical|Low|1|ON_SCENE|AMB-01||Ali Hassan|||\n");
        write(dir, "hospitals.txt", "Only One|5|5|General\n");
        write(dir, "ambulances.txt", "AMB-01\nAMB-02\n");
        check(new EmergencySystem(new FileManager(dir.getPath())).getLoadWarnings().size() == 1,
                "warning for an ambulance on two active emergencies");

        // Invalid files are refused with a clear error (the files are not overwritten)
        write(dir, "hospitals.txt", "Bad Hospital|-5|2|General\n");
        expectIOFail(dir, "negative beds in hospitals.txt refused");
        write(dir, "hospitals.txt", "Same|5|5|General\nsame|3|3|Trauma\n");
        expectIOFail(dir, "duplicate hospital refused");
        write(dir, "hospitals.txt", "Only One|5|5|General\n");
        write(dir, "emergencies.txt",
                "INC-2026-0001|A St|One|2026-11-20T08:15|Medical|Low|1|REPORTED|||Ali Hassan|||\n"
                        + "INC-2026-0001|B St|Two|2026-11-20T09:15|Medical|Low|1|REPORTED|||Ali Hassan|||\n");
        expectIOFail(dir, "duplicate incident id refused");
        write(dir, "emergencies.txt", "INC-2026-0001|A St|One|2026-11-20T08:15|Medical|Low|-2|REPORTED|||Ali Hassan|||\n");
        expectIOFail(dir, "negative patients refused");
        write(dir, "emergencies.txt", "INC-2026-0001|A St|One|2026-11-20T08:15|Medical|Low|1|RESPONDING|||Ali Hassan|||\n");
        expectIOFail(dir, "RESPONDING without ambulance refused");
        write(dir, "emergencies.txt", "﻿# header written by Notepad\nINC-2026-0001|A St|One|2026-11-20T08:15|Medical|Low|1|REPORTED|||Ali Hassan|||\n");
        check(new EmergencySystem(new FileManager(dir.getPath())).getEmergencies().size() == 1, "UTF-8 byte-order mark ignored");

        // The shipped sample data loads without warnings
        File shipped = new File("data");
        if (new File(shipped, "emergencies.txt").exists()) {
            EmergencySystem sample = new EmergencySystem(new FileManager(shipped.getPath()));
            check(sample.getEmergencies().size() == 3 && sample.getLoadWarnings().isEmpty(), "shipped sample data loads cleanly");
        }
        deleteDir(dir);
    }

    // ------------------------------------------------------------------ failed saves are undone

    private static void saveFailures() throws IOException {
        section("Failed saves");
        File dir = freshDir("test-data-tmp");
        EmergencySystem sys = new EmergencySystem(new FileManager(dir.getPath()));
        Emergency e = verified(sys, "Accident", 2);

        // A folder named like the temporary file makes every save of emergencies.txt fail
        File blocker = new File(dir, "emergencies.txt.tmp");
        check(blocker.mkdir(), "simulate a disk error");

        expectIOFailure(() -> sys.reportEmergency(new Reporter("Ali Hassan", ""), "Giza", "Car crash", "Accident", "Low", 1),
                "report fails when the file cannot be saved");
        check(sys.getEmergencies().size() == 1, "failed report is not kept in memory");
        expectIOFailure(() -> sys.assignAmbulance(e.getIncidentId()), "assign fails when the file cannot be saved");
        check(e.getStatus() == EmergencyStatus.VERIFIED && e.getAmbulance() == null
                && sys.countAvailableAmbulances() == 5, "failed assign is undone");

        blocker.delete();
        sys.assignAmbulance(e.getIncidentId());
        blocker.mkdir();
        Hospital h = sys.findSuitableHospitals(e.getIncidentId()).get(0);
        int beds = h.getAvailableBeds();
        expectIOFailure(() -> sys.transferPatient(e.getIncidentId(), h), "transfer fails when the file cannot be saved");
        check(h.getAvailableBeds() == beds && e.getHospital() == null, "failed transfer is undone");
        expectIOFailure(() -> sys.updateStatus(e.getIncidentId(), EmergencyStatus.RESOLVED, MEDIC), "status update fails when the file cannot be saved");
        check(e.getStatus() == EmergencyStatus.RESPONDING && !e.getAmbulance().isAvailable(), "failed status update is undone");
        blocker.delete();

        EmergencySystem reloaded = new EmergencySystem(new FileManager(dir.getPath()));
        check(reloaded.getEmergencies().size() == 1
                && reloaded.findHospital(h.getName()).getAvailableBeds() == beds, "files unchanged by failed saves");
        deleteDir(dir);
    }

    // ------------------------------------------------------------------ helpers

    private interface Failing { void run() throws Exception; }

    private static Emergency verified(EmergencySystem sys, String type, int patients) throws IOException {
        Emergency e = sys.reportEmergency(new Reporter("Test Reporter", ""), "Test street", "Test incident", type, "Low", patients);
        sys.verifyEmergency(e.getIncidentId(), OPERATOR);
        return e;
    }

    private static Emergency dispatched(EmergencySystem sys, String type, int patients) throws IOException {
        Emergency e = verified(sys, type, patients);
        sys.assignAmbulance(e.getIncidentId());
        return e;
    }

    private static void section(String name) {
        System.out.println("\n" + name);
    }

    private static void check(boolean condition, String what) {
        if (!condition) throw new AssertionError("FAILED: " + what);
        passed++;
        System.out.println("  ok  " + what);
    }

    private static void expectFail(Failing f, String what) {
        try {
            f.run();
        } catch (IllegalArgumentException | IllegalStateException ex) {
            check(true, what);
            return;
        } catch (Exception ex) {
            throw new AssertionError("FAILED: " + what + " (wrong exception " + ex + ")");
        }
        throw new AssertionError("FAILED: " + what + " (no exception)");
    }

    private static void expectIOFailure(Failing f, String what) {
        try {
            f.run();
        } catch (IOException ex) {
            check(true, what);
            return;
        } catch (Exception ex) {
            throw new AssertionError("FAILED: " + what + " (wrong exception " + ex + ")");
        }
        throw new AssertionError("FAILED: " + what + " (no exception)");
    }

    private static void expectIOFail(File dir, String what) {
        expectIOFailure(() -> new EmergencySystem(new FileManager(dir.getPath())), what);
    }

    private static void write(File dir, String name, String content) throws IOException {
        try (Writer w = new OutputStreamWriter(new FileOutputStream(new File(dir, name)), StandardCharsets.UTF_8)) {
            w.write(content);
        }
    }

    private static File freshDir(String name) {
        File dir = new File(name);
        deleteDir(dir);
        dir.mkdirs();
        return dir;
    }

    private static void deleteDir(File dir) {
        File[] files = dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (f.isDirectory()) deleteDir(f);
                else f.delete();
            }
        }
        dir.delete();
    }
}
