import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Properties;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.TableColumnModel;
import java.awt.Color;
import javax.swing.JColorChooser;

public class Settings {
    private static final String SETTINGS_FILE = "settings.ini";

    // Application settings with default values.
    public static boolean fetchChaptersAuto = true;
    public static int fetchDelay = 2000;
    public static boolean fetchOnStart = false;
    public static boolean hideExtra = false;
    public static int textSize = 16;
    public static boolean hideBanned = false;
    // Removed showBannedInBooks setting.
    public static boolean hideIgnoredChapters = false;
    // New setting for beep.
    public static boolean beep = false;

    public static void loadSettings(JFrame frame) {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
                int x = Integer.parseInt(props.getProperty("x", "100"));
                int y = Integer.parseInt(props.getProperty("y", "100"));
                int width = Integer.parseInt(props.getProperty("width", "800"));
                int height = Integer.parseInt(props.getProperty("height", "600"));
                frame.setBounds(x, y, width, height);
                fetchChaptersAuto = Boolean.parseBoolean(props.getProperty("fetchChaptersAuto", "true"));
                fetchDelay = Integer.parseInt(props.getProperty("fetchDelay", "2000"));
                fetchOnStart = Boolean.parseBoolean(props.getProperty("fetchOnStart", "false"));
                hideExtra = Boolean.parseBoolean(props.getProperty("hideExtra", "false"));
                String ts = props.getProperty("textSize", "16px");
                if (ts.endsWith("px")) {
                    ts = ts.substring(0, ts.length() - 2);
                }
                textSize = Integer.parseInt(ts);
                hideBanned = Boolean.parseBoolean(props.getProperty("hideBanned", "false"));
                hideIgnoredChapters = Boolean.parseBoolean(props.getProperty("hideIgnoredChapters", "false"));
                // Load the beep setting.
                beep = Boolean.parseBoolean(props.getProperty("beep", "false"));
            } catch (Exception e) {
                System.err.println("Error loading settings: " + e.getMessage());
                frame.setBounds(100, 100, 800, 600);
            }
        } else {
            frame.setBounds(100, 100, 800, 600);
        }
    }

    public static void saveSettings(JFrame frame) {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (Exception e) {
                System.err.println("Error loading existing settings: " + e.getMessage());
            }
        }
        if (frame != null) {
            props.setProperty("x", String.valueOf(frame.getX()));
            props.setProperty("y", String.valueOf(frame.getY()));
            props.setProperty("width", String.valueOf(frame.getWidth()));
            props.setProperty("height", String.valueOf(frame.getHeight()));
        }
        updatePropertiesWithAppSettings(props);
        try (FileOutputStream out = new FileOutputStream(file)) {
            props.store(out, "Window and Application Settings");
        } catch (Exception e) {
            System.err.println("Error saving settings: " + e.getMessage());
        }
    }

    private static void updatePropertiesWithAppSettings(Properties props) {
        props.setProperty("fetchChaptersAuto", String.valueOf(fetchChaptersAuto));
        props.setProperty("fetchDelay", String.valueOf(fetchDelay));
        props.setProperty("fetchOnStart", String.valueOf(fetchOnStart));
        props.setProperty("hideExtra", String.valueOf(hideExtra));
        props.setProperty("textSize", textSize + "px");
        props.setProperty("hideBanned", String.valueOf(hideBanned));
        // Removed showBannedInBooks setting.
        props.setProperty("hideIgnoredChapters", String.valueOf(hideIgnoredChapters));
        // Save the beep setting.
        props.setProperty("beep", String.valueOf(beep));
    }

    public static void saveAppSettings() {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (Exception e) {
                System.err.println("Error loading existing settings: " + e.getMessage());
            }
        }
        updatePropertiesWithAppSettings(props);
        try (FileOutputStream out = new FileOutputStream(file)) {
            props.store(out, "Window and Application Settings");
        } catch (Exception e) {
            System.err.println("Error saving application settings: " + e.getMessage());
        }
    }

    public static void openProgramLocation() {
        try {
            Desktop.getDesktop().open(new File(".").getAbsoluteFile());
        } catch (Exception e) {
            JOptionPane.showMessageDialog(null, "Cannot open program location: " + e.getMessage());
        }
    }

    public static void showFetchSettingsDialog(JFrame parent) {
        // Updated layout: 5 rows x 2 columns to accommodate the new beep setting.
        JDialog dialog = new JDialog(parent, "Fetch Settings", true);
        dialog.setLayout(new GridLayout(5, 2, 5, 5));
        JCheckBox autoFetchCheckbox = new JCheckBox("Fetch Chapters Automatically", fetchChaptersAuto);
        JLabel delayLabel = new JLabel("Fetch Delay (ms):");
        JTextField delayField = new JTextField(String.valueOf(fetchDelay));
        JCheckBox fetchOnStartCheckbox = new JCheckBox("Fetch On Start", fetchOnStart);
        // New beep checkbox.
        JCheckBox beepCheckbox = new JCheckBox("Play Beep When Done", beep);
        JButton okButton = new JButton("OK");
        JButton cancelButton = new JButton("Cancel");
        
        dialog.add(autoFetchCheckbox);
        dialog.add(new JLabel());
        dialog.add(delayLabel);
        dialog.add(delayField);
        dialog.add(fetchOnStartCheckbox);
        dialog.add(new JLabel());
        dialog.add(beepCheckbox);
        dialog.add(new JLabel());
        dialog.add(okButton);
        dialog.add(cancelButton);
        
        okButton.addActionListener(e -> {
            try {
                fetchChaptersAuto = autoFetchCheckbox.isSelected();
                fetchDelay = Integer.parseInt(delayField.getText());
                fetchOnStart = fetchOnStartCheckbox.isSelected();
                beep = beepCheckbox.isSelected();
                saveAppSettings();
                dialog.dispose();
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(dialog, "Please enter a valid integer for Fetch Delay.");
            }
        });
        cancelButton.addActionListener(e -> dialog.dispose());
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }

    public static void showReadSettingsDialog(JFrame parent) {
        JDialog dialog = new JDialog(parent, "Read Settings", true);
        // Create a 4x2 grid layout with 5-pixel gaps.
        dialog.setLayout(new GridLayout(4, 2, 5, 5));
        
        // Row 1: Text size label and field.
        JLabel textSizeLabel = new JLabel("Text Size (6-30):");
        JTextField textSizeField = new JTextField(String.valueOf(textSize));
        
        // Row 2: Two checkboxes on the same row.
        JCheckBox hideBannedCheckbox = new JCheckBox("Hide banned", hideBanned);
        JCheckBox hideExtraCheckbox = new JCheckBox("Hide extra", hideExtra);
        
        // Row 3: OK and Cancel buttons.
        JButton okButton = new JButton("OK");
        JButton cancelButton = new JButton("Cancel");
        
        // Add components to the dialog.
        dialog.add(textSizeLabel);
        dialog.add(textSizeField);
        dialog.add(hideBannedCheckbox);
        dialog.add(hideExtraCheckbox);
        dialog.add(okButton);
        dialog.add(cancelButton);
        // Row 4: Two empty labels to fill the grid.
        dialog.add(new JLabel());
        dialog.add(new JLabel());
        
        okButton.addActionListener(e -> {
            try {
                int newTextSize = Integer.parseInt(textSizeField.getText());
                if (newTextSize < 6 || newTextSize > 30) {
                    throw new NumberFormatException("Text size out of range");
                }
                textSize = newTextSize;
                hideBanned = hideBannedCheckbox.isSelected();
                hideExtra = hideExtraCheckbox.isSelected();
                saveAppSettings();
                dialog.dispose();
                if (parent instanceof RoyalRip) {
                    ((RoyalRip) parent).refreshReadPane();
                }
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(dialog, "Please enter a valid integer between 6 and 30 for Text Size.");
            }
        });
        
        cancelButton.addActionListener(e -> dialog.dispose());
        
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        dialog.setResizable(false);
        dialog.setVisible(true);
    }

    public static void showChapterSettingsDialog(JFrame parent) {
        JDialog dialog = new JDialog(parent, "Chapter Settings", true);
        dialog.setLayout(new GridLayout(2, 1, 5, 5));
        JCheckBox hideIgnoredCheckbox = new JCheckBox("Hide ignored chapters", hideIgnoredChapters);
        dialog.add(hideIgnoredCheckbox);
        JButton okButton = new JButton("OK");
        okButton.addActionListener(e -> {
            hideIgnoredChapters = hideIgnoredCheckbox.isSelected();
            saveAppSettings();
            if (parent instanceof RoyalRip) {
                RoyalRip rr = (RoyalRip) parent;
                rr.getChaptersPanel().refreshTable();
            }
            dialog.dispose();
        });
        dialog.add(okButton);
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }

    // Table settings for Books.
    public static void loadLibraryTableSettings(JTable table) {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (IOException e) {
                System.err.println("Error loading book table settings: " + e.getMessage());
            }
        }
        TableColumnModel columnModel = table.getColumnModel();
        for (int i = 0; i < columnModel.getColumnCount(); i++) {
            String key = "bookCol" + i;
            String value = props.getProperty(key);
            if (value != null) {
                try {
                    int width = Integer.parseInt(value);
                    columnModel.getColumn(i).setPreferredWidth(width);
                } catch (NumberFormatException e) {
                    System.err.println("Invalid width for " + key);
                }
            }
        }
    }

    public static void saveLibraryTableSettings(JTable table) {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (IOException e) {
                System.err.println("Error loading existing settings for book table: " + e.getMessage());
            }
        }
        TableColumnModel columnModel = table.getColumnModel();
        for (int i = 0; i < columnModel.getColumnCount(); i++) {
            String key = "bookCol" + i;
            int width = columnModel.getColumn(i).getWidth();
            props.setProperty(key, String.valueOf(width));
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            props.store(out, "Window, Application and Book Table Settings");
        } catch (IOException e) {
            System.err.println("Error saving book table settings: " + e.getMessage());
        }
    }

    public static void loadChaptersTableSettings(JTable table) {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (IOException e) {
                System.err.println("Error loading chapters table settings: " + e.getMessage());
            }
        }
        TableColumnModel columnModel = table.getColumnModel();
        for (int i = 0; i < columnModel.getColumnCount(); i++) {
            String key = "chapCol" + i;
            String value = props.getProperty(key);
            if (value != null) {
                try {
                    int width = Integer.parseInt(value);
                    columnModel.getColumn(i).setPreferredWidth(width);
                } catch (NumberFormatException e) {
                    System.err.println("Invalid width for " + key);
                }
            }
        }
    }

    public static void saveChaptersTableSettings(JTable table) {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (IOException e) {
                System.err.println("Error loading existing settings for chapters table: " + e.getMessage());
            }
        }
        TableColumnModel columnModel = table.getColumnModel();
        for (int i = 0; i < columnModel.getColumnCount(); i++) {
            String key = "chapCol" + i;
            int width = columnModel.getColumn(i).getWidth();
            props.setProperty(key, String.valueOf(width));
        }
        try (FileOutputStream out = new FileOutputStream(file)) {
            props.store(out, "Window, Application and Chapters Table Settings");
        } catch (IOException e) {
            System.err.println("Error saving chapters table settings: " + e.getMessage());
        }
    }
    
    // New methods for the banned phrases editor size.
    public static Dimension getBannedSize() {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        int width = 500;
        int height = 400;
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
                width = Integer.parseInt(props.getProperty("bannedWidth", "500"));
                height = Integer.parseInt(props.getProperty("bannedHeight", "400"));
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return new Dimension(width, height);
    }
    
    public static void saveBannedSize(int width, int height) {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        props.setProperty("bannedWidth", String.valueOf(width));
        props.setProperty("bannedHeight", String.valueOf(height));
        try (FileOutputStream out = new FileOutputStream(file)) {
            props.store(out, "Window, Application and Banned Editor Settings");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
    
    public static int getLeftSplitDivider() {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (Exception ex) {
                System.err.println("Error loading left split divider: " + ex.getMessage());
            }
        }
        return Integer.parseInt(props.getProperty("leftSplitDivider", "200"));
    }

    public static int getMainSplitDivider() {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (Exception ex) {
                System.err.println("Error loading main split divider: " + ex.getMessage());
            }
        }
        return Integer.parseInt(props.getProperty("mainSplitDivider", "600"));
    }

    public static void saveSplitPanePositions(int leftSplitDivider, int mainSplitDivider) {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (Exception ex) {
                System.err.println("Error loading settings for split panes: " + ex.getMessage());
            }
        }
        props.setProperty("leftSplitDivider", String.valueOf(leftSplitDivider));
        props.setProperty("mainSplitDivider", String.valueOf(mainSplitDivider));
        try (FileOutputStream out = new FileOutputStream(file)) {
            props.store(out, "Window, Application and Split Pane Settings");
        } catch (Exception ex) {
            System.err.println("Error saving split pane settings: " + ex.getMessage());
        }
    }
    public static void showColourSettingsDialog(JFrame parent) {
        // Load current properties
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        try {
            if (file.exists()) {
                try (FileInputStream in = new FileInputStream(file)) {
                    props.load(in);
                }
            }
        } catch (IOException ex) {
            ex.printStackTrace();
        }
        
        // Define the symbols and their associated property keys and default values.
        String[] symbols = {"🚫", "✔", "📖", "🏆"};
        // For each symbol: [0] symbol colour, [1] background colour, [2] text colour.
        String[][] keys = {
            {"color_banned_symbol", "color_banned_bg", "color_banned_text"},
            {"color_fetched_symbol", "color_fetched_bg", "color_fetched_text"},
            {"color_read_symbol", "color_read_bg", "color_read_text"},
            {"color_complete_symbol", "color_complete_bg", "color_complete_text"}
        };
        String[][] defaults = {
            {"#FF0000", "#FFFFFF", "#000000"},  // For 🚫: red symbol, white background, black text.
            {"#00FF00", "#FFFFFF", "#000000"},  // For ✔: green symbol, white background, black text.
            {"#800080", "#FFFFFF", "#000000"},  // For 📖: purple symbol, white background, black text.
            {"#FFD700", "#FFFFFF", "#000000"}   // For 🏆: gold symbol, white background, black text.
        };
        
        // Create the dialog.
        JDialog dialog = new JDialog(parent, "Colour Settings", true);
        dialog.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridx = 0; 
        gbc.gridy = 0;
        
        // We'll store the colour chooser buttons in a 2D array for later retrieval.
        JButton[][] colorButtons = new JButton[symbols.length][3];
        
        // For each symbol, create a row.
        for (int i = 0; i < symbols.length; i++) {
            // Label for the symbol.
            JLabel symbolLabel = new JLabel(symbols[i]);
            gbc.gridx = 0;
            gbc.weightx = 0;
            dialog.add(symbolLabel, gbc);
            
            // For each of the three colours (symbol, background, text)
            for (int j = 0; j < 3; j++) {
                gbc.gridx = j + 1;
                gbc.weightx = 1.0;
                String key = keys[i][j];
                String colorHex = props.getProperty(key, defaults[i][j]);
                // Create a button to choose a colour.
                JButton btn = new JButton();
                try {
                    btn.setBackground(Color.decode(colorHex));
                } catch (Exception ex) {
                    btn.setBackground(Color.WHITE);
                }
                btn.setText(colorHex);
                btn.addActionListener(e -> {
                    Color chosen = JColorChooser.showDialog(dialog, "Choose Color", btn.getBackground());
                    if (chosen != null) {
                        String hex = String.format("#%02X%02X%02X", chosen.getRed(), chosen.getGreen(), chosen.getBlue());
                        btn.setBackground(chosen);
                        btn.setText(hex);
                    }
                });
                colorButtons[i][j] = btn;
                dialog.add(btn, gbc);
            }
            gbc.gridy++;
        }
        
        // Add OK and Cancel buttons in a panel.
        gbc.gridx = 0;
        gbc.gridwidth = 4;
        JPanel buttonPanel = new JPanel();
        JButton okButton = new JButton("OK");
        JButton cancelButton = new JButton("Cancel");
        buttonPanel.add(okButton);
        buttonPanel.add(cancelButton);
        dialog.add(buttonPanel, gbc);
        
        // Action for OK button: save the new colour settings.
        okButton.addActionListener(e -> {
            for (int i = 0; i < symbols.length; i++) {
                for (int j = 0; j < 3; j++) {
                    String key = keys[i][j];
                    String hex = colorButtons[i][j].getText();
                    props.setProperty(key, hex);
                }
            }
            try (FileOutputStream out = new FileOutputStream(file)) {
                props.store(out, "Window, Application and Colour Settings");
            } catch (IOException ex) {
                ex.printStackTrace();
            }
            dialog.dispose();
        });
        
        cancelButton.addActionListener(e -> dialog.dispose());
        
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }
}
