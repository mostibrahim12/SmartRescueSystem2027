import java.io.IOException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Logic tier - Emergency Management subsystem (the controller).
 *
 * All four GUI screens call this class, and it is the only class that talks to the
 * data tier (FileManager). It uses the People subsystem for reporters, operators and
 * paramedics, and the Hospital Attendance subsystem to find a suitable hospital.
 *
 * Business-rule violations throw IllegalArgumentException / IllegalStateException;
 * storage problems throw IOException. The GUI catches both and shows a message.
 * If saving fails, the change is undone in memory so the screens and the files agree.
 */
public class EmergencySystem {

    public static final String[] TYPES = {"Medical", "Cardiac", "Accident", "Fire", "Crime", "Other"};
    public static final String[] SEVERITIES = {"Low", "Medium", "High", "Critical"};
    public static final String[] SPECIALTIES = {"General", "Trauma", "Burns", "Cardiology"};
    public static final int MAX_PATIENTS = 500;

    private ArrayList<Emergency> emergencies;
    private ArrayList<Ambulance> ambulances;
    private ArrayList<Hospital> hospitals;
    private FileManager fileManager;
    private ArrayList<String> loadWarnings;

    public EmergencySystem(FileManager fileManager) throws IOException {
        this.fileManager = fileManager;
        this.ambulances = fileManager.loadAmbulances();
        this.hospitals = fileManager.loadHospitals();
        this.emergencies = fileManager.loadEmergencies();
        this.loadWarnings = new ArrayList<>(fileManager.getWarnings());
        relinkLoadedEmergencies();
    }

    // ============================================================ use cases

    /** Use case: Report Emergency (includes Generate Incident ID). */
    public Emergency reportEmergency(Reporter reporter, String location, String description,
                                     String type, String severity, int numberOfPatients) throws IOException {
        if (reporter == null) throw new IllegalArgumentException("Reporter details are required.");
        Reporter checked = new Reporter(InputValidator.name(reporter.getName(), "Your name"),
                InputValidator.phone(reporter.getPhone()));
        String loc = InputValidator.text(location, "Location", 3, InputValidator.MAX_LOCATION);
        String desc = InputValidator.text(description, "Description", 5, InputValidator.MAX_DESCRIPTION);
        String t = oneOf(type, TYPES, "Emergency type");
        String sev = oneOf(severity, SEVERITIES, "Severity");
        if (numberOfPatients < 0 || numberOfPatients > MAX_PATIENTS) {
            throw new IllegalArgumentException("Number of patients must be between 0 and " + MAX_PATIENTS + ".");
        }

        Emergency e = new Emergency(generateIncidentId(), loc, desc,
                LocalDateTime.now().withSecond(0).withNano(0), t, sev, numberOfPatients, checked);
        emergencies.add(e);
        try {
            fileManager.saveEmergencies(emergencies);
        } catch (IOException ex) {
            emergencies.remove(e);
            throw ex;
        }
        return e;
    }

    /** Use case: Verify Emergency. Only a newly reported emergency can be verified. */
    public void verifyEmergency(String id, EmergencyOperator operator) throws IOException {
        if (operator == null) throw new IllegalArgumentException("Operator name is required.");
        EmergencyOperator checked = new EmergencyOperator(
                InputValidator.name(operator.getName(), "Operator name"),
                InputValidator.phone(operator.getPhone()));
        Emergency e = getEmergency(id);
        if (e.getStatus() != EmergencyStatus.REPORTED) {
            throw new IllegalStateException(e.getIncidentId() + " is already " + e.getStatus()
                    + " - only REPORTED emergencies can be verified.");
        }
        e.setStatus(EmergencyStatus.VERIFIED);
        e.setOperator(checked);
        try {
            fileManager.saveEmergencies(emergencies);
        } catch (IOException ex) {
            e.setStatus(EmergencyStatus.REPORTED);
            e.setOperator(null);
            throw ex;
        }
    }

    /** Use case: Assign Ambulance (includes Check Ambulance Availability). */
    public void assignAmbulance(String id) throws IOException {
        Emergency e = getEmergency(id);
        if (e.getStatus() != EmergencyStatus.VERIFIED) {
            throw new IllegalStateException("An ambulance can only be assigned to a VERIFIED emergency ("
                    + e.getIncidentId() + " is " + e.getStatus() + ").");
        }
        Ambulance a = checkAmbulanceAvailability();
        a.setAvailable(false);
        e.setAmbulance(a);
        e.setStatus(EmergencyStatus.RESPONDING);
        try {
            fileManager.saveEmergencies(emergencies);
        } catch (IOException ex) {
            a.setAvailable(true);
            e.setAmbulance(null);
            e.setStatus(EmergencyStatus.VERIFIED);
            throw ex;
        }
    }

