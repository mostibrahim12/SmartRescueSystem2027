import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Data tier - File Storage subsystem.
 * The ONLY class that reads and writes the text files:
 *   emergencies.txt  (read/write)
 *   ambulances.txt   (read only - the fleet list)
 *   hospitals.txt    (read/write)
 *
 * Every line is one record, fields separated by '|'. Lines starting with '#' are comments.
 * Files are read and written as UTF-8 (so Arabic names are kept). Each save writes a
 * temporary file first and then replaces the old one, so a failed save never leaves a
 * half-written file.
 * All methods throw IOException so the presentation tier can show the error to the user.
 */
public class FileManager {

    private static final String SEP = "|";
    private static final String SEP_REGEX = "\\|";

    private static final String EMERGENCY_HEADER =
            "# incidentId|location|description|dateTime|type|severity|patients|status|ambulanceId|hospital"
                    + "|reporterName|reporterPhone|verifiedBy|paramedic";
    private static final String HOSPITAL_HEADER = "# name|availableBeds|emergencyCapacity|specialty";

    private final File emergenciesFile;
    private final File ambulancesFile;
    private final File hospitalsFile;
    private final ArrayList<String> warnings = new ArrayList<>();

    public FileManager() {
        this("data");
    }

    public FileManager(String dataDirectory) {
        File dir = new File(dataDirectory);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        emergenciesFile = new File(dir, "emergencies.txt");
        ambulancesFile = new File(dir, "ambulances.txt");
        hospitalsFile = new File(dir, "hospitals.txt");
    }

    /** Problems that were skipped while loading (for example a duplicate ambulance id). */
    public ArrayList<String> getWarnings() {
        return new ArrayList<>(warnings);
    }

    // ------------------------------------------------------------------ save

    /**
     * Format: incidentId|location|description|dateTime|type|severity|patients|status|
     *         ambulanceId|hospitalName|reporterName|reporterPhone|verifiedBy|paramedic
     */
    public void saveEmergencies(ArrayList<Emergency> list) throws IOException {
        ArrayList<String> lines = new ArrayList<>();
        lines.add(EMERGENCY_HEADER);
        for (Emergency e : list) {
            String[] f = {
                    e.getIncidentId(),
                    e.getLocation(),
                    e.getDescription(),
                    e.getDateTime().toString(),
                    e.getType(),
                    e.getSeverity(),
                    String.valueOf(e.getNumberOfPatients()),
                    e.getStatus().name(),
                    e.getAmbulance() == null ? "" : e.getAmbulance().getAmbulanceId(),
                    e.getHospital() == null ? "" : e.getHospital().getName(),
                    e.getReporter() == null ? "" : e.getReporter().getName(),
                    e.getReporter() == null ? "" : e.getReporter().getPhone(),
                    e.getOperator() == null ? "" : e.getOperator().getName(),
                    e.getParamedic() == null ? "" : e.getParamedic().getName()
            };
            lines.add(join(f));
        }
        writeLines(emergenciesFile, lines);
    }

    /** Format: name|availableBeds|emergencyCapacity|specialty */
    public void saveHospitals(ArrayList<Hospital> list) throws IOException {
        ArrayList<String> lines = new ArrayList<>();
        lines.add(HOSPITAL_HEADER);
        for (Hospital h : list) {
            String[] f = {
                    h.getName(),
                    String.valueOf(h.getAvailableBeds()),
                    String.valueOf(h.getEmergencyCapacity()),
                    h.getSpecialty()
            };
            lines.add(join(f));
        }
        writeLines(hospitalsFile, lines);
    }

    // ------------------------------------------------------------------ load

    /**
     * Loads emergencies. The ambulance and hospital attached to each emergency are
     * returned as lightweight placeholder objects holding only the id / name;
     * EmergencySystem re-links them to the real objects after loading.
     * Lines in the older 12-field format (without verifiedBy / paramedic) are still accepted.
     */
    public ArrayList<Emergency> loadEmergencies() throws IOException {
        ArrayList<Emergency> list = new ArrayList<>();
        if (!emergenciesFile.exists()) {
            return list;
        }
        Set<String> ids = new HashSet<>();
        List<String> lines = readLines(emergenciesFile);
        for (int i = 0; i < lines.size(); i++) {
            int lineNo = i + 1;
            String line = lines.get(i);
            if (skip(line)) continue;
            String[] f = line.split(SEP_REGEX, -1);
            if (f.length != 12 && f.length != 14) {
                throw new IOException("emergencies.txt line " + lineNo + ": expected 14 fields, found " + f.length);
            }
            try {
                String id = f[0].trim();
                if (id.isEmpty()) throw new IllegalArgumentException("incident id is empty");
                if (!ids.add(id.toUpperCase())) throw new IllegalArgumentException("duplicate incident id " + id);
                int patients = Integer.parseInt(f[6].trim());
                if (patients < 0) throw new IllegalArgumentException("number of patients is negative");
                Reporter reporter = f[10].trim().isEmpty() ? null : new Reporter(f[10], f[11]);
                Emergency e = new Emergency(id, f[1], f[2], LocalDateTime.parse(f[3].trim()),
                        f[4], f[5], patients, reporter);
                e.setStatus(EmergencyStatus.valueOf(f[7].trim()));
                if (!f[8].trim().isEmpty()) e.setAmbulance(new Ambulance(f[8].trim(), false));
                if (!f[9].trim().isEmpty()) e.setHospital(new Hospital(f[9], 0, 0, ""));
                if (f.length == 14) {
                    if (!f[12].trim().isEmpty()) e.setOperator(new EmergencyOperator(f[12], ""));
                    if (!f[13].trim().isEmpty()) e.setParamedic(new Paramedic(f[13], ""));
                }
                if (e.getStatus().ordinal() >= EmergencyStatus.RESPONDING.ordinal()
                        && e.getStatus() != EmergencyStatus.CLOSED && e.getAmbulance() == null) {
                    throw new IllegalArgumentException("status " + e.getStatus() + " needs an ambulance id");
                }
                list.add(e);
            } catch (DateTimeParseException | IllegalArgumentException ex) {
                throw new IOException("emergencies.txt line " + lineNo + " is invalid: " + ex.getMessage(), ex);
            }
        }
        return list;
    }

