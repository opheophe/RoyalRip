import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

public class Read extends JPanel {

    private JEditorPane htmlPane;
    private JButton exportButton;
    private JButton addBannedButton;
    private JButton nextPageButton;

    public Read() {
        setLayout(new BorderLayout());
        
        // Top panel with buttons using a consistent FlowLayout.
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2));
        exportButton = new JButton("Export to HTML");
        addBannedButton = new JButton("Add banned phrase");
        nextPageButton = new JButton("Next page");
        
        // Placeholder for export functionality.
        exportButton.addActionListener(e -> {
            // TODO: Implement export functionality.
        });
        
        // Action for Add banned phrase.
        addBannedButton.addActionListener(e -> {
            // Get selected text from the HTML pane.
            String selectedText = htmlPane.getSelectedText();
            if (selectedText == null || selectedText.trim().isEmpty()) {
                JOptionPane.showMessageDialog(Read.this, "No text selected.", 
                        "Add banned phrase", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String bannedPhrase = selectedText.trim();
            try (FileWriter fw = new FileWriter("BannedPhrases.txt", true);
                 BufferedWriter bw = new BufferedWriter(fw);
                 PrintWriter out = new PrintWriter(bw)) {
                out.println(bannedPhrase);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(Read.this, "Error saving banned phrase: " + ex.getMessage(),
                        "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            JOptionPane.showMessageDialog(Read.this, "Banned phrase saved.", 
                    "Success", JOptionPane.INFORMATION_MESSAGE);
        });
        
        // Placeholder for next page functionality.
        nextPageButton.addActionListener(e -> {
            // TODO: Implement page navigation functionality.
        });
        
        buttonPanel.add(exportButton);
        buttonPanel.add(addBannedButton);
        buttonPanel.add(nextPageButton);
        add(buttonPanel, BorderLayout.NORTH);
        
        // Create the HTML pane.
        htmlPane = new JEditorPane();
        htmlPane.setContentType("text/html");
        htmlPane.setEditable(false);
        
        // Set the text size using CSS based on the Settings.
        int textSize = Settings.textSize;  // Assumes Settings.textSize is accessible.
        String initialHtml = "<html><head><style>body { font-size: " + textSize + "px; }</style></head><body></body></html>";
        htmlPane.setText(initialHtml);
        // Set caret at the top.
        htmlPane.setCaretPosition(0);
        
        JScrollPane scrollPane = new JScrollPane(htmlPane);
        add(scrollPane, BorderLayout.CENTER);
    }
    
    /**
     * Sets the content of the HTML pane. This method processes the HTML using the banned phrases
     * logic (if applicable) and then displays it. The caret is moved to the top.
     */
    public void setContent(String html) {
        html = processBannedPhrases(html);
        htmlPane.setText(html);
        htmlPane.setCaretPosition(0);
    }
    
    /**
     * Processes the given HTML by replacing banned phrases.
     * Banned phrases are read from "BannedPhrases.txt". Depending on Settings.hideBanned,
     * the phrases are either removed or highlighted in red.
     */
    private String processBannedPhrases(String html) {
        List<String> banned = new ArrayList<>();
        File file = new File("BannedPhrases.txt");
        if (file.exists()) {
            try (BufferedReader br = new BufferedReader(new FileReader(file))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (!line.trim().isEmpty()) {
                        banned.add(line.trim());
                    }
                }
            } catch (IOException ex) {
                ex.printStackTrace();
            }
        }
        boolean hide = Settings.hideBanned;
        for (String phrase : banned) {
            String trimmedPhrase = phrase.trim();
            if (!trimmedPhrase.isEmpty()) {
                if (hide) {
                    html = html.replaceAll("(?i)" + Pattern.quote(trimmedPhrase), "");
                } else {
                    html = html.replaceAll("(?i)" + Pattern.quote(trimmedPhrase),
                            "<span style=\"color:red;\">" + trimmedPhrase + "</span>");
                }
            }
        }
        if (hide) {
            html = html.replaceAll("(?i)<p>\\s*</p>", "");
            html = html.replaceAll("(?i)<br\\s*/?>", "");
        }
        return html;
    }
}
