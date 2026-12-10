/**
 * Logic tier - Emergency Management subsystem.
 * An ambulance unit that can attend at most one emergency at a time.
 */
public class Ambulance {

    private String ambulanceId;
    private boolean available;

    public Ambulance(String ambulanceId, boolean available) {
        this.ambulanceId = ambulanceId;
        this.available = available;
    }

    public String getAmbulanceId() {
        return ambulanceId;
    }

    public boolean isAvailable() {
        return available;
    }

    public void setAvailable(boolean a) {
        this.available = a;
    }

    @Override
    public String toString() {
        return ambulanceId + (available ? " (available)" : " (busy)");
    }
}
