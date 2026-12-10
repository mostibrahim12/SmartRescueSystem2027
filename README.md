# SmartRescue 2027 – Smart City Emergency Response System

Java Swing implementation of the Part 1 design (use case diagram, class diagram, 3-tier architecture).
Plain Java, no libraries; compiles on Java 8 or newer.

## Run

From the project folder:

- Windows: double-click `run.bat`
- macOS / Linux: `./run.sh`
- Manually: `javac -d out src/*.java` then `java -cp out MainGUI`

In IntelliJ / Eclipse / NetBeans, mark `src` as the source folder and run `MainGUI`.
Keep the working directory as the project folder so the app finds `data/`.

## Tests

```
javac -d out src/*.java test/SystemTest.java
java -cp out SystemTest
```
Runs every use case end to end (102 checks) against temporary folders: business rules, input validation, saving and reloading, invalid files, and failed saves being undone.

## Structure (3 tiers)

| Tier | Subsystem | Classes |
|---|---|---|
| Presentation | GUI (Report, Operator, Ambulance Team, Hospital screens) | `MainGUI` |
| Logic | Emergency Management | `EmergencySystem`, `Emergency`, `EmergencyStatus`, `Ambulance` |
| Logic | Hospital Attendance | `Hospital` |
| Logic | People | `Person` (abstract), `Reporter`, `EmergencyOperator`, `Paramedic` |
| Logic | Input rules | `InputValidator` |
| Data | File Storage | `FileManager` → `data/emergencies.txt`, `data/ambulances.txt`, `data/hospitals.txt` |

`MainGUI` only calls `EmergencySystem`; only `EmergencySystem` calls `FileManager`; only `FileManager` touches the files.

## Use cases → where they live

| Actor | Use case | Screen | Method |
|---|---|---|---|
| Reporter | Report Emergency (includes Generate Incident ID) | Report Emergency | `reportEmergency()` → `generateIncidentId()` |
| Operator | View Emergency | Operator (double-click a row) | `getEmergency()` |
| Operator | Verify Emergency | Operator | `verifyEmergency(id, operator)` |
| Operator | Assign Ambulance (includes Check Ambulance Availability) | Operator | `assignAmbulance()` → `checkAmbulanceAvailability()` |
| Operator | Search Emergency | Operator | `searchEmergency()` |
| Operator | Close Emergency | Operator | `closeEmergency()` |
| Ambulance Team | View Assigned Emergency | Ambulance Team | `getAssignedEmergencies()` |
| Ambulance Team | Update Emergency Status | Ambulance Team | `updateStatus(id, status, paramedic)` |
| Ambulance Team | Transfer Patient to Hospital (extends Update Status; includes Find Suitable Hospital) | Ambulance Team (tick "Hospital visit required") | `transferPatient()` → `findSuitableHospitals()` |
| Hospital Staff | Update Hospital Info (beds, emergency capacity, specialty) | Hospital | `updateHospital()` |

## Business rules

- Status moves forward only: REPORTED → VERIFIED → RESPONDING → ON_SCENE → RESOLVED → CLOSED. An operator can close at any stage.
- The operator who verifies an emergency and the paramedic who last updated it are saved with it.
- An ambulance can only be assigned to a VERIFIED emergency, and only if one is free. It becomes free again when the emergency moves from RESPONDING/ON_SCENE to RESOLVED or CLOSED; closing an already RESOLVED emergency does not free it again (the unit may already be on another call).
- A hospital is suitable if `canAccept(patients)`: enough free beds and patients ≤ emergency capacity (the most patients its emergency department takes from one incident). Hospitals whose specialty matches the type come first (Fire → Burns, Accident/Crime → Trauma, Cardiac → Cardiology, otherwise General), then most free beds.
- Patients can only be transferred while the ambulance is with them (RESPONDING or ON_SCENE), once per emergency, and only to a hospital in the system. Transferring takes beds from the hospital. With "Hospital visit required" ticked, the transfer happens before the status change; if it is cancelled the status is left unchanged.
- Input rules: names 2–50 characters (letters in any language, spaces, `.` `-` `'`); phone optional, 8–15 digits with an optional leading `+`; location 3–100 and description 5–300 characters and must contain words; type, severity and specialty must be one of the listed values; 0–500 patients.
- Incident ids are `INC-<year>-<number>`; the number restarts at 0001 each year.
- If a save fails, the change is undone in memory, so the screens always match the files. Files are written to a temporary file first and then swapped in, so a failed save never leaves a half-written file.
- `FileManager` methods throw `IOException`; the GUI catches it and shows an error dialog. Rule violations are shown as warnings.

## File formats

One record per line, fields separated by `|`, lines starting with `#` are comments. Files are UTF-8.

- `emergencies.txt`: `incidentId|location|description|dateTime|type|severity|patients|status|ambulanceId|hospital|reporterName|reporterPhone|verifiedBy|paramedic` (older lines without the last two fields still load)
- `ambulances.txt`: one ambulance id per line (read only; availability is worked out from active emergencies)
- `hospitals.txt`: `name|availableBeds|emergencyCapacity|specialty`

If `ambulances.txt` or `hospitals.txt` is missing, built-in defaults are used. `data/emergencies.txt` ships with 3 sample incidents. Clear it (keep the `#` header line) to start empty.

On start-up the files are checked. Invalid data (wrong number of fields, bad numbers or dates, negative beds or patients, duplicate incident ids or hospital names, an active emergency without an ambulance) stops the app with a message naming the file and line, and the files are left untouched. Smaller problems are repaired and listed in a warning dialog: an ambulance listed twice, an emergency that uses an ambulance or hospital missing from the files, or one ambulance on two active emergencies.
