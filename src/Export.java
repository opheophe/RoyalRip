import java.awt.Desktop;
import java.awt.FileDialog;
import java.awt.Frame;
import java.nio.charset.StandardCharsets;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.List;
import java.util.Properties;
import java.util.regex.Pattern;
import java.io.BufferedReader;
import java.io.FileReader;

public class Export {
    /**
     * Exports the combined HTML content from selected chapters using a native FileDialog.
     * Behavior:
     *  - If exactly one chapter is selected, export it regardless of its ignored status.
     *  - If more than one chapter is selected, skip chapters marked as ignored.
     * The default filename is built as "<Book> - <Author> - <First non-empty label>.html"
     * or "<Book> - <Author>.html" if no non-empty label exists.
     *
     * @param parent      The parent frame.
     * @param fetchedTable The JTable showing chapters.
     * @param bookUrl     The URL of the current book.
     * @param author      The book's author.
     * @param bookName    The book's name.
     * @param hideBanned  If true, banned phrases will be removed.
     */
    public static void exportSelectedChapters(Frame parent, JTable fetchedTable, 
                                                String bookUrl, String author, String bookName, boolean hideBanned) {
        int[] selectedRows = fetchedTable.getSelectedRows();
        if (selectedRows == null || selectedRows.length == 0) {
            JOptionPane.showMessageDialog(parent, "No chapters selected.", "Export", JOptionPane.WARNING_MESSAGE);
            return;
        }
        
        // Retrieve chapters from BookStorage.
        JSONArray chapters = BookStorage.getChapters(bookUrl);
        
        // Build default label: use first non-empty label among chapters.
        String defaultLabel = "";
        for (int i = 0; i < chapters.length(); i++) {
            JSONObject chapter = chapters.getJSONObject(i);
            String label = chapter.optString("label", "").trim();
            if (!label.isEmpty()) {
                defaultLabel = label;
                break;
            }
        }
        
        // Build default filename with order: <Book> - <Author> - <Label>.html
        String defaultFilename;
        if (!defaultLabel.isEmpty()) {
            defaultFilename = bookName + " - " + author + " - " + defaultLabel + ".html";
        } else {
            defaultFilename = bookName + " - " + author + ".html";
        }
        
        StringBuilder combinedHtml = new StringBuilder();
        if (selectedRows.length == 1) {
            int row = selectedRows[0];
            String chapterUrl = (String) fetchedTable.getModel().getValueAt(row, 4);
            String chapterContent = "Chapter not fetched yet.";
            for (int i = 0; i < chapters.length(); i++) {
                JSONObject chapter = chapters.getJSONObject(i);
                if (chapter.getString("url").equals(chapterUrl)) {
                    String html = chapter.optString("html", "");
                    if (!html.isEmpty()) {
                        chapterContent = html;
                    }
                    break;
                }
            }
            combinedHtml.append(chapterContent);
        } else {
            for (int row : selectedRows) {
                String chapterUrl = (String) fetchedTable.getModel().getValueAt(row, 4);
                boolean ignored = false;
                String chapterContent = "Chapter not fetched yet.";
                for (int i = 0; i < chapters.length(); i++) {
                    JSONObject chapter = chapters.getJSONObject(i);
                    if (chapter.getString("url").equals(chapterUrl)) {
                        ignored = chapter.optBoolean("ignored", false);
                        String html = chapter.optString("html", "");
                        if (!html.isEmpty()) {
                            chapterContent = html;
                        }
                        break;
                    }
                }
                if (!ignored) {
                    combinedHtml.append(chapterContent).append("<hr>");
                }
            }
        }
        
        String rawHtml = "<html>" + combinedHtml.toString() + "</html>";
        String processedHtml;
        if (hideBanned) {
            processedHtml = rawHtml;
            String[] bannedPhrases = loadBannedPhrases();
            for (String phrase : bannedPhrases) {
                processedHtml = processedHtml.replaceAll("(?i)" + Pattern.quote(phrase), "");
            }
            processedHtml = processedHtml.replaceAll("(?i)<p>\\s*</p>", "");
            processedHtml = processedHtml.replaceAll("(?i)<br\\s*/?>", "");
        } else {
            processedHtml = rawHtml;
            String[] bannedPhrases = loadBannedPhrases();
            for (String phrase : bannedPhrases) {
                processedHtml = processedHtml.replaceAll("(?i)" + Pattern.quote(phrase),
                        "<span style=\"color:red;\">" + phrase + "</span>");
            }
        }
        // Apply extra pagebreak removal on export as well.
        Properties settings = new Properties();
        try (FileReader reader = new FileReader("settings.ini")) {
            settings.load(reader);
        } catch (Exception e) {
            // If there's an error loading settings, default to false.
        }
        boolean removeExtra = Boolean.parseBoolean(settings.getProperty("removeExtraPagebreaks", "false"));
        if (removeExtra) {
            processedHtml = processedHtml.replaceAll("(?i)<p[^>]*>\\s*(?:&nbsp;\\s*)*</p>", "");
            processedHtml = processedHtml.replaceAll("(?i)(<br\\s*/?>\\s*){2,}", "<br>");
        }
        
        FileDialog fileDialog = new FileDialog(parent, "Save as HTML", FileDialog.SAVE);
        fileDialog.setFile(defaultFilename);
        fileDialog.setVisible(true);
        String directory = fileDialog.getDirectory();
        String filename = fileDialog.getFile();
        if (directory != null && filename != null) {
            java.io.File fileToSave = new java.io.File(directory, filename);
            try (java.io.OutputStreamWriter writer = new java.io.OutputStreamWriter(
                    new java.io.FileOutputStream(fileToSave), StandardCharsets.UTF_8)) {
                writer.write(processedHtml);
                int choice = JOptionPane.showConfirmDialog(
                        parent, 
                        "Export successful. Open save location?", 
                        "Export", 
                        JOptionPane.YES_NO_OPTION);
                if (choice == JOptionPane.YES_OPTION) {
                    Desktop.getDesktop().open(fileToSave.getParentFile());
                }
            } catch (java.io.IOException ex) {
                JOptionPane.showMessageDialog(parent, "Error saving file: " + ex.getMessage(), "Export Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }
    
    private static String[] loadBannedPhrases() {
        java.io.File file = new java.io.File("BannedPhrases.txt");
        if (!file.exists()) {
            return new String[0];
        }
        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            List<String> phrases = new java.util.ArrayList<>();
            String line;
            while ((line = br.readLine()) != null) {
                if (!line.trim().isEmpty()) {
                    phrases.add(line.trim());
                }
            }
            return phrases.toArray(new String[0]);
        } catch (java.io.IOException ex) {
            ex.printStackTrace();
            return new String[0];
        }
    }
}
