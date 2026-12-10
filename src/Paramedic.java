/**
 * Logic tier - People subsystem.
 * Member of an ambulance team who updates the status of assigned emergencies.
 */
public class Paramedic extends Person {

    public Paramedic(String name, String phone) {
        super(name, phone);
    }

    @Override
    public String getRole() {
        return "Paramedic";
    }
}