    /** Included use case: Check Ambulance Availability. Returns the first free unit. */
    public Ambulance checkAmbulanceAvailability() {
        for (Ambulance a : ambulances) {
            if (a.isAvailable()) return a;
        }
        throw new IllegalStateException("No ambulance is available right now. Try again when a unit is free.");
    }

    /** Status update without recording a paramedic (used by Close Emergency). */
    public void updateStatus(String id, EmergencyStatus s) throws IOException {
        updateStatus(id, s, null);
    }

    /**
     * Use case: Update Emergency Status (ambulance team) and Close Emergency (operator).
     * Status can only move forward. Moving from RESPONDING / ON_SCENE to RESOLVED or
     * CLOSED frees the ambulance (closing an already RESOLVED emergency does not, because
     * the unit may already be on another call).
     */
    public void updateStatus(String id, EmergencyStatus s, Paramedic paramedic) throws IOException {
        Paramedic checked = paramedic == null ? null
                : new Paramedic(InputValidator.name(paramedic.getName(), "Paramedic name"),
                        InputValidator.phone(paramedic.getPhone()));
        Emergency e = checkStatusChange(id, s);
        EmergencyStatus current = e.getStatus();

        Paramedic oldParamedic = e.getParamedic();
        boolean freesAmbulance = current.isActive()
                && (s == EmergencyStatus.RESOLVED || s == EmergencyStatus.CLOSED)
                && e.getAmbulance() != null;
        e.setStatus(s);
        if (checked != null) e.setParamedic(checked);
        if (freesAmbulance) e.getAmbulance().setAvailable(true);
        try {
            fileManager.saveEmergencies(emergencies);
        } catch (IOException ex) {
            e.setStatus(current);
            e.setParamedic(oldParamedic);
            if (freesAmbulance) e.getAmbulance().setAvailable(false);
            throw ex;
        }
    }

    /**
     * Checks that the emergency can move to status s without changing anything,
     * so the GUI can ask before doing other work (such as a transfer). Returns the emergency.
     */
    public Emergency checkStatusChange(String id, EmergencyStatus s) {
        Emergency e = getEmergency(id);
        EmergencyStatus current = e.getStatus();
        if (s == null) throw new IllegalArgumentException("Choose a status.");
        if (current == EmergencyStatus.CLOSED) {
            throw new IllegalStateException(e.getIncidentId() + " is already CLOSED.");
        }
        if (s.ordinal() <= current.ordinal()) {
            throw new IllegalStateException("Status can only move forward: " + e.getIncidentId() + " is "
                    + current + ", cannot change to " + s + ".");
        }
        boolean needsAmbulance = s == EmergencyStatus.RESPONDING
                || s == EmergencyStatus.ON_SCENE
                || s == EmergencyStatus.RESOLVED;
        if (needsAmbulance && e.getAmbulance() == null) {
            throw new IllegalStateException("Assign an ambulance to " + e.getIncidentId()
                    + " before setting it to " + s + ".");
        }
        return e;
    }

    /** Use case: Close Emergency. An operator can close at any stage. */
    public void closeEmergency(String id) throws IOException {
        updateStatus(id, EmergencyStatus.CLOSED, null);
    }

    /**
     * Included use case: Find Suitable Hospital.
     * Returns hospitals that can accept all patients, those whose specialty matches the
     * emergency type first, then the ones with the most free beds.
     */
    public ArrayList<Hospital> findSuitableHospitals(String id) {
        final Emergency e = getEmergency(id);
        final String preferred = preferredSpecialty(e.getType());
        ArrayList<Hospital> result = new ArrayList<>();
        for (Hospital h : hospitals) {
            if (h.canAccept(e.getNumberOfPatients())) {
                result.add(h);
            }
        }
        Collections.sort(result, new Comparator<Hospital>() {
            @Override
            public int compare(Hospital a, Hospital b) {
                boolean am = a.getSpecialty().equalsIgnoreCase(preferred);
                boolean bm = b.getSpecialty().equalsIgnoreCase(preferred);
                if (am != bm) return am ? -1 : 1;
                return Integer.compare(b.getAvailableBeds(), a.getAvailableBeds());
            }
        });
        return result;
    }