    /**
     * Format: ambulanceId   (one per line).
     * Availability is not stored - EmergencySystem works it out from the active emergencies.
     * If the file is missing a default fleet is used. Duplicate ids are skipped with a warning.
     */
    public ArrayList<Ambulance> loadAmbulances() throws IOException {
        ArrayList<Ambulance> list = new ArrayList<>();
        if (!ambulancesFile.exists()) {
            for (int i = 1; i <= 5; i++) {
                list.add(new Ambulance(String.format("AMB-%02d", i), true));
            }
            return list;
        }
        Set<String> ids = new HashSet<>();
        List<String> lines = readLines(ambulancesFile);
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            if (skip(line)) continue;
            String id = line.split(SEP_REGEX, -1)[0].trim();
            if (id.isEmpty()) continue;
            if (!ids.add(id.toUpperCase())) {
                warnings.add("ambulances.txt line " + (i + 1) + ": ambulance " + id + " is listed twice - skipped.");
                continue;
            }
            list.add(new Ambulance(id, true));
        }
        if (list.isEmpty()) {
            throw new IOException("ambulances.txt does not list any ambulance.");
        }
        return list;
    }

    /** If the file is missing a default list of hospitals is used. */
    public ArrayList<Hospital> loadHospitals() throws IOException {
        ArrayList<Hospital> list = new ArrayList<>();
        if (!hospitalsFile.exists()) {
            list.add(new Hospital("City General Hospital", 40, 10, "General"));
            list.add(new Hospital("St. Mary Trauma Center", 15, 6, "Trauma"));
            list.add(new Hospital("Northside Burns Unit", 8, 4, "Burns"));
            list.add(new Hospital("Heart & Lung Institute", 12, 3, "Cardiology"));
            return list;
        }
        Set<String> names = new HashSet<>();
        List<String> lines = readLines(hospitalsFile);
        for (int i = 0; i < lines.size(); i++) {
            int lineNo = i + 1;
            String line = lines.get(i);
            if (skip(line)) continue;
            String[] f = line.split(SEP_REGEX, -1);
            if (f.length != 4) {
                throw new IOException("hospitals.txt line " + lineNo + ": expected 4 fields, found " + f.length);
            }
            try {
                Hospital h = new Hospital(f[0], Integer.parseInt(f[1].trim()),
                        Integer.parseInt(f[2].trim()), f[3]);
                if (!names.add(h.getName().toUpperCase())) {
                    throw new IllegalArgumentException("hospital \"" + h.getName() + "\" is listed twice");
                }
                list.add(h);
            } catch (NumberFormatException ex) {
                throw new IOException("hospitals.txt line " + lineNo + " has an invalid number.", ex);
            } catch (IllegalArgumentException ex) {
                throw new IOException("hospitals.txt line " + lineNo + " is invalid: " + ex.getMessage(), ex);
            }
        }
        return list;
    }

    // --------------------------------------------------------------- helpers

    private static List<String> readLines(File file) throws IOException {
        List<String> lines = new ArrayList<>();
        try (BufferedReader in = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = in.readLine()) != null) {
                if (lines.isEmpty() && line.startsWith("﻿")) {
                    line = line.substring(1);       // byte-order mark added by some editors
                }
                lines.add(line);
            }
        }
        return lines;
    }

    /** Writes to a temporary file first, then swaps it in, so the old file survives a failed save. */
    private static void writeLines(File file, List<String> lines) throws IOException {
        File dir = file.getAbsoluteFile().getParentFile();
        if (dir != null && !dir.exists() && !dir.mkdirs()) {
            throw new IOException("Cannot create folder " + dir);
        }
        File tmp = new File(dir, file.getName() + ".tmp");
        try (BufferedWriter out = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(tmp), StandardCharsets.UTF_8))) {
            for (String line : lines) {
                out.write(line);
                out.newLine();
            }
        }
        try {
            Files.move(tmp.toPath(), file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static boolean skip(String line) {
        String t = line.trim();
        return t.isEmpty() || t.startsWith("#");
    }

    /** Removes characters that would break the one-record-per-line format. */
    private static String clean(String s) {
        if (s == null) return "";
        return s.replace(SEP, "/").replace("\r", " ").replace("\n", " ");
    }

    private static String join(String[] fields) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) sb.append(SEP);
            sb.append(clean(fields[i]));
        }
        return sb.toString();
    }
}
