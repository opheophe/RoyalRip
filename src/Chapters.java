import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.List;

public class Chapters extends JPanel {

    private JTable table;
    private DefaultTableModel tableModel;
    private String[] columnNames = {"Label", "Chapter", "Status", "Link"};
    
    // Holds the chapters for the currently selected book.
    private JSONArray currentChapters = null;
    private long currentBookId = 0;
    
    // Cache for chapter row background colors.
    private ArrayList<Color> chapterRowColors = new ArrayList<>();
    // Mapping from displayed row indices to actual indices in currentChapters.
    private ArrayList<Integer> displayedChapterIndices = new ArrayList<>();


    public Chapters() {
        setLayout(new BorderLayout());
        
        // Top panel with buttons.
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2));
        JButton toggleIgnoreButton = new JButton("Toggle Ignore");
        JButton toggleReadButton = new JButton("Toggle Read");
        JButton setLabelButton = new JButton("Set Label");
        JButton moveUpButton = new JButton("↑");
        JButton moveDownButton = new JButton("↓");
       
   
        
        toggleIgnoreButton.addActionListener(e -> {
            // (Optional) Preserve titles if needed
            java.util.Set<String> preservedTitles = new java.util.HashSet<>();
            int[] selectedRows = table.getSelectedRows();
            for (int viewRow : selectedRows) {
                int modelRow = table.convertRowIndexToModel(viewRow);
                if (modelRow < displayedChapterIndices.size()) {
                    org.json.JSONObject chapter = currentChapters.getJSONObject(displayedChapterIndices.get(modelRow));
                    preservedTitles.add(chapter.optString("title", ""));
                }
            }

            // Use the common iteration logic to toggle "ignored"
            forEachSelectedChapter(chapter -> toggleChapterFlagForChapter(chapter, "ignored"));

            Library.updateStatus(currentBookId);
            refreshTable(preservedTitles);
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
            mainFrame.getBooksPanel().refreshTable(currentBookId);
        });


        
        toggleReadButton.addActionListener(e -> {
            if (table.getSelectedRowCount() == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            
            // Use the common iteration logic to toggle "read"
            forEachSelectedChapter(chapter -> toggleChapterFlagForChapter(chapter, "read"));

            Library.updateStatus(currentBookId);
            refreshTable(true);
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
            mainFrame.getBooksPanel().refreshTable(currentBookId);
        });


        setLabelButton.addActionListener(e -> {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String label = JOptionPane.showInputDialog(Chapters.this, "Enter label for selected chapters:");
            if (label == null) return;

            // For each selected chapter, update the "label" attribute using the helper.
            forEachSelectedChapter(chapter -> updateChapterAttribute(chapter, "label", label));

            // Update overall library status and refresh the view.
            Library.updateStatus(currentBookId);
            refreshTable(true);
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
            mainFrame.getBooksPanel().refreshTable(currentBookId);
        });

        
     // --- Move Up Action ---
        moveUpButton.addActionListener(e -> {
            // Disable move operations in merged mode.
            if (currentBookId == -1) {
                JOptionPane.showMessageDialog(Chapters.this, "Move operation not available when multiple books are selected.", "Operation Not Allowed", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int selectedRow = table.getSelectedRow();
            if (selectedRow < 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select a chapter to move.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int displayedRow = table.convertRowIndexToModel(selectedRow);
            if (displayedRow == 0) return;
            int actualIndex = displayedChapterIndices.get(displayedRow);
            int aboveIndex = displayedChapterIndices.get(displayedRow - 1);
            JSONObject currentChapter = currentChapters.getJSONObject(actualIndex);
            JSONObject aboveChapter = currentChapters.getJSONObject(aboveIndex);
            currentChapters.put(actualIndex, aboveChapter);
            currentChapters.put(aboveIndex, currentChapter);
            updateCurrentChaptersInLibrary();
            Library.updateStatus(currentBookId);
            ArrayList<Integer> forced = new ArrayList<>();
            forced.add(aboveIndex);
            refreshTable(forced);
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
            mainFrame.getBooksPanel().refreshTable(currentBookId);
        });

        // --- Move Down Action ---
        moveDownButton.addActionListener(e -> {
            // Disable move operations in merged mode.
            if (currentBookId == -1) {
                JOptionPane.showMessageDialog(Chapters.this, "Move operation not available when multiple books are selected.", "Operation Not Allowed", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int selectedRow = table.getSelectedRow();
            if (selectedRow < 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select a chapter to move.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int displayedRow = table.convertRowIndexToModel(selectedRow);
            if (displayedRow >= displayedChapterIndices.size() - 1) return;
            int actualIndex = displayedChapterIndices.get(displayedRow);
            int belowIndex = displayedChapterIndices.get(displayedRow + 1);
            JSONObject currentChapter = currentChapters.getJSONObject(actualIndex);
            JSONObject belowChapter = currentChapters.getJSONObject(belowIndex);
            currentChapters.put(actualIndex, belowChapter);
            currentChapters.put(belowIndex, currentChapter);
            updateCurrentChaptersInLibrary();
            Library.updateStatus(currentBookId);
            ArrayList<Integer> forced = new ArrayList<>();
            forced.add(belowIndex);
            refreshTable(forced);
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
            mainFrame.getBooksPanel().refreshTable(currentBookId);
        });
        
        topPanel.add(toggleIgnoreButton);
        topPanel.add(toggleReadButton);
        topPanel.add(setLabelButton);
        topPanel.add(moveUpButton);
        topPanel.add(moveDownButton);
        add(topPanel, BorderLayout.NORTH);
        
        // --- Table Setup ---
        tableModel = new DefaultTableModel(columnNames, 0) {
            @Override 
            public boolean isCellEditable(int row, int column) { 
                return false; 
            }
        };
        table = new JTable(tableModel);
        table.setAutoCreateRowSorter(false);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);
        
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int viewRow = table.rowAtPoint(e.getPoint());
                int viewCol = table.columnAtPoint(e.getPoint());
                // Assuming the "Link" column is index 3.
                if (viewRow >= 0 && viewCol == 3) {
                    int modelRow = table.convertRowIndexToModel(viewRow);
                    if (modelRow < displayedChapterIndices.size() && currentChapters != null) {
                        int actualIndex = displayedChapterIndices.get(modelRow);
                        JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                        String chapterUrl = chapter.optString("url", "");
                        if (!chapterUrl.isEmpty()) {
                            try {
                                Desktop.getDesktop().browse(new URI(chapterUrl));
                            } catch (Exception ex) {
                                JOptionPane.showMessageDialog(Chapters.this,
                                    "Failed to open chapter link: " + ex.getMessage(),
                                    "Error", JOptionPane.ERROR_MESSAGE);
                            }
                        }
                    }
                }
            }
        });
        
        // --- Custom Cell Renderer ---
        table.getColumnModel().getColumn(0).setCellRenderer(new ChapterCellRenderer());
        table.getColumnModel().getColumn(1).setCellRenderer(new ChapterCellRenderer());
        table.getColumnModel().getColumn(2).setCellRenderer(new ChapterCellRenderer());
        table.getColumnModel().getColumn(3).setCellRenderer(new ChapterCellRenderer());
        
        // --- Load Column Settings ---
        Settings.loadChaptersTableSettings(table);
        table.getColumnModel().addColumnModelListener(new TableColumnModelListener() {
            public void columnMarginChanged(ChangeEvent e) { Settings.saveChaptersTableSettings(table); }
            public void columnAdded(TableColumnModelEvent e) {}
            public void columnRemoved(TableColumnModelEvent e) {}
            public void columnMoved(TableColumnModelEvent e) {}
            public void columnSelectionChanged(ListSelectionEvent e) {}
        });
        
        JScrollPane scrollPane = new JScrollPane(table);
        add(scrollPane, BorderLayout.CENTER);
        
	     // Automatic Read Pane Update:
	     // Whenever the chapter selection changes, update the Read pane with merged content.
	     table.getSelectionModel().addListSelectionListener(e -> {
	         if (!e.getValueIsAdjusting()) {
	             int[] selectedRows = table.getSelectedRows();
	             List<JSONObject> selectedChapters = new ArrayList<>();
	             for (int viewRow : selectedRows) {
	                 int modelRow = table.convertRowIndexToModel(viewRow);
	                 if (modelRow < displayedChapterIndices.size()) {
	                     selectedChapters.add(currentChapters.getJSONObject(displayedChapterIndices.get(modelRow)));
	                 }
	             }
	             RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
	             // Always use the merged view so the book title shows even for a single chapter.
	             if (!selectedChapters.isEmpty()) {
	                 mainFrame.getReadPanel().setContentFromChapters(selectedChapters);
	             } else {
	                 mainFrame.getReadPanel().setContent("");
	             }
	         }
	     });
    }
    
    /**
     * Overloaded refreshTable that forces selection of chapters with the given set of titles.
     * This is used for toggleIgnore actions.
     * @param preservedTitles The set of chapter titles that should remain selected.
     */
    public void refreshTable(Set<String> preservedTitles) {
        SwingUtilities.invokeLater(() -> {
            tableModel.setRowCount(0);
            chapterRowColors.clear();
            displayedChapterIndices.clear();
            for (int i = 0; i < currentChapters.length(); i++) {
                JSONObject chapter = currentChapters.getJSONObject(i);
                String title = chapter.optString("title", "");
                if (chapter.optBoolean("ignored", false) && Settings.hideIgnoredChapters && !preservedTitles.contains(title)) {
                    continue;
                }
                displayedChapterIndices.add(i);
                String label = chapter.optString("label", "");
                String status = "<html>";
                if (!chapter.optString("html", "").trim().isEmpty()) {
                    status += "<span style='color: green;'>✔</span>";
                }
                if (chapter.optBoolean("read", false)) {
                    status += "<span style='color: blue;'>📖</span>";
                }
                if (chapter.optBoolean("ignored", false)) {
                    status += "<span style='color: black;'>👁</span>";
                }
                if (chapterContainsBanned(chapter)) {
                    status += "<span style='color: red;'>🚫</span>";
                }
                status += "</html>";
                tableModel.addRow(new Object[]{label, title, status, "🔗"});
                
                Color rowColor;
                if (chapter.optBoolean("ignored", false)) {
                    rowColor = Color.decode("#d9d9d9");
                } else if (chapter.optBoolean("read", false)) {
                    rowColor = Color.decode("#d9ead3");
                } else {
                    rowColor = Color.WHITE;
                }
                chapterRowColors.add(rowColor);
            }
            tableModel.fireTableDataChanged();
            table.clearSelection();
            for (int dispRow = 0; dispRow < displayedChapterIndices.size(); dispRow++) {
                int actualIndex = displayedChapterIndices.get(dispRow);
                JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                String title = chapter.optString("title", "");
                if (preservedTitles.contains(title)) {
                    table.getSelectionModel().addSelectionInterval(dispRow, dispRow);
                }
            }
        });
    }
    
    /**
     * Refreshes the chapters table.
     * If preserveSelection is true, the currently selected chapters (by actual index) are preserved.
     * Otherwise, selection is cleared.
     */
    public void refreshTable(boolean preserveSelection) {
        if (preserveSelection) {
            int[] sel = table.getSelectedRows();
            ArrayList<Integer> forced = new ArrayList<>();
            for (int viewRow : sel) {
                int modelRow = table.convertRowIndexToModel(viewRow);
                if (modelRow < displayedChapterIndices.size()) {
                    forced.add(displayedChapterIndices.get(modelRow));
                }
            }
            refreshTable(forced);
        } else {
            refreshTable(new ArrayList<Integer>());
        }
    }
    
    /**
     * Overloaded refreshTable that forces selection of chapters with the given actual indices.
     * @param forcedSelection A list of actual chapter indices to force as selected.
     */
    public void refreshTable(ArrayList<Integer> forcedSelection) {
        SwingUtilities.invokeLater(() -> {
            tableModel.setRowCount(0);
            chapterRowColors.clear();
            displayedChapterIndices.clear();
            for (int i = 0; i < currentChapters.length(); i++) {
                JSONObject chapter = currentChapters.getJSONObject(i);
                if (chapter.optBoolean("ignored", false) && Settings.hideIgnoredChapters && !forcedSelection.contains(i)) {
                    continue;
                }
                displayedChapterIndices.add(i);
                String label = chapter.optString("label", "");
                String title = chapter.optString("title", "");
                String status = "<html>";
                if (!chapter.optString("html", "").trim().isEmpty()) {
                    status += "<span style='color: green;'>✔</span>";
                }
                if (chapter.optBoolean("read", false)) {
                    status += "<span style='color: blue;'>📖</span>";
                }
                if (chapter.optBoolean("ignored", false)) {
                    status += "<span style='color: black;'>👁</span>";
                }
                if (chapterContainsBanned(chapter)) {
                    status += "<span style='color: red;'>🚫</span>";
                }
                status += "</html>";
                tableModel.addRow(new Object[]{label, title, status, "🔗"});
                
                Color rowColor;
                if (chapter.optBoolean("ignored", false)) {
                    rowColor = Color.decode("#d9d9d9");
                } else if (chapter.optBoolean("read", false)) {
                    rowColor = Color.decode("#d9ead3");
                } else {
                    rowColor = Color.WHITE;
                }
                chapterRowColors.add(rowColor);
            }
            tableModel.fireTableDataChanged();
            if (forcedSelection != null && !forcedSelection.isEmpty()) {
                table.clearSelection();
                for (int dispRow = 0; dispRow < displayedChapterIndices.size(); dispRow++) {
                    int actualIndex = displayedChapterIndices.get(dispRow);
                    if (forcedSelection.contains(actualIndex)) {
                        table.getSelectionModel().addSelectionInterval(dispRow, dispRow);
                    }
                }
            } else {
                table.clearSelection();
            }
        });
    }
    
    // Convenience: by default, preserve selection.
    public void refreshTable() {
        refreshTable(true);
    }
    
    // Checks if the chapter's HTML contains any banned phrase.
    private boolean chapterContainsBanned(JSONObject chapter) {
        String html = chapter.optString("html", "");
        if (html.isEmpty()) return false;
        ArrayList<String> banned = new ArrayList<>();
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
        for (String phrase : banned) {
            if (!phrase.isEmpty() && html.toLowerCase().contains(phrase.toLowerCase())) {
                return true;
            }
        }
        return false;
    }
    
    // Custom cell renderer for chapters.
    private class ChapterCellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                        boolean isSelected, boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            int modelRow = table.convertRowIndexToModel(row);
            if (chapterRowColors != null && modelRow < chapterRowColors.size()) {
                Color bgColor = chapterRowColors.get(modelRow);
                c.setBackground(isSelected ? table.getSelectionBackground() : bgColor);
                c.setForeground(Color.BLACK);
            } else {
                c.setBackground(Color.WHITE);
                c.setForeground(Color.BLACK);
            }
            if (column == 2 || column == 3) {
                setHorizontalAlignment(JLabel.CENTER);
            } else {
                setHorizontalAlignment(JLabel.LEFT);
            }
            return c;
        }
    }
    
    // Updates current chapters in the library.
    private void updateCurrentChaptersInLibrary() {
        Library.saveBookChapters(currentBookId, currentChapters);
    }
    
    // Public method: setBook - load chapters for a given book ID.
    public void setBook(long bookId) {
        setBook(bookId, true);
    }

    // Overloaded setBook with option to preserve selection.
    public void setBook(long bookId, boolean preserveSelection) {
        if (currentBookId == bookId && currentChapters != null) {
            refreshTable(preserveSelection);
            return;
        }
        this.currentBookId = bookId;
        JSONObject bookObj = Library.getBookData(bookId);
        if (bookObj != null) {
            currentChapters = bookObj.optJSONArray("chapters");
            if (currentChapters == null) {
                currentChapters = new JSONArray();
            } else {
                // Get the author from the book metadata.
                String author = bookObj.optString("author", "Unknown Author");
                // Attach the author to each chapter if not already set.
                for (int i = 0; i < currentChapters.length(); i++) {
                    JSONObject chapter = currentChapters.getJSONObject(i);
                    if (!chapter.has("author")) {
                        chapter.put("author", author);
                    }
                }
            }
        } else {
            currentChapters = new JSONArray();
        }
        refreshTable(preserveSelection);
    }
    
    // Public method: clearBook - clears the current chapters.
    public void clearBook() {
        currentBookId = 0;
        currentChapters = new JSONArray();
        refreshTable(true);
    }
    
    // Public method: getSelectedChapters.
    public JSONArray getSelectedChapters() {
        JSONArray selected = new JSONArray();
        int[] selectedRows = table.getSelectedRows();
        for (int viewRow : selectedRows) {
            int displayedRow = table.convertRowIndexToModel(viewRow);
            if (displayedRow < displayedChapterIndices.size() && currentChapters != null) {
                int actualIndex = displayedChapterIndices.get(displayedRow);
                selected.put(currentChapters.getJSONObject(actualIndex));
            }
        }
        return selected;
    }
    
    // Public method: getTable.
    public JTable getTable() {
        return table;
    }
    
    public void purgeSelectedChapters() {
        // Use the iteration helper to purge each selected chapter.
        forEachSelectedChapter(chapter -> purgeChapter(chapter));
        
        Library.updateStatus(currentBookId);
        refreshTable(true);
        RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(this);
        mainFrame.getBooksPanel().refreshTable(currentBookId);
    }

    
    public void deleteSelectedChapters() {
        int confirmation = JOptionPane.showConfirmDialog(
                this,
                "Are you sure you want to delete the selected chapters?",
                "Confirm Deletion",
                JOptionPane.YES_NO_OPTION);
        if (confirmation != JOptionPane.YES_OPTION) {
            return;
        }

        // Create a mapping from bookId to list of chapter URLs to delete.
        java.util.Map<Long, java.util.List<String>> deleteUrlsByBook = new java.util.HashMap<>();

        // Also gather the indices of the selected chapters in the merged in-memory list.
        java.util.List<Integer> indicesToDeleteMerged = new java.util.ArrayList<>();

        int[] selectedRows = table.getSelectedRows();
        for (int viewRow : selectedRows) {
            int modelRow = table.convertRowIndexToModel(viewRow);
            if (modelRow < displayedChapterIndices.size() && currentChapters != null) {
                int actualIndex = displayedChapterIndices.get(modelRow);
                JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                String url = chapter.optString("url", "");
                // Determine the bookId for this chapter.
                long bookId = (currentBookId != -1) ? currentBookId
                          : (chapter.has("bookId") ? chapter.getLong("bookId") : -1);
                if (bookId == -1) continue; // Skip if no valid book id.

                // Group the chapter URLs by book id.
                deleteUrlsByBook.computeIfAbsent(bookId, k -> new java.util.ArrayList<>()).add(url);
                indicesToDeleteMerged.add(actualIndex);
            }
        }

        // Update the persistent JSON for each book.
        for (java.util.Map.Entry<Long, java.util.List<String>> entry : deleteUrlsByBook.entrySet()) {
            long bookId = entry.getKey();
            java.util.List<String> urlsToDelete = entry.getValue();
            JSONArray chaptersArray = Library.loadBookChapters(bookId);
            JSONArray updatedChapters = new JSONArray();
            for (int i = 0; i < chaptersArray.length(); i++) {
                JSONObject ch = chaptersArray.getJSONObject(i);
                // Keep chapters whose URL is not in the delete list.
                if (!urlsToDelete.contains(ch.optString("url", ""))) {
                    updatedChapters.put(ch);
                }
            }
            Library.saveBookChapters(bookId, updatedChapters);
        }

        // Remove the deleted chapters from the in-memory merged array.
        // Removing from a list requires that we delete in descending order.
        java.util.Collections.sort(indicesToDeleteMerged, (a, b) -> b - a);
        for (int index : indicesToDeleteMerged) {
            currentChapters.remove(index);
        }

        // Update the library's status and refresh the UI.
        Library.updateStatus(currentBookId);
        refreshTable(true);
        RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(this);
        mainFrame.getBooksPanel().refreshTable(currentBookId);
    }


    
    public void viewRawChapter() {
        int[] selectedRows = table.getSelectedRows();
        if (selectedRows.length != 1) {
            JOptionPane.showMessageDialog(this,
                    "Please select exactly one chapter to view raw.",
                    "Multiple Selection Error",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }
        int modelRow = table.convertRowIndexToModel(selectedRows[0]);
        if (modelRow < displayedChapterIndices.size() && currentChapters != null) {
            int actualIndex = displayedChapterIndices.get(modelRow);
            JSONObject chapter = currentChapters.getJSONObject(actualIndex);
            String rawHtml = chapter.optString("html", "No content available.");
            
            // Show the raw HTML in a scrollable text area.
            JTextArea textArea = new JTextArea(rawHtml);
            textArea.setEditable(false);
            JScrollPane scrollPane = new JScrollPane(textArea);
            scrollPane.setPreferredSize(new Dimension(500, 400));
            
            JOptionPane.showMessageDialog(this, scrollPane, "Raw Chapter Content", JOptionPane.INFORMATION_MESSAGE);
        }
    }

    
    public void editSelectedChapter() {
        int[] selectedRows = table.getSelectedRows();
        if (selectedRows.length != 1) {
            JOptionPane.showMessageDialog(this,
                    "Please select exactly one chapter to edit.",
                    "Multiple Selection Error",
                    JOptionPane.ERROR_MESSAGE);
            return;
        }
        int modelRow = table.convertRowIndexToModel(selectedRows[0]);
        if (modelRow < displayedChapterIndices.size() && currentChapters != null) {
            int actualIndex = displayedChapterIndices.get(modelRow);
            JSONObject chapter = currentChapters.getJSONObject(actualIndex);
            String currentHtml = chapter.optString("html", "");
            
            // Create a multi-line text area with a scroll pane.
            JTextArea textArea = new JTextArea(currentHtml, 20, 60); // 20 rows, 60 columns
            textArea.setLineWrap(true);
            textArea.setWrapStyleWord(true);
            JScrollPane scrollPane = new JScrollPane(textArea);
            
            // Use a confirm dialog to show the editable text area.
            int result = JOptionPane.showConfirmDialog(this, scrollPane, "Edit Chapter HTML", 
                                                        JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (result == JOptionPane.OK_OPTION) {
                String newHtml = textArea.getText();
                chapter.put("html", newHtml);
                
                // Update persistent storage for this chapter.
                long bookId = (currentBookId != -1) ? currentBookId 
                            : (chapter.has("bookId") ? chapter.getLong("bookId") : -1);
                if (bookId != -1) {
                    JSONArray chaptersArray = Library.loadBookChapters(bookId);
                    String chapterUrl = chapter.optString("url", "");
                    for (int i = 0; i < chaptersArray.length(); i++) {
                        JSONObject ch = chaptersArray.getJSONObject(i);
                        if (ch.optString("url", "").equals(chapterUrl)) {
                            ch.put("html", newHtml);
                        }
                    }
                    Library.saveBookChapters(bookId, chaptersArray);
                }
                
                // Update the status and refresh the UI.
                Library.updateStatus(currentBookId);
                refreshTable(true);
                RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(this);
                mainFrame.getBooksPanel().refreshTable(currentBookId);
            }
        }
    }


 // In Chapters.java – call this when multiple books are selected.
    public void loadChaptersFromBooks(List<Library.Book> books) {
        if (books.size() == 1) {
            // Only one book is selected – load its chapters normally.
            setBook(books.get(0).id);
            return;
        }
        JSONArray mergedChapters = new JSONArray();
        for (Library.Book book : books) {
            JSONArray chapters = Library.loadBookChapters(book.id);
            for (int i = 0; i < chapters.length(); i++) {
                JSONObject chapter = chapters.getJSONObject(i);
                // Attach the book id, name, and author to each chapter.
                chapter.put("bookId", book.id);
                chapter.put("bookName", book.name);
                chapter.put("author", book.author);
                mergedChapters.put(chapter);
            }
        }
        this.currentChapters = mergedChapters;
        this.currentBookId = -1; // Indicates merged mode.
        refreshTable(true);
    }
    private void forEachSelectedChapter(java.util.function.Consumer<JSONObject> chapterAction) {
        int[] selectedRows = table.getSelectedRows();
        if (selectedRows.length == 0) {
            JOptionPane.showMessageDialog(this, "Please select at least one chapter.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        for (int viewRow : selectedRows) {
            int modelRow = table.convertRowIndexToModel(viewRow);
            if (modelRow < displayedChapterIndices.size() && currentChapters != null) {
                int actualIndex = displayedChapterIndices.get(modelRow);
                JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                chapterAction.accept(chapter);
            }
        }
    }


    private void toggleChapterFlagForChapter(org.json.JSONObject chapter, String flagName) {
        // Toggle the flag value
        boolean currentValue = chapter.optBoolean(flagName, false);
        boolean newValue = !currentValue;
        chapter.put(flagName, newValue);
        
        // Update persistent storage
        long bookId = (currentBookId != -1)
                        ? currentBookId 
                        : (chapter.has("bookId") ? chapter.getLong("bookId") : -1);
        if (bookId != -1) {
            org.json.JSONArray chaptersArray = Library.loadBookChapters(bookId);
            String chapterUrl = chapter.optString("url", "");
            for (int i = 0; i < chaptersArray.length(); i++) {
                org.json.JSONObject ch = chaptersArray.getJSONObject(i);
                if (ch.optString("url", "").equals(chapterUrl)) {
                    ch.put(flagName, newValue);
                }
            }
            Library.saveBookChapters(bookId, chaptersArray);
        }
    }
    /**
     * Updates the specified attribute for the given chapter and persists the change.
     *
     * @param chapter       The chapter JSONObject to update.
     * @param attributeName The name of the attribute (e.g., "label").
     * @param value         The new value for the attribute.
     */
    private void updateChapterAttribute(JSONObject chapter, String attributeName, Object value) {
        // Update the attribute in the in-memory chapter.
        chapter.put(attributeName, value);
        
        // Determine the book ID associated with this chapter.
        long bookId = (currentBookId != -1) ? currentBookId 
                    : (chapter.has("bookId") ? chapter.getLong("bookId") : -1);
        
        if (bookId != -1) {
            // Load the entire chapters array for the book.
            JSONArray chaptersArray = Library.loadBookChapters(bookId);
            String chapterUrl = chapter.optString("url", "");
            
            // Update the attribute for the matching chapter in the persistent array.
            for (int i = 0; i < chaptersArray.length(); i++) {
                JSONObject ch = chaptersArray.getJSONObject(i);
                if (ch.optString("url", "").equals(chapterUrl)) {
                    ch.put(attributeName, value);
                }
            }
            // Save the updated chapters back to storage.
            Library.saveBookChapters(bookId, chaptersArray);
        }
    }

    /**
     * Helper to purge a chapter – clears the "html" field for the chapter
     * and updates the persistent storage.
     *
     * @param chapter The chapter JSONObject to purge.
     */
    private void purgeChapter(JSONObject chapter) {
        // Clear the chapter content.
        chapter.put("html", "");
        
        // Update the corresponding entry in the persistent storage.
        long bookId = (currentBookId != -1) 
                      ? currentBookId 
                      : (chapter.has("bookId") ? chapter.getLong("bookId") : -1);
        if (bookId != -1) {
            JSONArray chaptersArray = Library.loadBookChapters(bookId);
            String chapterUrl = chapter.optString("url", "");
            for (int i = 0; i < chaptersArray.length(); i++) {
                JSONObject ch = chaptersArray.getJSONObject(i);
                if (ch.optString("url", "").equals(chapterUrl)) {
                    ch.put("html", "");
                }
            }
            Library.saveBookChapters(bookId, chaptersArray);
        }
    }


}

