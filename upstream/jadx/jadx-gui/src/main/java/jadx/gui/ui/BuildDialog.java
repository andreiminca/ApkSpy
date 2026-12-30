package jadx.gui.ui;

import dev.apkjadx.core.ApktoolFacade;
import dev.apkjadx.core.SigningConfig;
import java.awt.*;
import java.io.File;
import java.nio.file.*;
import java.security.SecureRandom;
import java.util.List;
import java.util.prefs.Preferences;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.filechooser.FileNameExtensionFilter;

/** Build & Sign configuration dialog with keystore selection and one-click certificate generation. */
final class BuildDialog extends JDialog {
    private static final Preferences PREFS = Preferences.userNodeForPackage(BuildDialog.class);
    private static final String CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789";
    private static final SecureRandom RNG = new SecureRandom();

    private final Path inputApk;
    private final JTextField outputField = new JTextField(38);
    private final JRadioButton debugMode = new JRadioButton("Debug Keystore (Auto)");
    private final JRadioButton customMode = new JRadioButton("Custom Keystore (.jks / .p12 / .keystore)");
    private final JTextField keystoreField = new JTextField(30);
    private final JPasswordField storePassField = new JPasswordField(18);
    private final JComboBox<String> aliasBox = new JComboBox<>();
    private final JPasswordField keyPassField = new JPasswordField(18);
    private final JCheckBox samePassBox = new JCheckBox("Same as keystore password", true);
    private final JButton browseKsBtn = new JButton("Browse...");
    private final JButton generateKsBtn = new JButton("Quick Generate...");
    private final JButton loadAliasesBtn = new JButton("Load Aliases");
    private final JCheckBox alignBox = new JCheckBox("Zipalign (16KB / 4-byte)", true);
    private final JCheckBox v1Box = new JCheckBox("V1 (JAR)", true);
    private final JCheckBox v2Box = new JCheckBox("V2", true);
    private final JCheckBox v3Box = new JCheckBox("V3", true);
    private final JCheckBox debuggableBox = new JCheckBox("Make Debuggable", false);
    private final JCheckBox trustUserCaBox = new JCheckBox("Trust User CA (Proxy)", false);
    private final JCheckBox fastDexBox = new JCheckBox("Fast DEX-only (-r)", true);
    private final JCheckBox installAdbBox = new JCheckBox("Install on ADB device after build", false);
    private final JComboBox<ApktoolFacade.AdbDevice> deviceBox = new JComboBox<>();
    private final JButton refreshAdbBtn = new JButton("Refresh");
    private SigningConfig result;

