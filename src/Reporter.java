/**
 * Logic tier - People subsystem.
 * A member of the public who reports an emergency.
 */
public class Reporter extends Person {

    public Reporter(String name, String phone) {
        super(name, phone);
    }

    @Override
    public String getRole() {
        return "Reporter";
    }
}
