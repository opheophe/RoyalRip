import javax.swing.*;
import javax.swing.text.BadLocationException;

import java.awt.*;
import java.awt.geom.Point2D;
import java.io.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.LinkedHashMap;
import java.util.Map;
import org.json.JSONObject;

public class Read extends JPanel {

    private JEditorPane htmlPane;
    private JButton exportButton;
    private JButton addBannedButton;
    private JButton nextPageButton;
    private JButton prevPageButton;

    public Read() {
        setLayout(new BorderLayout());
        
        // Top panel with buttons using a consistent FlowLayout.
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2));
        exportButton = new JButton("Export to HTML");
        addBannedButton = new JButton("Add banned phrase");
        prevPageButton = new JButton("↑");     
        nextPageButton = new JButton("↓");
        
       
        
        // Add banned phrase action.
        addBannedButton.addActionListener(e -> {
            String selectedText = htmlPane.getSelectedText();
            if (selectedText == null || selectedText.trim().isEmpty()) {
                JOptionPane.showMessageDialog(Read.this, "No text selected.", "Add banned phrase", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String bannedPhrase = selectedText.trim();
            try (FileWriter fw = new FileWriter("BannedPhrases.txt", true);
                 BufferedWriter bw = new BufferedWriter(fw);
                 PrintWriter out = new PrintWriter(bw)) {
                out.println(bannedPhrase);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(Read.this, "Error saving banned phrase: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            JOptionPane.showMessageDialog(Read.this, "Banned phrase saved.", "Success", JOptionPane.INFORMATION_MESSAGE);
        });
        
        prevPageButton.addActionListener(e -> {
            // Get the visible area of the editor pane.
            Rectangle viewRect = htmlPane.getVisibleRect();
            // Calculate new y-coordinate by subtracting one viewport height.
            int newY = viewRect.y - viewRect.height;
            // Clamp newY to 0 (do not scroll above the start).
            if (newY < 0) {
                newY = 0;
            }
            // Use x = 0 so that horizontal position is fixed.
            int pos = htmlPane.viewToModel2D(new Point2D.Double(0, newY));
            try {
                // Convert the model offset to view coordinates (as a Shape).
                Shape shape = htmlPane.modelToView2D(pos);
                if (shape != null) {
                    Rectangle posRect = shape.getBounds();
                    JScrollPane scrollPane = (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, htmlPane);
                    if (scrollPane != null) {
                        JScrollBar vBar = scrollPane.getVerticalScrollBar();
                        vBar.setValue(posRect.y);
                        // Optionally, force the horizontal scrollbar back to 0.
                        JScrollBar hBar = scrollPane.getHorizontalScrollBar();
                        if (hBar != null) {
                            hBar.setValue(0);
                        }
                    }
                }
            } catch (BadLocationException ex) {
                ex.printStackTrace();
            }
        });

        nextPageButton.addActionListener(e -> {
            // Get the visible rectangle of the editor pane.
            Rectangle viewRect = htmlPane.getVisibleRect();
            // Determine the bottom point (y-coordinate) of the visible area.
            int bottomY = viewRect.y + viewRect.height;
            // Use x = 0 to force left alignment.
            int pos = htmlPane.viewToModel2D(new Point2D.Double(0, bottomY));
            try {
                // Convert the model offset to view coordinates.
                Shape shape = htmlPane.modelToView2D(pos);
                if (shape != null) {
                    Rectangle posRect = shape.getBounds();
                    int newScrollY = posRect.y;
                    // If no progress is made, scroll down by one viewport height.
                    if (newScrollY <= viewRect.y) {
                        newScrollY = viewRect.y + viewRect.height;
                    }
                    JScrollPane scrollPane = (JScrollPane) SwingUtilities.getAncestorOfClass(JScrollPane.class, htmlPane);
                    if (scrollPane != null) {
                        JScrollBar vBar = scrollPane.getVerticalScrollBar();
                        vBar.setValue(newScrollY);
                        // Ensure horizontal remains at left edge.
                        JScrollBar hBar = scrollPane.getHorizontalScrollBar();
                        if (hBar != null) {
                            hBar.setValue(0);
                        }
                    }
                }
            } catch (BadLocationException ex) {
                ex.printStackTrace();
            }
        });





        // Export action now uses the updated Library API through the Books panel.
        exportButton.addActionListener(e -> {
            // Retrieve the HTML content from the read pane.
            String content = htmlPane.getText();
            
            // Retrieve the main frame (RoyalRip) from the ancestor hierarchy.
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Read.this);
            if (mainFrame == null) {
                JOptionPane.showMessageDialog(Read.this, "Unable to locate main frame.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            
            // Get the Books pane from the main frame.
            Books booksPanel = mainFrame.getBooksPanel();
            int[] selectedRows = booksPanel.getTable().getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Read.this, "No book selected in the Books pane.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            
            String suggestedName;
            if (selectedRows.length == 1) {
                // Single book selected: use "Author - Book name.html"
                int modelRow = booksPanel.getTable().convertRowIndexToModel(selectedRows[0]);
                Library.Book selectedBook = booksPanel.getLoadedBooks().get(modelRow);
                // Sanitize the strings by replacing illegal filename characters.
                String safeAuthor = selectedBook.author.replaceAll("[\\\\/:*?\"<>|]", "_");
                String safeBookName = selectedBook.name.replaceAll("[\\\\/:*?\"<>|]", "_");
                suggestedName = safeBookName + " - " + safeAuthor  + ".html";
            } else {
                // Multiple books: use "YYYY-MM-DD Multiple Books.html"
                LocalDate today = LocalDate.now();
                suggestedName = today.toString() + " Multiple Books.html";
            }
            
            // Export the content using the suggested file name.
            ExportHTML.exportHTML(content, suggestedName, Read.this);
        });

        buttonPanel.add(exportButton);
        buttonPanel.add(addBannedButton);
        buttonPanel.add(prevPageButton);
        buttonPanel.add(nextPageButton);
        add(buttonPanel, BorderLayout.NORTH);
        
        // Create the HTML pane.
        htmlPane = new JEditorPane();
        htmlPane.setContentType("text/html");
        htmlPane.setEditable(false);
        
        // Set the text size using CSS based on the Settings.
        int textSize = Settings.textSize;  // Assumes Settings.textSize is defined.
        String initialHtml = "<html><head><style>body { font-size: " + textSize + "px; }</style></head><body></body></html>";
        htmlPane.setText(initialHtml);
        // Ensure the caret is at the top.
        htmlPane.setCaretPosition(0);
        
        JScrollPane scrollPane = new JScrollPane(htmlPane);
        add(scrollPane, BorderLayout.CENTER);
    }
    
    /**
     * Sets the content of the HTML pane after processing banned phrases and extra spacing.
     */
    public void setContent(String html) {
    	Debug.debug();
        String processedHtml = processBannedPhrases(html);
        htmlPane.setText(processedHtml);
        htmlPane.setCaretPosition(0);
    }

    
    /**
     * Processes the given HTML by replacing banned phrases.
     * Banned phrases are loaded from "BannedPhrases.txt". Depending on Settings.hideBanned,
     * the phrases are either removed or highlighted in red.
     * If Settings.hideExtra is true, extra blank paragraphs and duplicate <br> tags are cleaned.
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
        if (Settings.hideExtra) {
            // 1) Remove truly empty <p>…</p>
            html = html.replaceAll("(?i)<p[^>]*>\\s*(?:&nbsp;\\s*)*</p>", "");

            // 2) Collapse runs of <br> into a single <br>
            html = html.replaceAll("(?i)(<br\\s*/?>\\s*){2,}", "<br>");

            // 3) Strip a lone <br> immediately after an opening <p>
            html = html.replaceAll("(?i)(<p[^>]*>)\\s*<br\\s*/?>", "$1");

            // 4) Strip a lone <br> immediately before a closing </p>
            html = html.replaceAll("(?i)<br\\s*/?>\\s*(</p>)", "$1");

            // 5) Remove spans that only wrap a single <br>
            html = html.replaceAll("(?i)<span[^>]*>\\s*<br\\s*/?>\\s*</span>", "");
        }


        return html;
    }
    
    public void setContentFromChapters(List<JSONObject> chapters) {
    	Debug.debug();
        // Group chapters by bookId (preserving insertion order)
        Map<Long, List<JSONObject>> chaptersByBook = new LinkedHashMap<>();
        // Maps to store each book's name and author.
        Map<Long, String> bookNames = new LinkedHashMap<>();
        Map<Long, String> bookAuthors = new LinkedHashMap<>();
        
        for (JSONObject chapter : chapters) {
            long bookId = chapter.has("bookId") ? chapter.getLong("bookId") : 0;
            String bookName = chapter.optString("bookName", "Unknown Book");
            // Now the "author" property should be set from loadChaptersFromBooks.
            String author = chapter.optString("author", "Unknown Author");
            bookNames.put(bookId, bookName);
            bookAuthors.put(bookId, author);
            if (!chaptersByBook.containsKey(bookId)) {
                chaptersByBook.put(bookId, new ArrayList<>());
            }
            chaptersByBook.get(bookId).add(chapter);
        }
        
        // Build the merged HTML with an <h1> header and author line for each book.
        StringBuilder fullHtml = new StringBuilder();
        fullHtml.append("<html><head><meta charset='UTF-8'></head><body>");
        int count = 0;
        int totalBooks = chaptersByBook.size();
        for (Map.Entry<Long, List<JSONObject>> entry : chaptersByBook.entrySet()) {
            long bookId = entry.getKey();
            fullHtml.append("<h1>").append(bookNames.get(bookId)).append("</h1>\n");
            fullHtml.append("<b>Author:</b> ").append(bookAuthors.get(bookId)).append("<br>\n");
            for (JSONObject chapter : entry.getValue()) {
                fullHtml.append(chapter.optString("html", ""));
            }
            count++;
            if (count < totalBooks) {
                fullHtml.append("<hr>");
            }
        }
        fullHtml.append("</body></html>");
        
        // Use setContent to process banned phrases and reset the caret.
        setContent(fullHtml.toString());
    }



}