    private BuildDialog(Window owner, Path inputApk) {
        super(owner, "Build & Sign APK", ModalityType.APPLICATION_MODAL);
        this.inputApk = inputApk;
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        var root = new JPanel(new BorderLayout(10, 10));
        root.setBorder(new EmptyBorder(12, 14, 12, 14));

        var form = new JPanel(new GridBagLayout());
        var c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;

        // Output APK
        c.gridx = 0; c.gridy = 0; c.weightx = 0;
        form.add(new JLabel("Output APK:"), c);
        c.gridx = 1; c.weightx = 1;
        form.add(outputField, c);
        var browseOutBtn = new JButton("Browse...");
        browseOutBtn.addActionListener(e -> chooseOutput());
        c.gridx = 2; c.weightx = 0;
        form.add(browseOutBtn, c);

        // Mode
        var group = new ButtonGroup();
        group.add(debugMode);
        group.add(customMode);
        var modePanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        modePanel.add(debugMode);
        modePanel.add(customMode);
        c.gridx = 0; c.gridy = 1; c.gridwidth = 3;
        form.add(modePanel, c);
        c.gridwidth = 1;

        // Keystore
        c.gridx = 0; c.gridy = 2; c.weightx = 0;
        form.add(new JLabel("Keystore:"), c);
        c.gridx = 1; c.weightx = 1;
        form.add(keystoreField, c);
        var ksBtns = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        browseKsBtn.addActionListener(e -> chooseKeystore());
        generateKsBtn.addActionListener(e -> openGenerator());
        ksBtns.add(browseKsBtn);
        ksBtns.add(generateKsBtn);
        c.gridx = 2; c.weightx = 0;
        form.add(ksBtns, c);

        // Store Password
        c.gridx = 0; c.gridy = 3; c.weightx = 0;
        form.add(new JLabel("Keystore Password:"), c);
        c.gridx = 1; c.weightx = 1;
        form.add(storePassField, c);
        loadAliasesBtn.addActionListener(e -> loadAliases(true));
        c.gridx = 2; c.weightx = 0;
        form.add(loadAliasesBtn, c);

        // Alias
        aliasBox.setEditable(true);
        c.gridx = 0; c.gridy = 4; c.weightx = 0;
        form.add(new JLabel("Key Alias:"), c);
        c.gridx = 1; c.weightx = 1; c.gridwidth = 2;
        form.add(aliasBox, c);
        c.gridwidth = 1;

        // Key Password
        c.gridx = 0; c.gridy = 5; c.weightx = 0;
        form.add(new JLabel("Key Password:"), c);
        c.gridx = 1; c.weightx = 1;
        form.add(keyPassField, c);
        c.gridx = 2; c.weightx = 0;
        form.add(samePassBox, c);

        // Options
        var opts = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        opts.setBorder(BorderFactory.createTitledBorder("Build & Signature Options"));
        opts.add(alignBox);
        opts.add(v1Box);
        opts.add(v2Box);
        opts.add(v3Box);
        opts.add(debuggableBox);
        opts.add(trustUserCaBox);
        opts.add(fastDexBox);
        c.gridx = 0; c.gridy = 6; c.gridwidth = 3;
        form.add(opts, c);

        // ADB Install
        var adbPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        adbPanel.setBorder(BorderFactory.createTitledBorder("Deploy via ADB"));
        adbPanel.add(installAdbBox);
        deviceBox.setPreferredSize(new Dimension(240, deviceBox.getPreferredSize().height));
        adbPanel.add(deviceBox);
        refreshAdbBtn.addActionListener(e -> refreshDevices());
        adbPanel.add(refreshAdbBtn);
        c.gridx = 0; c.gridy = 7; c.gridwidth = 3;
        form.add(adbPanel, c);

        root.add(form, BorderLayout.CENTER);

        // Bottom buttons
        var actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        var cancelBtn = new JButton("Cancel");
        var buildBtn = new JButton("Build & Sign");
        cancelBtn.addActionListener(e -> dispose());
        buildBtn.addActionListener(e -> confirm());
        actions.add(cancelBtn);
        actions.add(buildBtn);
        root.add(actions, BorderLayout.SOUTH);
        getRootPane().setDefaultButton(buildBtn);

        debugMode.addActionListener(e -> updateEnabled());
        customMode.addActionListener(e -> updateEnabled());
        samePassBox.addActionListener(e -> updateEnabled());
        installAdbBox.addActionListener(e -> updateEnabled());

        loadSaved();
        updateEnabled();
        refreshDevices();
        setContentPane(root);
        pack();
        setLocationRelativeTo(owner);
    }

    static SigningConfig ask(Window owner, Path inputApk) {
        var dlg = new BuildDialog(owner, inputApk);
        dlg.setVisible(true);
        return dlg.result;
    }

    private void loadSaved() {
        String name = inputApk.getFileName().toString().replaceAll("(?i)\\.apk$", "");
        Path defaultOut = inputApk.getParent().resolve(name + "-signed.apk");
        outputField.setText(defaultOut.toString());

        boolean custom = PREFS.getBoolean("custom", false);
        debugMode.setSelected(!custom);
        customMode.setSelected(custom);
        keystoreField.setText(PREFS.get("keystore", ""));
        storePassField.setText(PREFS.get("storePass", ""));
        String savedAlias = PREFS.get("alias", "");
        if (!savedAlias.isEmpty()) aliasBox.setSelectedItem(savedAlias);
        keyPassField.setText(PREFS.get("keyPass", ""));
        samePassBox.setSelected(PREFS.getBoolean("samePass", true));
        alignBox.setSelected(PREFS.getBoolean("align", true));
        v1Box.setSelected(PREFS.getBoolean("v1", true));
        v2Box.setSelected(PREFS.getBoolean("v2", true));
        v3Box.setSelected(PREFS.getBoolean("v3", true));
        debuggableBox.setSelected(PREFS.getBoolean("debuggable", false));
        trustUserCaBox.setSelected(PREFS.getBoolean("trustUserCa", false));
        fastDexBox.setSelected(PREFS.getBoolean("fastDex", true));
    }

