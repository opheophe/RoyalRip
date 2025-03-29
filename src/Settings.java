/*
 * Settings.java
 *
 * This file manages application settings, including window dimensions, fetch options,
 * text size, and various display preferences. It loads and saves these settings
 * to an INI file ("settings.ini"). Additional settings include options for banned
 * phrases, showing banned items in the Books pane, hiding ignored chapters, and
 * storing the banned phrases editor size.
 *
 * This version preserves all previous functionality and adds new Chapter Settings and
 * banned size functionality without removing any existing code.
 *
 * Author: [Your Name]
 * Date: [Today's Date]
 */

import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.GridLayout;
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
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.event.ChangeEvent;
import javax.swing.event.ListSelectionEvent;
import javax.swing.table.TableColumnModel;
import javax.swing.event.TableColumnModelEvent;

public class Settings {
    private static final String SETTINGS_FILE = "settings.ini";

    // Application settings with default values.
    public static boolean fetchChaptersAuto = true;
    public static int fetchDelay = 2000;
    public static boolean fetchOnStart = false;
    public static boolean hideExtra = false;
    public static int textSize = 16;
    public static boolean hideBanned = false;
    public static boolean showBannedInBooks = false;
    // New setting: hide ignored chapters in the Chapters pane.
    public static boolean hideIgnoredChapters = false;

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
                showBannedInBooks = Boolean.parseBoolean(props.getProperty("showBannedInBooks", "false"));
                hideIgnoredChapters = Boolean.parseBoolean(props.getProperty("hideIgnoredChapters", "false"));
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
        props.setProperty("showBannedInBooks", String.valueOf(showBannedInBooks));
        props.setProperty("hideIgnoredChapters", String.valueOf(hideIgnoredChapters));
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
        JDialog dialog = new JDialog(parent, "Fetch Settings", true);
        dialog.setLayout(new GridLayout(4, 2, 5, 5));
        JCheckBox autoFetchCheckbox = new JCheckBox("Fetch Chapters Automatically", fetchChaptersAuto);
        JLabel delayLabel = new JLabel("Fetch Delay (ms):");
        JTextField delayField = new JTextField(String.valueOf(fetchDelay));
        JCheckBox fetchOnStartCheckbox = new JCheckBox("Fetch On Start", fetchOnStart);
        JButton okButton = new JButton("OK");
        JButton cancelButton = new JButton("Cancel");
        dialog.add(autoFetchCheckbox);
        dialog.add(new JLabel());
        dialog.add(delayLabel);
        dialog.add(delayField);
        dialog.add(fetchOnStartCheckbox);
        dialog.add(new JLabel());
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

    public static void showReadSettingsDialog(JFrame parent) {
        JDialog dialog = new JDialog(parent, "Read Settings", true);
        dialog.setLayout(new GridLayout(5, 2, 5, 5));
        JLabel textSizeLabel = new JLabel("Text Size (6-30):");
        JTextField textSizeField = new JTextField(String.valueOf(textSize));
        JCheckBox hideBannedCheckbox = new JCheckBox("Hide banned", hideBanned);
        JCheckBox hideExtraCheckbox = new JCheckBox("Hide extra", hideExtra);
        JCheckBox showBannedCheckbox = new JCheckBox("Show banned in books", showBannedInBooks);
        JButton okButton = new JButton("OK");
        JButton cancelButton = new JButton("Cancel");
        dialog.add(textSizeLabel);
        dialog.add(textSizeField);
        dialog.add(hideBannedCheckbox);
        dialog.add(new JLabel());
        dialog.add(hideExtraCheckbox);
        dialog.add(new JLabel());
        dialog.add(showBannedCheckbox);
        dialog.add(new JLabel());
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
                showBannedInBooks = showBannedCheckbox.isSelected();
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
            // Trigger update of chapters panel if available.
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
        // Default to 200 if not set.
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
        // Default to 600 if not set.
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

    
}