    /**
     * Extending use case: Transfer Patient to Hospital (only when a hospital visit is required).
     * Allowed only while the ambulance is still with the patients (RESPONDING or ON_SCENE).
     */
    public void transferPatient(String id, Hospital h) throws IOException {
        Emergency e = getEmergency(id);
        if (h == null) throw new IllegalArgumentException("Choose a hospital.");
        if (!hospitals.contains(h)) {
            throw new IllegalArgumentException("Unknown hospital: " + h.getName());
        }
        if (e.getAmbulance() == null) {
            throw new IllegalStateException("No ambulance is attending " + e.getIncidentId() + ".");
        }
        if (!e.getStatus().isActive()) {
            throw new IllegalStateException("Patients can only be transferred while the ambulance is with them "
                    + "(RESPONDING or ON_SCENE) - " + e.getIncidentId() + " is " + e.getStatus() + ".");
        }
        if (e.getHospital() != null) {
            throw new IllegalStateException("Patients of " + e.getIncidentId() + " were already transferred to "
                    + e.getHospital().getName() + ".");
        }
        if (e.getNumberOfPatients() <= 0) {
            throw new IllegalStateException(e.getIncidentId() + " has no patients to transfer.");
        }
        int bedsBefore = h.getAvailableBeds();
        h.admitPatients(e.getNumberOfPatients());   // throws if it cannot accept
        e.setHospital(h);
        try {
            fileManager.saveHospitals(hospitals);
            fileManager.saveEmergencies(emergencies);
        } catch (IOException ex) {
            h.setAvailableBeds(bedsBefore);
            e.setHospital(null);
            try {
                fileManager.saveHospitals(hospitals);   // put the beds back in the file too
            } catch (IOException ignored) {
                // the original error is the one to report
            }
            throw ex;
        }
    }

    /** Use case: Update Hospital Info (hospital staff) - beds only. */
    public void updateHospital(String name, int beds) throws IOException {
        Hospital h = requireHospital(name);
        updateHospital(name, beds, h.getEmergencyCapacity(), h.getSpecialty());
    }

    /** Use case: Update Hospital Info (hospital staff) - beds, emergency capacity and specialty. */
    public void updateHospital(String name, int beds, int capacity, String specialty) throws IOException {
        if (beds < 0) throw new IllegalArgumentException("Available beds cannot be negative.");
        if (capacity < 0) throw new IllegalArgumentException("Emergency capacity cannot be negative.");
        String spec = oneOf(specialty, SPECIALTIES, "Specialty");
        Hospital h = requireHospital(name);
        int oldBeds = h.getAvailableBeds();
        int oldCapacity = h.getEmergencyCapacity();
        String oldSpecialty = h.getSpecialty();
        h.setAvailableBeds(beds);
        h.setEmergencyCapacity(capacity);
        h.setSpecialty(spec);
        try {
            fileManager.saveHospitals(hospitals);
        } catch (IOException ex) {
            h.setAvailableBeds(oldBeds);
            h.setEmergencyCapacity(oldCapacity);
            h.setSpecialty(oldSpecialty);
            throw ex;
        }
    }

    /** Use case: Search Emergency. An empty keyword returns every emergency. */
    public ArrayList<Emergency> searchEmergency(String keyword) {
        if (isBlank(keyword)) return new ArrayList<>(emergencies);
        ArrayList<Emergency> result = new ArrayList<>();
        for (Emergency e : emergencies) {
            if (e.matches(keyword.trim())) result.add(e);
        }
        return result;
    }

    /** Use case: View Assigned Emergency (ambulance team). Closed ones are hidden. */
    public ArrayList<Emergency> getAssignedEmergencies(String ambulanceId) {
        ArrayList<Emergency> result = new ArrayList<>();
        for (Emergency e : emergencies) {
            if (e.getAmbulance() != null
                    && e.getAmbulance().getAmbulanceId().equals(ambulanceId)
                    && e.getStatus() != EmergencyStatus.CLOSED) {
                result.add(e);
            }
        }
        return result;
    }

    // ============================================================ queries

