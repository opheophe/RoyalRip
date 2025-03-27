import javax.swing.*;
import javax.swing.table.TableColumnModel;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.util.Properties;

public class Settings {
    private static final String SETTINGS_FILE = "set.ini";

    // Application settings variables with default values.
    public static boolean fetchChaptersAuto = true;
    public static int fetchDelay = 2000;
    public static boolean fetchOnStart = false;
    public static boolean hideExtra = false;         // renamed from removeExtraPagebreaks
    public static int textSize = 16;
    public static boolean hideBanned = false;          // renamed from removeBannedPhrases

    // Loads both window bounds and application settings from set.ini.
    public static void loadSettings(JFrame frame) {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
                // Load and apply window bounds.
                int x = Integer.parseInt(props.getProperty("x", "100"));
                int y = Integer.parseInt(props.getProperty("y", "100"));
                int width = Integer.parseInt(props.getProperty("width", "800"));
                int height = Integer.parseInt(props.getProperty("height", "600"));
                frame.setBounds(x, y, width, height);
                
                // Load application settings.
                fetchChaptersAuto = Boolean.parseBoolean(props.getProperty("fetchChaptersAuto", "true"));
                fetchDelay = Integer.parseInt(props.getProperty("fetchDelay", "2000"));
                fetchOnStart = Boolean.parseBoolean(props.getProperty("fetchOnStart", "false"));
                
                // New keys for hideExtra and hideBanned.
                hideExtra = Boolean.parseBoolean(props.getProperty("hideExtra", "false"));
                
                String ts = props.getProperty("textSize", "16px");
                if (ts.endsWith("px")) {
                    ts = ts.substring(0, ts.length() - 2);
                }
                textSize = Integer.parseInt(ts);
                
                hideBanned = Boolean.parseBoolean(props.getProperty("hideBanned", "false"));
            } catch (IOException | NumberFormatException ex) {
                System.err.println("Error loading settings: " + ex.getMessage());
                frame.setBounds(100, 100, 800, 600);
            }
        } else {
            frame.setBounds(100, 100, 800, 600);
        }
    }

    // Saves both window bounds and application settings to set.ini.
    public static void saveSettings(JFrame frame) {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if (file.exists()){
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (IOException ex) {
                System.err.println("Error loading existing settings: " + ex.getMessage());
            }
        }
        if(frame != null) {
            props.setProperty("x", Integer.toString(frame.getX()));
            props.setProperty("y", Integer.toString(frame.getY()));
            props.setProperty("width", Integer.toString(frame.getWidth()));
            props.setProperty("height", Integer.toString(frame.getHeight()));
        }
        updatePropertiesWithAppSettings(props);
        
        try (FileOutputStream out = new FileOutputStream(SETTINGS_FILE)) {
            props.store(out, "Window and Application settings");
        } catch (IOException ex) {
            System.err.println("Error saving settings: " + ex.getMessage());
        }
    }
    
    // Helper: updates properties with the application settings.
    private static void updatePropertiesWithAppSettings(Properties props) {
        props.setProperty("fetchChaptersAuto", Boolean.toString(fetchChaptersAuto));
        props.setProperty("fetchDelay", Integer.toString(fetchDelay));
        props.setProperty("fetchOnStart", Boolean.toString(fetchOnStart));
        props.setProperty("hideExtra", Boolean.toString(hideExtra));   // updated key
        props.setProperty("textSize", textSize + "px");
        props.setProperty("hideBanned", Boolean.toString(hideBanned));   // updated key
    }
    
    // Saves only application settings (without modifying window bounds).
    public static void saveAppSettings() {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if(file.exists()){
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (IOException ex) {
                System.err.println("Error loading existing settings: " + ex.getMessage());
            }
        }
        updatePropertiesWithAppSettings(props);
        try (FileOutputStream out = new FileOutputStream(SETTINGS_FILE)) {
            props.store(out, "Window and Application settings");
        } catch (IOException ex) {
            System.err.println("Error saving application settings: " + ex.getMessage());
        }
    }
    
    // Opens the program's folder in the system file explorer.
    public static void openProgramLocation() {
        try {
            Desktop desktop = Desktop.getDesktop();
            desktop.open(new File(".").getAbsoluteFile());
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(null, "Cannot open program location: " + ex.getMessage());
        }
    }
    
    // Displays a dialog for the "Fetch settings" options.
    public static void showFetchSettingsDialog(JFrame parent) {
        JDialog dialog = new JDialog(parent, "Fetch Settings", true);
        dialog.setLayout(new GridLayout(4, 2, 5, 5));
        
        JCheckBox autoFetchCheckbox = new JCheckBox("Fetch Chapters Automatically", fetchChaptersAuto);
        JLabel delayLabel = new JLabel("Fetch Delay (ms):");
        JTextField delayField = new JTextField(Integer.toString(fetchDelay));
        JCheckBox fetchOnStartCheckbox = new JCheckBox("Fetch On Start", fetchOnStart);
        
        JButton okButton = new JButton("OK");
        JButton cancelButton = new JButton("Cancel");
        
        dialog.add(autoFetchCheckbox);
        dialog.add(new JLabel()); // spacer
        dialog.add(delayLabel);
        dialog.add(delayField);
        dialog.add(fetchOnStartCheckbox);
        dialog.add(new JLabel()); // spacer
        dialog.add(okButton);
        dialog.add(cancelButton);
        
        okButton.addActionListener(e -> {
            try {
                fetchChaptersAuto = autoFetchCheckbox.isSelected();
                fetchDelay = Integer.parseInt(delayField.getText());
                fetchOnStart = fetchOnStartCheckbox.isSelected();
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
    
    // Displays a dialog for the "View settings" options.
    public static void showViewSettingsDialog(JFrame parent) {
        JDialog dialog = new JDialog(parent, "View Settings", true);
        dialog.setLayout(new GridLayout(4, 2, 5, 5));
        
        JLabel textSizeLabel = new JLabel("Text Size (6-30):");
        JTextField textSizeField = new JTextField(Integer.toString(textSize));
        
        // Updated checkbox labels for hiding options.
        JCheckBox hideBannedCheckbox = new JCheckBox("Hide banned", hideBanned);
        JCheckBox hideExtraCheckbox = new JCheckBox("Hide extra linebreaks", hideExtra);
        
        JButton okButton = new JButton("OK");
        JButton cancelButton = new JButton("Cancel");
        
        dialog.add(textSizeLabel);
        dialog.add(textSizeField);
        dialog.add(hideBannedCheckbox);
        dialog.add(new JLabel()); // spacer
        dialog.add(hideExtraCheckbox);
        dialog.add(new JLabel()); // spacer
        dialog.add(okButton);
        dialog.add(cancelButton);
        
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
            } catch(NumberFormatException ex) {
                JOptionPane.showMessageDialog(dialog, "Please enter a valid integer between 6 and 30 for Text Size.");
            }
        });
        
        cancelButton.addActionListener(e -> dialog.dispose());
        
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }
    
 // Loads the library table's column widths from set.ini.
    public static void loadLibraryTableSettings(JTable table) {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if(file.exists()){
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (IOException ex) {
                System.err.println("Error loading library table settings: " + ex.getMessage());
            }
        }
        TableColumnModel columnModel = table.getColumnModel();
        for (int i = 0; i < columnModel.getColumnCount(); i++) {
            String key = "libraryCol" + i;
            String value = props.getProperty(key);
            if(value != null) {
                try {
                    int width = Integer.parseInt(value);
                    columnModel.getColumn(i).setPreferredWidth(width);
                } catch(NumberFormatException ex) {
                    System.err.println("Invalid width for " + key);
                }
            }
        }
    }

    // Saves the current library table's column widths to set.ini.
    public static void saveLibraryTableSettings(JTable table) {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        // Load existing properties.
        if(file.exists()){
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (IOException ex) {
                System.err.println("Error loading existing settings for library table: " + ex.getMessage());
            }
        }
        TableColumnModel columnModel = table.getColumnModel();
        for (int i = 0; i < columnModel.getColumnCount(); i++) {
            String key = "libraryCol" + i;
            int width = columnModel.getColumn(i).getWidth();
            props.setProperty(key, Integer.toString(width));
        }
        try (FileOutputStream out = new FileOutputStream(SETTINGS_FILE)) {
            props.store(out, "Window, Application and Library Table settings");
        } catch (IOException ex) {
            System.err.println("Error saving library table settings: " + ex.getMessage());
        }
    }

}
