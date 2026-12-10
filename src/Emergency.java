import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Logic tier - Emergency Management subsystem.
 * One reported incident. It is reported by one Reporter, verified by 0..1
 * EmergencyOperator, attended by 0..1 Ambulance (whose Paramedic updates it)
 * and may be transferred to 0..1 Hospital.
 */
public class Emergency {

    public static final DateTimeFormatter DISPLAY_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private String incidentId;
    private String location;
    private String description;
    private LocalDateTime dateTime;
    private String type;
    private String severity;
    private int numberOfPatients;
    private EmergencyStatus status;

    private Reporter reporter;
    private EmergencyOperator operator;
    private Paramedic paramedic;
    private Ambulance ambulance;
    private Hospital hospital;

    public Emergency(String incidentId, String location, String description, LocalDateTime dateTime,
                     String type, String severity, int numberOfPatients, Reporter reporter) {
        this.incidentId = incidentId;
        this.location = location;
        this.description = description;
        this.dateTime = dateTime;
        this.type = type;
        this.severity = severity;
        this.numberOfPatients = numberOfPatients;
        this.reporter = reporter;
        this.status = EmergencyStatus.REPORTED;
    }

    public void setStatus(EmergencyStatus s) {
        this.status = s;
    }

    /** The operator who verified the emergency. */
    public void setOperator(EmergencyOperator op) {
        this.operator = op;
    }

    /** The paramedic who last updated the status. */
    public void setParamedic(Paramedic p) {
        this.paramedic = p;
    }

    public void setAmbulance(Ambulance a) {
        this.ambulance = a;
    }

    public void setHospital(Hospital h) {
        this.hospital = h;
    }

    public String getIncidentId() { return incidentId; }
    public String getLocation() { return location; }
    public String getDescription() { return description; }
    public LocalDateTime getDateTime() { return dateTime; }
    public String getType() { return type; }
    public String getSeverity() { return severity; }
    public int getNumberOfPatients() { return numberOfPatients; }
    public EmergencyStatus getStatus() { return status; }
    public Reporter getReporter() { return reporter; }
    public EmergencyOperator getOperator() { return operator; }
    public Paramedic getParamedic() { return paramedic; }
    public Ambulance getAmbulance() { return ambulance; }
    public Hospital getHospital() { return hospital; }

    /** True if the keyword appears in any of the searchable fields (case-insensitive). */
    public boolean matches(String keyword) {
        String k = keyword.toLowerCase();
        return incidentId.toLowerCase().contains(k)
                || location.toLowerCase().contains(k)
                || description.toLowerCase().contains(k)
                || type.toLowerCase().contains(k)
                || severity.toLowerCase().contains(k)
                || status.name().toLowerCase().contains(k)
                || (reporter != null && reporter.getName().toLowerCase().contains(k))
                || (operator != null && operator.getName().toLowerCase().contains(k))
                || (paramedic != null && paramedic.getName().toLowerCase().contains(k))
                || (ambulance != null && ambulance.getAmbulanceId().toLowerCase().contains(k))
                || (hospital != null && hospital.getName().toLowerCase().contains(k));
    }

    /** Multi-line summary used by the "View Emergency" dialogs. */
    public String getDetails() {
        StringBuilder sb = new StringBuilder();
        sb.append("Incident ID:  ").append(incidentId).append('\n');
        sb.append("Date/Time:    ").append(dateTime.format(DISPLAY_FORMAT)).append('\n');
        sb.append("Status:       ").append(status).append('\n');
        sb.append("Type:         ").append(type).append('\n');
        sb.append("Severity:     ").append(severity).append('\n');
        sb.append("Patients:     ").append(numberOfPatients).append('\n');
        sb.append("Location:     ").append(location).append('\n');
        sb.append("Description:  ").append(description).append('\n');
        if (reporter != null) {
            sb.append("Reported by:  ").append(reporter.getName());
            if (!reporter.getPhone().isEmpty()) {
                sb.append(" (").append(reporter.getPhone()).append(')');
            }
            sb.append('\n');
        }
        sb.append("Verified by:  ").append(operator == null ? "-" : operator.getName()).append('\n');
        sb.append("Ambulance:    ").append(ambulance == null ? "-" : ambulance.getAmbulanceId()).append('\n');
        sb.append("Paramedic:    ").append(paramedic == null ? "-" : paramedic.getName()).append('\n');
        sb.append("Hospital:     ").append(hospital == null ? "-" : hospital.getName());
        return sb.toString();
    }

    @Override
    public String toString() {
        return incidentId + " - " + type + " at " + location + " [" + status + "]";
    }
}
