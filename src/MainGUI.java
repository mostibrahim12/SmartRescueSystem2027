import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.border.TitledBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.IOException;
import java.util.ArrayList;

/**
 * Presentation tier - SmartRescue 2027 GUI.
 *
 * One window with four screens (tabs):
 *   1. Report Emergency  - Reporter
 *   2. Operator          - Emergency Operator
 *   3. Ambulance Team    - Paramedic
 *   4. Hospital          - Hospital Staff
 *
 * Every screen talks only to EmergencySystem (the logic tier). IOExceptions from the
 * data tier and business-rule errors are caught here and shown as message dialogs.
 */
public class MainGUI extends JFrame {

    private static final String[] TYPES = EmergencySystem.TYPES;
    private static final String[] SEVERITIES = EmergencySystem.SEVERITIES;

    private EmergencySystem system;

    // ---- Report screen
    private JTextField reporterNameField, reporterPhoneField, locationField;
    private JComboBox<String> typeBox, severityBox;
    private JSpinner patientsSpinner;
    private JTextArea descriptionArea;

    // ---- Operator screen
    private JTextField operatorNameField, searchField;
    private DefaultTableModel operatorModel;
    private JTable operatorTable;
    private JLabel ambulanceCountLabel;

    // ---- Ambulance team screen
    private JComboBox<String> ambulanceBox;
    private JTextField paramedicNameField;
    private DefaultTableModel teamModel;
    private JTable teamTable;
    private JTextArea teamDetailsArea;
    private JComboBox<EmergencyStatus> teamStatusBox;
    private JCheckBox hospitalVisitBox;

    // ---- Hospital screen
    private DefaultTableModel hospitalModel;
    private JTable hospitalTable;
    private JSpinner bedsSpinner;
    private JSpinner capacitySpinner;
    private JComboBox<String> specialtyBox;
    private DefaultTableModel incomingModel;

    public MainGUI() {
        super("SmartRescue 2027 - Smart City Emergency Response System");
        try {
            system = new EmergencySystem(new FileManager("data"));
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(null,
                    "Could not load the data files:\n" + ex.getMessage(),
                    "SmartRescue 2027 - File Error", JOptionPane.ERROR_MESSAGE);
            System.exit(1);
        }

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Report Emergency", buildReportScreen());
        tabs.addTab("Operator", buildOperatorScreen());
        tabs.addTab("Ambulance Team", buildAmbulanceScreen());
        tabs.addTab("Hospital", buildHospitalScreen());
        tabs.addChangeListener(e -> refreshAll());

        JLabel header = new JLabel("SmartRescue 2027", SwingConstants.LEFT);
        header.setFont(header.getFont().deriveFont(Font.BOLD, 20f));
        header.setBorder(new EmptyBorder(10, 12, 4, 12));
        JLabel sub = new JLabel("Smart City Emergency Response System");
        sub.setBorder(new EmptyBorder(0, 12, 8, 12));
        JPanel top = new JPanel(new BorderLayout());
        top.add(header, BorderLayout.NORTH);
        top.add(sub, BorderLayout.SOUTH);

        setLayout(new BorderLayout());
        add(top, BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);

        refreshAll();
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(1050, 680);
        setMinimumSize(new Dimension(900, 560));
        setLocationRelativeTo(null);
    }

    // =====================================================================
    // Screen 1 - Report Emergency (Reporter)
    // =====================================================================

    private JPanel buildReportScreen() {
        reporterNameField = new JTextField(25);
        reporterPhoneField = new JTextField(25);
        locationField = new JTextField(25);
        typeBox = new JComboBox<>(TYPES);
        severityBox = new JComboBox<>(SEVERITIES);
        patientsSpinner = new JSpinner(new SpinnerNumberModel(1, 0, EmergencySystem.MAX_PATIENTS, 1));
        descriptionArea = new JTextArea(5, 25);
        descriptionArea.setLineWrap(true);
        descriptionArea.setWrapStyleWord(true);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(titled("Report a new emergency"));
        int row = 0;
        addRow(form, row++, "Your name *", reporterNameField);
        addRow(form, row++, "Phone number (optional)", reporterPhoneField);
        addRow(form, row++, "Location *", locationField);
        addRow(form, row++, "Emergency type *", typeBox);
        addRow(form, row++, "Severity *", severityBox);
        addRow(form, row++, "Number of patients", patientsSpinner);
        addRow(form, row++, "Description *", new JScrollPane(descriptionArea));

        JButton submit = new JButton("Report Emergency");
        JButton clear = new JButton("Clear");
        submit.addActionListener(e -> reportEmergency());
        clear.addActionListener(e -> clearReportForm());
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttons.add(clear);
        buttons.add(submit);

        GridBagConstraints c = new GridBagConstraints();
        c.gridx = 1;
        c.gridy = row;
        c.anchor = GridBagConstraints.EAST;
        form.add(buttons, c);

        JPanel wrapper = new JPanel(new FlowLayout(FlowLayout.CENTER));
        wrapper.setBorder(new EmptyBorder(16, 16, 16, 16));
        wrapper.add(form);
        return wrapper;
    }

