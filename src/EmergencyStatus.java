/**
 * Logic tier - Emergency Management subsystem.
 * The life cycle of an emergency, in order.
 */
public enum EmergencyStatus {
    REPORTED,
    VERIFIED,
    RESPONDING,
    ON_SCENE,
    RESOLVED,
    CLOSED;

    /** True while an ambulance is still busy with the emergency. */
    public boolean isActive() {
        return this == RESPONDING || this == ON_SCENE;
    }
}
