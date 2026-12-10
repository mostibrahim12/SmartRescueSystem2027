/**
 * Logic tier - Hospital Attendance subsystem.
 * A hospital that can receive patients transferred from an emergency.
 */
public class Hospital {

    private String name;
    private int availableBeds;
    private int emergencyCapacity;
    private String specialty;

    public Hospital(String name, int availableBeds, int emergencyCapacity, String specialty) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Hospital name cannot be empty.");
        }
        checkNotNegative(availableBeds, "Available beds");
        checkNotNegative(emergencyCapacity, "Emergency capacity");
        this.name = name.trim();
        this.availableBeds = availableBeds;
        this.emergencyCapacity = emergencyCapacity;
        this.specialty = specialty == null || specialty.trim().isEmpty() ? "General" : specialty.trim();
    }

    /**
     * A hospital can accept a group of patients if it has enough free beds
     * and its emergency department can take that many patients at once.
     */
    public boolean canAccept(int patients) {
        return patients > 0 && availableBeds >= patients && patients <= emergencyCapacity;
    }

    /** Takes beds when patients are admitted. */
    public void admitPatients(int patients) {
        if (!canAccept(patients)) {
            throw new IllegalStateException(name + " cannot accept " + patients + " patient(s).");
        }
        availableBeds -= patients;
    }

    public String getName() {
        return name;
    }

    public int getAvailableBeds() {
        return availableBeds;
    }

    public void setAvailableBeds(int availableBeds) {
        checkNotNegative(availableBeds, "Available beds");
        this.availableBeds = availableBeds;
    }

    public int getEmergencyCapacity() {
        return emergencyCapacity;
    }

    public void setEmergencyCapacity(int emergencyCapacity) {
        checkNotNegative(emergencyCapacity, "Emergency capacity");
        this.emergencyCapacity = emergencyCapacity;
    }

    public String getSpecialty() {
        return specialty;
    }

    public void setSpecialty(String specialty) {
        if (specialty == null || specialty.trim().isEmpty()) {
            throw new IllegalArgumentException("Specialty cannot be empty.");
        }
        this.specialty = specialty.trim();
    }

    private static void checkNotNegative(int value, String what) {
        if (value < 0) {
            throw new IllegalArgumentException(what + " cannot be negative.");
        }
    }

    @Override
    public String toString() {
        return name + " - " + specialty + " (" + availableBeds + " beds free)";
    }
}
