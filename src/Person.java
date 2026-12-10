/**
 * Logic tier - People subsystem.
 * Abstract base class for every person that interacts with SmartRescue 2027.
 * Reporter, EmergencyOperator and Paramedic inherit name, phone and getName()
 * and each one overrides getRole().
 */
public abstract class Person {

    protected String name;
    protected String phone;

    public Person(String name, String phone) {
        if (name == null || name.trim().isEmpty()) {
            throw new IllegalArgumentException("Name cannot be empty.");
        }
        this.name = name.trim();
        this.phone = phone == null ? "" : phone.trim();
    }

    public String getName() {
        return name;
    }

    public String getPhone() {
        return phone;
    }

    /** Each subclass describes its own role in the system. */
    public abstract String getRole();

    @Override
    public String toString() {
        return name + " (" + getRole() + ")";
    }
}
