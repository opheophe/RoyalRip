import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.util.Properties;
import java.awt.Desktop;

public class ExportHTML {

    private static final String SETTINGS_FILE = "settings.ini";
    private static final String EXPORT_PATH_KEY = "exportPath";

    /**
     * Retrieves the last used export directory from the INI file.
     * Returns the user's home directory if not found.
     */
    public static String getExportPath() {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
                return props.getProperty(EXPORT_PATH_KEY, System.getProperty("user.home"));
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        return System.getProperty("user.home");
    }

    /**
     * Saves the export directory to the INI file.
     */
    public static void setExportPath(String path) {
        Properties props = new Properties();
        File file = new File(SETTINGS_FILE);
        if (file.exists()) {
            try (FileInputStream in = new FileInputStream(file)) {
                props.load(in);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        props.setProperty(EXPORT_PATH_KEY, path);
        try (FileOutputStream out = new FileOutputStream(file)) {
            props.store(out, "Updated export path");
        } catch (IOException e) {
            e.printStackTrace();
        }
    }


    public static void exportHTML(String content, Component parent) {
        // Use the system look and feel
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch(Exception ex) {
            ex.printStackTrace();
        }

        // Use a simple default file name.
        String defaultFileName = "export.html";

        JFileChooser fileChooser = new JFileChooser(getExportPath());
        fileChooser.setDialogTitle("Export to HTML");
        fileChooser.setSelectedFile(new File(defaultFileName));
        fileChooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("HTML Files", "html", "htm"));
        
        int userSelection = fileChooser.showSaveDialog(parent);
        if (userSelection == JFileChooser.APPROVE_OPTION) {
            File fileToSave = fileChooser.getSelectedFile();
            // Wrap the content in a minimal HTML document.
            String fullHtml = "<html><head><meta charset='UTF-8'></head><body>" 
                              + content
                              + "</body></html>";
            try (BufferedWriter writer = new BufferedWriter(new FileWriter(fileToSave))) {
                writer.write(fullHtml);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(parent, "Error saving file: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            // Save the directory as the last-used path.
            setExportPath(fileChooser.getCurrentDirectory().getAbsolutePath());
            int openLocation = JOptionPane.showConfirmDialog(parent, "Export successful.\nDo you want to open the file location?", "Export", JOptionPane.YES_NO_OPTION);
            if (openLocation == JOptionPane.YES_OPTION) {
                try {
                    Desktop.getDesktop().open(fileToSave.getParentFile());
                } catch (IOException ex) {
                    JOptionPane.showMessageDialog(parent, "Error opening file location: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                }
            }
        }
    }
}