    public ArrayList<Emergency> getEmergencies() { return new ArrayList<>(emergencies); }
    public ArrayList<Ambulance> getAmbulances() { return new ArrayList<>(ambulances); }
    public ArrayList<Hospital> getHospitals() { return new ArrayList<>(hospitals); }

    /** Problems found in the data files that were repaired while loading (empty if none). */
    public ArrayList<String> getLoadWarnings() { return new ArrayList<>(loadWarnings); }

    public int countAvailableAmbulances() {
        int n = 0;
        for (Ambulance a : ambulances) if (a.isAvailable()) n++;
        return n;
    }

    /** Use case: View Emergency. */
    public Emergency getEmergency(String id) {
        if (id != null) {
            for (Emergency e : emergencies) {
                if (e.getIncidentId().equalsIgnoreCase(id.trim())) return e;
            }
        }
        throw new IllegalArgumentException("Emergency not found: " + id);
    }

    public Hospital findHospital(String name) {
        if (name == null) return null;
        for (Hospital h : hospitals) {
            if (h.getName().equalsIgnoreCase(name.trim())) return h;
        }
        return null;
    }

    public Ambulance findAmbulance(String id) {
        if (id == null) return null;
        for (Ambulance a : ambulances) {
            if (a.getAmbulanceId().equalsIgnoreCase(id.trim())) return a;
        }
        return null;
    }

    // ============================================================ helpers

    /**
     * Included use case: Generate Incident ID, e.g. INC-2027-0007.
     * The number restarts at 0001 each year; the year in the id keeps it unique.
     */
    private String generateIncidentId() {
        String prefix = "INC-" + LocalDateTime.now().getYear() + "-";
        int max = 0;
        for (Emergency e : emergencies) {
            String id = e.getIncidentId();
            if (!id.startsWith(prefix)) continue;
            try {
                max = Math.max(max, Integer.parseInt(id.substring(prefix.length())));
            } catch (NumberFormatException ignored) {
                // id written in another format - skip it
            }
        }
        return String.format("%s%04d", prefix, max + 1);
    }

    /** Maps an emergency type to the hospital specialty that suits it best. */
    private static String preferredSpecialty(String type) {
        if (type == null) return "General";
        switch (type.toLowerCase()) {
            case "fire":     return "Burns";
            case "accident": return "Trauma";
            case "crime":    return "Trauma";
            case "cardiac":  return "Cardiology";
            default:         return "General";
        }
    }

    /** Returns the matching allowed value (with its usual spelling) or throws. */
    private static String oneOf(String value, String[] allowed, String field) {
        if (!isBlank(value)) {
            for (String a : allowed) {
                if (a.equalsIgnoreCase(value.trim())) return a;
            }
        }
        List<String> list = Arrays.asList(allowed);
        throw new IllegalArgumentException(field + " must be one of " + list + ".");
    }

    private Hospital requireHospital(String name) {
        Hospital h = findHospital(name);
        if (h == null) throw new IllegalArgumentException("Hospital not found: " + name);
        return h;
    }

    /**
     * FileManager returns placeholder Ambulance / Hospital objects inside emergencies.
     * Swap them for the real shared objects and mark busy ambulances as unavailable.
     * Anything that does not match is repaired and reported in getLoadWarnings().
     */
    private void relinkLoadedEmergencies() {
        for (Emergency e : emergencies) {
            if (e.getAmbulance() != null) {
                String unitId = e.getAmbulance().getAmbulanceId();
                Ambulance real = findAmbulance(unitId);
                if (real == null) {           // unit no longer in the fleet file
                    real = new Ambulance(unitId, true);
                    ambulances.add(real);
                    loadWarnings.add(e.getIncidentId() + " uses ambulance " + unitId
                            + ", which is not in ambulances.txt - it was added to the fleet for this session.");
                }
                e.setAmbulance(real);
                if (e.getStatus().isActive()) {
                    if (!real.isAvailable()) {
                        loadWarnings.add("Ambulance " + unitId + " is on more than one active emergency (including "
                                + e.getIncidentId() + "). Resolve or close the extra one.");
                    }
                    real.setAvailable(false);
                }
            }
            if (e.getHospital() != null) {
                Hospital real = findHospital(e.getHospital().getName());
                if (real == null) {
                    loadWarnings.add(e.getIncidentId() + " was transferred to \"" + e.getHospital().getName()
                            + "\", which is not in hospitals.txt - shown by name only.");
                    real = e.getHospital();
                }
                e.setHospital(real);
            }
        }
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