    private void reportEmergency() {
        run(() -> {
            commit(patientsSpinner);
            if (reporterNameField.getText().trim().isEmpty()) {
                throw new IllegalArgumentException("Your name is required.");
            }
            Reporter reporter = new Reporter(reporterNameField.getText(), reporterPhoneField.getText());
            Emergency e = system.reportEmergency(reporter,
                    locationField.getText(),
                    descriptionArea.getText(),
                    (String) typeBox.getSelectedItem(),
                    (String) severityBox.getSelectedItem(),
                    (Integer) patientsSpinner.getValue());
            JOptionPane.showMessageDialog(this,
                    "Thank you, " + e.getReporter().getName() + ". Your emergency has been reported.\n\n"
                            + "Incident ID: " + e.getIncidentId() + "\n"
                            + "Keep this ID - an operator will verify the report shortly.",
                    "Emergency Reported", JOptionPane.INFORMATION_MESSAGE);
            clearReportForm();
        });
    }

    private void clearReportForm() {
        reporterNameField.setText("");
        reporterPhoneField.setText("");
        locationField.setText("");
        typeBox.setSelectedIndex(0);
        severityBox.setSelectedIndex(0);
        patientsSpinner.setValue(1);
        descriptionArea.setText("");
    }

    // =====================================================================
    // Screen 2 - Operator (Emergency Operator)
    // =====================================================================

