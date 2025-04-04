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

    /**
     * Exports the provided HTML content to an HTML file.
     * The exported file will have a header with the book title and author.
     * The default file name is constructed as "Book Title - Author.html".
     * After saving, a popup asks if the user wants to open the file's location.
     * The last used save location is persisted in the INI file.
     *
     * Note: This class remains independent of how book content is stored.
     * With the new design, book details (including chapters) are stored in separate files,
     * and ExportHTML simply receives the complete HTML content to export.
     *
     * @param content   The HTML content to export.
     * @param bookTitle The title of the book.
     * @param author    The author of the book.
     * @param parent    The parent component for dialogs.
     */
    public static void exportHTML(String content, String bookTitle, String author, Component parent) {
        // Set system Look & Feel for a more modern file dialog.
        try {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
        } catch(Exception ex) {
            ex.printStackTrace();
        }

        // Sanitize file name parts by replacing illegal filename characters.
        String safeBookTitle = bookTitle.replaceAll("[\\\\/:*?\"<>|]", "_");
        String safeAuthor = author.replaceAll("[\\\\/:*?\"<>|]", "_");
        String defaultFileName = safeBookTitle + " - " + safeAuthor + ".html";

        JFileChooser fileChooser = new JFileChooser(getExportPath());
        fileChooser.setDialogTitle("Export to HTML");
        fileChooser.setSelectedFile(new File(defaultFileName));
        fileChooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter("HTML Files", "html", "htm"));
        
        int userSelection = fileChooser.showSaveDialog(parent);
        if (userSelection == JFileChooser.APPROVE_OPTION) {
            File fileToSave = fileChooser.getSelectedFile();
            // Build header HTML.
            String header = "";
           // header+="<h1>" + bookTitle + "</h1>" + "<b>Author:</b> " + author + "<hr>";
            // Prepend header to the provided content.
            String fullHtml = "<html><head><meta charset='UTF-8'></head><body>" 
                              + header + content 
                              + "</body></html>";
            try (BufferedWriter writer = new BufferedWriter(new FileWriter(fileToSave))) {
                writer.write(fullHtml);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(parent, "Error saving file: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            // Save the current directory as the last-used export path.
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