    private void savePrefs() {
        PREFS.putBoolean("custom", customMode.isSelected());
        PREFS.put("keystore", keystoreField.getText().trim());
        PREFS.put("storePass", new String(storePassField.getPassword()));
        Object alias = aliasBox.getEditor().getItem();
        PREFS.put("alias", alias == null ? "" : alias.toString().trim());
        PREFS.put("keyPass", new String(keyPassField.getPassword()));
        PREFS.putBoolean("samePass", samePassBox.isSelected());
        PREFS.putBoolean("align", alignBox.isSelected());
        PREFS.putBoolean("v1", v1Box.isSelected());
        PREFS.putBoolean("v2", v2Box.isSelected());
        PREFS.putBoolean("v3", v3Box.isSelected());
        PREFS.putBoolean("debuggable", debuggableBox.isSelected());
        PREFS.putBoolean("trustUserCa", trustUserCaBox.isSelected());
        PREFS.putBoolean("fastDex", fastDexBox.isSelected());
    }

    private void updateEnabled() {
        boolean custom = customMode.isSelected();
        keystoreField.setEnabled(custom);
        browseKsBtn.setEnabled(custom);
        storePassField.setEnabled(custom);
        loadAliasesBtn.setEnabled(custom);
        aliasBox.setEnabled(custom);
        samePassBox.setEnabled(custom);
        keyPassField.setEnabled(custom && !samePassBox.isSelected());
        if (samePassBox.isSelected()) {
            keyPassField.setText(new String(storePassField.getPassword()));
        }
        boolean adb = installAdbBox.isSelected();
        deviceBox.setEnabled(adb);
        refreshAdbBtn.setEnabled(adb);
    }

    private void refreshDevices() {
        refreshAdbBtn.setEnabled(false);
        new Thread(() -> {
            try {
                var list = ApktoolFacade.listDevices();
                SwingUtilities.invokeLater(() -> {
                    deviceBox.removeAllItems();
                    for (var d : list) deviceBox.addItem(d);
                    if (!list.isEmpty()) deviceBox.setSelectedIndex(0);
                    refreshAdbBtn.setEnabled(installAdbBox.isSelected());
                });
            } catch (Exception ex) {
                SwingUtilities.invokeLater(() -> refreshAdbBtn.setEnabled(installAdbBox.isSelected()));
            }
        }, "apkspy-adb-scan").start();
    }

