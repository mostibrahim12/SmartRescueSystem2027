/**
 * Logic tier - People subsystem.
 * Control-room operator who views, verifies, dispatches, searches and closes emergencies.
 */
public class EmergencyOperator extends Person {

    public EmergencyOperator(String name, String phone) {
        super(name, phone);
    }

    @Override
    public String getRole() {
        return "Emergency Operator";
    }
}