    private JPanel buildOperatorScreen() {
        operatorNameField = new JTextField("Duty Operator", 14);
        searchField = new JTextField(20);
        JButton searchBtn = new JButton("Search");
        JButton showAllBtn = new JButton("Show All");
        searchBtn.addActionListener(e -> refreshOperatorTable());
        searchField.addActionListener(e -> refreshOperatorTable());
        showAllBtn.addActionListener(e -> {
            searchField.setText("");
            refreshOperatorTable();
        });

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Operator:"));
        top.add(operatorNameField);
        top.add(Box.createHorizontalStrut(20));
        top.add(new JLabel("Search:"));
        top.add(searchField);
        top.add(searchBtn);
        top.add(showAllBtn);

        operatorModel = readOnlyModel("Incident ID", "Date/Time", "Type", "Severity", "Patients",
                "Location", "Status", "Ambulance", "Hospital", "Verified By");
        operatorTable = makeTable(operatorModel);
        operatorTable.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) viewEmergency();
            }
        });

        JButton viewBtn = new JButton("View Emergency");
        JButton verifyBtn = new JButton("Verify Emergency");
        JButton assignBtn = new JButton("Assign Ambulance");
        JButton closeBtn = new JButton("Close Emergency");
        viewBtn.addActionListener(e -> viewEmergency());
        verifyBtn.addActionListener(e -> withSelected(operatorTable, id -> {
            EmergencyOperator op = currentOperator();
            system.verifyEmergency(id, op);
            info(id + " verified by " + system.getEmergency(id).getOperator().getName() + ".");
        }));
        assignBtn.addActionListener(e -> withSelected(operatorTable, id -> {
            system.assignAmbulance(id);
            Emergency em = system.getEmergency(id);
            info("Ambulance " + em.getAmbulance().getAmbulanceId() + " dispatched to " + id
                    + " by " + currentOperator() + ".\nStatus is now " + em.getStatus() + ".");
        }));
        closeBtn.addActionListener(e -> withSelected(operatorTable, id -> {
            int ok = JOptionPane.showConfirmDialog(this, "Close emergency " + id + "?\nThis cannot be undone.",
                    "Close Emergency", JOptionPane.YES_NO_OPTION);
            if (ok == JOptionPane.YES_OPTION) {
                system.closeEmergency(id);
                info(id + " closed by " + currentOperator() + ".");
            }
        }));

        ambulanceCountLabel = new JLabel();
        JPanel bottom = new JPanel(new BorderLayout());
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        actions.add(viewBtn);
        actions.add(verifyBtn);
        actions.add(assignBtn);
        actions.add(closeBtn);
        ambulanceCountLabel.setBorder(new EmptyBorder(0, 8, 0, 0));
        bottom.add(ambulanceCountLabel, BorderLayout.WEST);
        bottom.add(actions, BorderLayout.EAST);

        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.setBorder(new EmptyBorder(8, 8, 8, 8));
        panel.add(top, BorderLayout.NORTH);
        panel.add(new JScrollPane(operatorTable), BorderLayout.CENTER);
        panel.add(bottom, BorderLayout.SOUTH);
        return panel;
    }

    private EmergencyOperator currentOperator() {
        String name = operatorNameField.getText().trim();
        if (name.isEmpty()) throw new IllegalArgumentException("Enter the operator name first.");
        return new EmergencyOperator(name, "");
    }

    private void viewEmergency() {
        withSelected(operatorTable, id -> showDetails(system.getEmergency(id)));
    }

    private void refreshOperatorTable() {
        operatorModel.setRowCount(0);
        for (Emergency e : system.searchEmergency(searchField.getText())) {
            operatorModel.addRow(new Object[]{
                    e.getIncidentId(),
                    e.getDateTime().format(Emergency.DISPLAY_FORMAT),
                    e.getType(),
                    e.getSeverity(),
                    e.getNumberOfPatients(),
                    e.getLocation(),
                    e.getStatus(),
                    e.getAmbulance() == null ? "-" : e.getAmbulance().getAmbulanceId(),
                    e.getHospital() == null ? "-" : e.getHospital().getName(),
                    e.getOperator() == null ? "-" : e.getOperator().getName()
            });
        }
        ambulanceCountLabel.setText("Ambulances available: " + system.countAvailableAmbulances()
                + " / " + system.getAmbulances().size());
    }

    // =====================================================================
    // Screen 3 - Ambulance Team (Paramedic)
    // =====================================================================

    private JPanel buildAmbulanceScreen() {
        ambulanceBox = new JComboBox<>();
        for (Ambulance a : system.getAmbulances()) ambulanceBox.addItem(a.getAmbulanceId());
        ambulanceBox.addActionListener(e -> refreshTeamTable());
        paramedicNameField = new JTextField("Paramedic", 14);

        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT));
        top.add(new JLabel("Ambulance unit:"));
        top.add(ambulanceBox);
        top.add(Box.createHorizontalStrut(20));
        top.add(new JLabel("Paramedic:"));
        top.add(paramedicNameField);

        teamModel = readOnlyModel("Incident ID", "Type", "Severity", "Patients", "Location", "Status", "Hospital");
        teamTable = makeTable(teamModel);
        teamTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) showTeamDetails();
        });

        teamDetailsArea = new JTextArea(10, 30);
        teamDetailsArea.setEditable(false);
        teamDetailsArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        teamDetailsArea.setLineWrap(true);
        teamDetailsArea.setWrapStyleWord(true);
        JScrollPane detailsScroll = new JScrollPane(teamDetailsArea);
        detailsScroll.setBorder(titled("Assigned emergency details"));

        JScrollPane tableScroll = new JScrollPane(teamTable);
        tableScroll.setBorder(titled("Assigned emergencies"));
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, tableScroll, detailsScroll);
        split.setResizeWeight(0.6);

        teamStatusBox = new JComboBox<>(new EmergencyStatus[]{EmergencyStatus.ON_SCENE, EmergencyStatus.RESOLVED});
        hospitalVisitBox = new JCheckBox("Hospital visit required (transfer patient)");
        JButton updateBtn = new JButton("Update Status");
        JButton transferBtn = new JButton("Transfer Patient to Hospital");
        updateBtn.addActionListener(e -> updateTeamStatus());
        transferBtn.addActionListener(e -> withSelected(teamTable, id -> transferPatientFlow(id)));

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        bottom.add(new JLabel("New status:"));
        bottom.add(teamStatusBox);
        bottom.add(hospitalVisitBox);
        bottom.add(updateBtn);
        bottom.add(Box.createHorizontalStrut(12));
        bottom.add(transferBtn);

        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.setBorder(new EmptyBorder(8, 8, 8, 8));
        panel.add(top, BorderLayout.NORTH);
        panel.add(split, BorderLayout.CENTER);
        panel.add(bottom, BorderLayout.SOUTH);
        return panel;
    }

    private Paramedic currentParamedic() {
        String name = paramedicNameField.getText().trim();
        if (name.isEmpty()) throw new IllegalArgumentException("Enter the paramedic name first.");
        return new Paramedic(name, "");
    }

    /**
     * Update Emergency Status, extended by Transfer Patient when a hospital visit is required.
     * The transfer happens first, while the ambulance is still with the patients; if it is
     * cancelled the status is left unchanged.
     */
    private void updateTeamStatus() {
        withSelected(teamTable, id -> {
            EmergencyStatus s = (EmergencyStatus) teamStatusBox.getSelectedItem();
            Paramedic paramedic = currentParamedic();
            Emergency e = system.checkStatusChange(id, s);       // fail early, before any transfer
            if (hospitalVisitBox.isSelected() && e.getHospital() == null) {
                if (!transferPatientFlow(id)) {
                    info("Status of " + id + " was not changed because the transfer was not completed.");
                    return;
                }
            }
            system.updateStatus(id, s, paramedic);
            hospitalVisitBox.setSelected(false);
            info(id + " updated to " + s + " by " + paramedic.getName() + ".");
        });
    }

    /**
     * Transfer Patient to Hospital (includes Find Suitable Hospital).
     * Returns true if the patients are now at a hospital (or there are none to transfer).
     */
    private boolean transferPatientFlow(String id) throws IOException {
        Emergency e = system.getEmergency(id);
        if (e.getHospital() != null) {
            info("Patients of " + id + " were already transferred to " + e.getHospital().getName() + ".");
            return true;
        }
        if (e.getNumberOfPatients() <= 0) {
            info(id + " has no patients, so no hospital transfer is needed.");
            return true;
        }
        if (!e.getStatus().isActive()) {
            throw new IllegalStateException("Patients can only be transferred while the ambulance is with them "
                    + "(RESPONDING or ON_SCENE) - " + id + " is " + e.getStatus() + ".");
        }
        ArrayList<Hospital> suitable = system.findSuitableHospitals(id);
        if (suitable.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "No hospital can currently accept " + e.getNumberOfPatients() + " patient(s).",
                    "No Suitable Hospital", JOptionPane.WARNING_MESSAGE);
            return false;
        }
        Hospital choice = (Hospital) JOptionPane.showInputDialog(this,
                "Suitable hospitals for " + id + " (" + e.getType() + ", " + e.getNumberOfPatients()
                        + " patient(s)).\nBest match is listed first:",
                "Transfer Patient to Hospital", JOptionPane.QUESTION_MESSAGE, null,
                suitable.toArray(), suitable.get(0));
        if (choice == null) {
            return false;
        }
        system.transferPatient(id, choice);
        info(e.getNumberOfPatients() + " patient(s) from " + id + " transferred to " + choice.getName() + ".");
        return true;
    }

    private void refreshTeamTable() {
        if (teamModel == null) return;
        String selectedId = selectedId(teamTable);
        teamModel.setRowCount(0);
        String unit = (String) ambulanceBox.getSelectedItem();
        if (unit != null) {
            for (Emergency e : system.getAssignedEmergencies(unit)) {
                teamModel.addRow(new Object[]{
                        e.getIncidentId(), e.getType(), e.getSeverity(), e.getNumberOfPatients(),
                        e.getLocation(), e.getStatus(),
                        e.getHospital() == null ? "-" : e.getHospital().getName()
                });
            }
        }
        reselect(teamTable, selectedId);
        showTeamDetails();
    }

    private void showTeamDetails() {
        String id = selectedId(teamTable);
        if (id == null) {
            teamDetailsArea.setText(teamModel.getRowCount() == 0
                    ? "No open emergencies are assigned to this ambulance."
                    : "Select an emergency to see its details.");
        } else {
            teamDetailsArea.setText(system.getEmergency(id).getDetails());
            teamDetailsArea.setCaretPosition(0);
        }
    }

    // =====================================================================
    // Screen 4 - Hospital (Hospital Staff)
    // =====================================================================

    private JPanel buildHospitalScreen() {
        hospitalModel = readOnlyModel("Hospital", "Specialty", "Available Beds", "Emergency Capacity");
        hospitalTable = makeTable(hospitalModel);
        hospitalTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) onHospitalSelected();
        });
        JScrollPane hScroll = new JScrollPane(hospitalTable);
        hScroll.setBorder(titled("Hospitals"));

        incomingModel = readOnlyModel("Incident ID", "Type", "Severity", "Patients", "Ambulance", "Status");
        JTable incomingTable = makeTable(incomingModel);
        JScrollPane iScroll = new JScrollPane(incomingTable);
        iScroll.setBorder(titled("Patients transferred to the selected hospital"));

        JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, hScroll, iScroll);
        split.setResizeWeight(0.55);

        bedsSpinner = new JSpinner(new SpinnerNumberModel(0, 0, 10000, 1));
        capacitySpinner = new JSpinner(new SpinnerNumberModel(0, 0, 10000, 1));
        specialtyBox = new JComboBox<>(EmergencySystem.SPECIALTIES);
        JButton updateBtn = new JButton("Update Hospital Info");
        updateBtn.addActionListener(e -> withSelected(hospitalTable, name -> {
            commit(bedsSpinner);
            commit(capacitySpinner);
            int beds = (Integer) bedsSpinner.getValue();
            int capacity = (Integer) capacitySpinner.getValue();
            String specialty = (String) specialtyBox.getSelectedItem();
            system.updateHospital(name, beds, capacity, specialty);
            info(name + " updated: " + beds + " available bed(s), emergency capacity " + capacity
                    + ", specialty " + specialty + ".");
        }));

        JPanel bottom = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        bottom.add(new JLabel("Available beds:"));
        bottom.add(bedsSpinner);
        bottom.add(new JLabel("Emergency capacity:"));
        bottom.add(capacitySpinner);
        bottom.add(new JLabel("Specialty:"));
        bottom.add(specialtyBox);
        bottom.add(updateBtn);

        JPanel panel = new JPanel(new BorderLayout(6, 6));
        panel.setBorder(new EmptyBorder(8, 8, 8, 8));
        panel.add(split, BorderLayout.CENTER);
        panel.add(bottom, BorderLayout.SOUTH);
        return panel;
    }

    private void onHospitalSelected() {
        incomingModel.setRowCount(0);
        String name = selectedId(hospitalTable);
        if (name == null) return;
        Hospital h = system.findHospital(name);
        if (h == null) return;
        bedsSpinner.setValue(h.getAvailableBeds());
        capacitySpinner.setValue(h.getEmergencyCapacity());
        specialtyBox.setSelectedItem(h.getSpecialty());
        for (Emergency e : system.getEmergencies()) {
            if (e.getHospital() == h) {
                incomingModel.addRow(new Object[]{
                        e.getIncidentId(), e.getType(), e.getSeverity(), e.getNumberOfPatients(),
                        e.getAmbulance() == null ? "-" : e.getAmbulance().getAmbulanceId(), e.getStatus()
                });
            }
        }
    }

    private void refreshHospitalTable() {
        String selected = selectedId(hospitalTable);
        hospitalModel.setRowCount(0);
        for (Hospital h : system.getHospitals()) {
            hospitalModel.addRow(new Object[]{h.getName(), h.getSpecialty(), h.getAvailableBeds(), h.getEmergencyCapacity()});
        }
        reselect(hospitalTable, selected);
        onHospitalSelected();
    }

    // =====================================================================
    // Shared helpers
    // =====================================================================

    /** Something the GUI asks the logic tier to do; may fail with an IOException. */
    private interface Action {
        void run() throws IOException;
    }

    private interface IdAction {
        void run(String id) throws IOException;
    }

    /** Runs an action and shows any error to the user, then refreshes every screen. */
    private void run(Action action) {
        try {
            action.run();
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Could not save to file:\n" + ex.getMessage(),
                    "File Error", JOptionPane.ERROR_MESSAGE);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot Complete Action",
                    JOptionPane.WARNING_MESSAGE);
        } catch (RuntimeException ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(this, "Unexpected error: " + ex,
                    "SmartRescue 2027 - Error", JOptionPane.ERROR_MESSAGE);
        }
        refreshAll();
    }

    /** Runs an action on the id in the first column of the selected table row. */
    private void withSelected(JTable table, IdAction action) {
        final String id = selectedId(table);
        if (id == null) {
            JOptionPane.showMessageDialog(this, "Please select a row first.", "Nothing Selected",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        run(() -> action.run(id));
    }

    private String selectedId(JTable table) {
        if (table == null) return null;
        int viewRow = table.getSelectedRow();
        if (viewRow < 0) return null;
        int modelRow = table.convertRowIndexToModel(viewRow);
        return String.valueOf(table.getModel().getValueAt(modelRow, 0));
    }

    private void reselect(JTable table, String id) {
        if (id == null) return;
        for (int i = 0; i < table.getRowCount(); i++) {
            if (id.equals(String.valueOf(table.getValueAt(i, 0)))) {
                table.setRowSelectionInterval(i, i);
                return;
            }
        }
    }

    private void refreshAll() {
        if (operatorModel != null) refreshOperatorTable();
        if (teamModel != null) refreshTeamTable();
        if (hospitalModel != null) refreshHospitalTable();
    }

    private void showDetails(Emergency e) {
        JTextArea area = new JTextArea(e.getDetails());
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        JScrollPane scroll = new JScrollPane(area);
        scroll.setPreferredSize(new Dimension(460, 240));
        JOptionPane.showMessageDialog(this, scroll, "Emergency " + e.getIncidentId(), JOptionPane.PLAIN_MESSAGE);
    }

    /** Accepts a number typed into a spinner even if the user did not press Enter. */
    private static void commit(JSpinner spinner) {
        try {
            spinner.commitEdit();
        } catch (java.text.ParseException ex) {
            throw new IllegalArgumentException("Please enter a whole number.");
        }
    }

    /** Tells the user about anything in the data files that had to be repaired on loading. */
    private void showLoadWarnings() {
        ArrayList<String> warnings = system.getLoadWarnings();
        if (warnings.isEmpty()) return;
        StringBuilder sb = new StringBuilder("Some data needed attention while loading:\n\n");
        for (String w : warnings) sb.append("- ").append(w).append('\n');
        JTextArea area = new JTextArea(sb.toString());
        area.setEditable(false);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        JScrollPane scroll = new JScrollPane(area);
        scroll.setPreferredSize(new Dimension(520, 200));
        JOptionPane.showMessageDialog(this, scroll, "SmartRescue 2027 - Data Warnings", JOptionPane.WARNING_MESSAGE);
    }

    private void info(String msg) {
        JOptionPane.showMessageDialog(this, msg, "SmartRescue 2027", JOptionPane.INFORMATION_MESSAGE);
    }

    private static DefaultTableModel readOnlyModel(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
    }

    private static JTable makeTable(DefaultTableModel model) {
        JTable t = new JTable(model);
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        t.setAutoCreateRowSorter(true);
        t.setRowHeight(22);
        t.getTableHeader().setReorderingAllowed(false);
        return t;
    }

    private static TitledBorder titled(String title) {
        return BorderFactory.createTitledBorder(title);
    }

    private static void addRow(JPanel form, int row, String label, JComponent field) {
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 6, 5, 6);
        c.gridx = 0;
        c.gridy = row;
        c.anchor = row == 6 ? GridBagConstraints.NORTHEAST : GridBagConstraints.EAST;
        form.add(new JLabel(label), c);
        c.gridx = 1;
        c.anchor = GridBagConstraints.WEST;
        c.fill = GridBagConstraints.HORIZONTAL;
        c.weightx = 1;
        form.add(field, c);
    }

    public static void main(String[] args) {
        try {
            for (UIManager.LookAndFeelInfo info : UIManager.getInstalledLookAndFeels()) {
                if ("Nimbus".equals(info.getName())) {
                    UIManager.setLookAndFeel(info.getClassName());
                    break;
                }
            }
        } catch (Exception ignored) {
            // keep the default look and feel
        }
        SwingUtilities.invokeLater(() -> {
            MainGUI gui = new MainGUI();
            gui.setVisible(true);
            gui.showLoadWarnings();
        });
    }
}