    private void chooseOutput() {
        var fc = new JFileChooser(outputField.getText().isBlank() ? inputApk.getParent().toFile() : new File(outputField.getText()).getParentFile());
        fc.setSelectedFile(new File(outputField.getText()));
        fc.setFileFilter(new FileNameExtensionFilter("Android APK (*.apk)", "apk"));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            String path = fc.getSelectedFile().getAbsolutePath();
            if (!path.toLowerCase().endsWith(".apk")) path += ".apk";
            outputField.setText(path);
        }
    }

    private void chooseKeystore() {
        File start = keystoreField.getText().isBlank()
                ? Path.of(System.getProperty("user.home"), ".apkstudio").toFile()
                : new File(keystoreField.getText()).getParentFile();
        var fc = new JFileChooser(start);
        fc.setFileFilter(new FileNameExtensionFilter("Keystore (*.jks, *.p12, *.pfx, *.keystore)", "jks", "p12", "pfx", "keystore"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            keystoreField.setText(fc.getSelectedFile().getAbsolutePath());
            customMode.setSelected(true);
            updateEnabled();
            if (storePassField.getPassword().length > 0) loadAliases(false);
        }
    }

    private void loadAliases(boolean showError) {
        String ks = keystoreField.getText().trim();
        String pass = new String(storePassField.getPassword());
        if (ks.isEmpty()) {
            if (showError) JOptionPane.showMessageDialog(this, "Select a keystore file first.", "Keystore", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            List<String> aliases = ApktoolFacade.listAliases(Path.of(ks), pass);
            aliasBox.removeAllItems();
            for (String a : aliases) aliasBox.addItem(a);
            if (!aliases.isEmpty()) aliasBox.setSelectedIndex(0);
        } catch (Exception ex) {
            if (showError) JOptionPane.showMessageDialog(this, "Could not read keystore:\n" + ex.getMessage(), "Keystore Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openGenerator() {
        String baseName = inputApk.getFileName().toString().replaceAll("(?i)\\.apk$", "").replaceAll("[^a-zA-Z0-9._-]", "_");
        Path defaultKs = Path.of(System.getProperty("user.home"), ".apkstudio", baseName + "-key.jks");

        var dlg = new JDialog(this, "Quick Generate Keystore", true);
        var panel = new JPanel(new GridBagLayout());
        panel.setBorder(new EmptyBorder(12, 14, 12, 14));
        var c = new GridBagConstraints();
        c.insets = new Insets(4, 4, 4, 4);
        c.fill = GridBagConstraints.HORIZONTAL;
        c.anchor = GridBagConstraints.WEST;

        var ksPath = new JTextField(defaultKs.toString(), 32);
        var aliasField = new JTextField("release", 16);
        var passField = new JTextField(randomPass(12), 18);
        var validityField = new JTextField("10000", 8);
        var cnField = new JTextField(baseName, 20);
        var ouField = new JTextField("Mobile", 20);
        var oField = new JTextField("ApkSpy", 20);
        var lField = new JTextField("Bucharest", 20);
        var stField = new JTextField("B", 20);
        var cField = new JTextField("RO", 6);

        Runnable autoFill = () -> {
            ksPath.setText(Path.of(System.getProperty("user.home"), ".apkstudio", baseName + "-" + (100 + RNG.nextInt(900)) + ".jks").toString());
            aliasField.setText("release");
            passField.setText(randomPass(12));
            validityField.setText("10000");
            cnField.setText(baseName);
            ouField.setText("Mobile");
            oField.setText("ApkSpy");
            lField.setText("Bucharest");
            stField.setText("B");
            cField.setText("RO");
        };

        int row = 0;
        var browseBtn = new JButton("Browse...");
        browseBtn.addActionListener(e -> {
            var fc = new JFileChooser(Path.of(ksPath.getText()).getParent().toFile());
            fc.setSelectedFile(new File(ksPath.getText()));
            if (fc.showSaveDialog(dlg) == JFileChooser.APPROVE_OPTION) ksPath.setText(fc.getSelectedFile().getAbsolutePath());
        });
        c.gridx = 0; c.gridy = row; panel.add(new JLabel("Keystore Path:"), c);
        c.gridx = 1; c.weightx = 1; panel.add(ksPath, c);
        c.gridx = 2; c.weightx = 0; panel.add(browseBtn, c);

        row++;
        c.gridx = 0; c.gridy = row; panel.add(new JLabel("Password (Store & Key):"), c);
        c.gridx = 1; c.weightx = 1; panel.add(passField, c);
        var autoBtn = new JButton("Auto-fill All");
        autoBtn.addActionListener(e -> autoFill.run());
        c.gridx = 2; c.weightx = 0; panel.add(autoBtn, c);

        row++; addRow(panel, c, row, "Key Alias:", aliasField);
        row++; addRow(panel, c, row, "Validity (days):", validityField);
        row++; addRow(panel, c, row, "Common Name (CN):", cnField);
        row++; addRow(panel, c, row, "Org. Unit (OU):", ouField);
        row++; addRow(panel, c, row, "Organization (O):", oField);
        row++; addRow(panel, c, row, "City / Locality (L):", lField);
        row++; addRow(panel, c, row, "State (ST):", stField);
        row++; addRow(panel, c, row, "Country (C):", cField);

        var genBtn = new JButton("Generate & Use");
        var cancelBtn = new JButton("Cancel");
        cancelBtn.addActionListener(e -> dlg.dispose());
        genBtn.addActionListener(e -> {
            String ks = ksPath.getText().trim();
            String pass = passField.getText();
            String alias = aliasField.getText().trim();
            if (ks.isEmpty() || pass.length() < 6 || alias.isEmpty()) {
                JOptionPane.showMessageDialog(dlg, "Path, alias, and password (min 6 chars) are required.", "Invalid Input", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int days;
            try {
                days = Integer.parseInt(validityField.getText().trim());
                if (days <= 0) throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(dlg, "Validity must be a positive number of days.", "Invalid Input", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String dname = String.format("CN=%s, OU=%s, O=%s, L=%s, ST=%s, C=%s",
                    esc(cnField.getText()), esc(ouField.getText()), esc(oField.getText()),
                    esc(lField.getText()), esc(stField.getText()), esc(cField.getText()));
            try {
                Path target = Path.of(ks);
                if (Files.exists(target)) Files.delete(target);
                ApktoolFacade.generateKeystore(target, pass, alias, pass, days, dname);
                customMode.setSelected(true);
                keystoreField.setText(target.toString());
                storePassField.setText(pass);
                aliasBox.removeAllItems();
                aliasBox.addItem(alias);
                aliasBox.setSelectedItem(alias);
                samePassBox.setSelected(true);
                keyPassField.setText(pass);
                updateEnabled();
                dlg.dispose();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dlg, "Keystore generation failed:\n" + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });

        var btns = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        btns.add(cancelBtn);
        btns.add(genBtn);
        row++;
        c.gridx = 0; c.gridy = row; c.gridwidth = 3;
        panel.add(btns, c);

        dlg.getRootPane().setDefaultButton(genBtn);
        dlg.setContentPane(panel);
        dlg.pack();
        dlg.setLocationRelativeTo(this);
        dlg.setVisible(true);
    }

    private static void addRow(JPanel panel, GridBagConstraints c, int row, String label, JComponent field) {
        c.gridx = 0; c.gridy = row; c.weightx = 0; c.gridwidth = 1;
        panel.add(new JLabel(label), c);
        c.gridx = 1; c.weightx = 1; c.gridwidth = 2;
        panel.add(field, c);
        c.gridwidth = 1;
    }

    private static String esc(String value) {
        String v = value.trim().replace(",", "\\,");
        return v.isEmpty() ? "ApkSpy" : v;
    }

    private static String randomPass(int len) {
        var sb = new StringBuilder(len);
        for (int i = 0; i < len; i++) sb.append(CHARS.charAt(RNG.nextInt(CHARS.length())));
        return sb.toString();
    }

    private void confirm() {
        String outText = outputField.getText().trim();
        if (outText.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Specify an output APK path.", "Build & Sign", JOptionPane.WARNING_MESSAGE);
            return;
        }
        Path out = Path.of(outText);
        String adbSerial = null;
        if (installAdbBox.isSelected()) {
            var dev = (ApktoolFacade.AdbDevice) deviceBox.getSelectedItem();
            if (dev == null) {
                JOptionPane.showMessageDialog(this, "No ADB device selected. Connect a device and click Refresh.", "ADB", JOptionPane.WARNING_MESSAGE);
                return;
            }
            adbSerial = dev.serial();
        }
        if (debugMode.isSelected()) {
            savePrefs();
            boolean fast = fastDexBox.isSelected() && !debuggableBox.isSelected() && !trustUserCaBox.isSelected();
            result = new SigningConfig(SigningConfig.defaultDebugKeystore(), "android", "debug", "android",
                    out, v1Box.isSelected(), v2Box.isSelected(), v3Box.isSelected(), alignBox.isSelected(),
                    adbSerial, debuggableBox.isSelected(), trustUserCaBox.isSelected(), fast);
            dispose();
            return;
        }
        String ksText = keystoreField.getText().trim();
        if (ksText.isEmpty() || !Files.isRegularFile(Path.of(ksText))) {
            JOptionPane.showMessageDialog(this, "Select an existing keystore or click Quick Generate...", "Keystore Missing", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String storePass = new String(storePassField.getPassword());
        Object aliasObj = aliasBox.getEditor().getItem();
        String alias = aliasObj == null ? "" : aliasObj.toString().trim();
        String keyPass = samePassBox.isSelected() ? storePass : new String(keyPassField.getPassword());
        savePrefs();
        boolean fast = fastDexBox.isSelected() && !debuggableBox.isSelected() && !trustUserCaBox.isSelected();
        result = new SigningConfig(Path.of(ksText), storePass, alias, keyPass,
                out, v1Box.isSelected(), v2Box.isSelected(), v3Box.isSelected(), alignBox.isSelected(),
                adbSerial, debuggableBox.isSelected(), trustUserCaBox.isSelected(), fast);
        dispose();
    }
}
