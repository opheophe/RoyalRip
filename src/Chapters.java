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
            // For each selected chapter (with progress), toggle the "ignored" status.
            forEachSelectedChapterWithProgress(chapter -> {
                 boolean current = chapter.optBoolean("ignored", false);
                 updateChapterAttribute(chapter, "ignored", !current);
            });
            Library.updateStatus(currentBookId);
            refreshTable();  // Refresh the chapters pane
            // Refresh the Books panel; this method preserves all selected books.
            ((RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this))
                    .getBooksPanel().refreshBooksPanel();
        });

        toggleReadButton.addActionListener(e -> {
            // For each selected chapter (with progress), toggle the "read" status.
            forEachSelectedChapterWithProgress(chapter -> {
                 boolean current = chapter.optBoolean("read", false);
                 updateChapterAttribute(chapter, "read", !current);
            });
            Library.updateStatus(currentBookId);
            refreshTable();
            ((RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this))
                    .getBooksPanel().refreshBooksPanel();
        });

        setLabelButton.addActionListener(e -> {
            String label = JOptionPane.showInputDialog(Chapters.this, "Enter label for selected chapters:");
            if (label == null) return; // User canceled
            forEachSelectedChapterWithProgress(chapter -> {
                 updateChapterAttribute(chapter, "label", label);
            });
            Library.updateStatus(currentBookId);
            refreshTable();
            ((RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this))
                    .getBooksPanel().refreshBooksPanel();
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
                // Get the author and book name from the book metadata.
                String author = bookObj.optString("author", "Unknown Author");
                String bookName = bookObj.optString("name", "Unknown Book");
                // Attach the author and bookName to each chapter if not already set.
                for (int i = 0; i < currentChapters.length(); i++) {
                    JSONObject chapter = currentChapters.getJSONObject(i);
                    if (!chapter.has("author")) {
                        chapter.put("author", author);
                    }
                    if (!chapter.has("bookName")) {
                        chapter.put("bookName", bookName);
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
        // For each selected chapter (with progress), clear the chapter content.
        forEachSelectedChapterWithProgress(chapter -> {
             updateChapterAttribute(chapter, "html", "");
        });
        Library.updateStatus(currentBookId);
        refreshTable();
        ((RoyalRip) SwingUtilities.getWindowAncestor(this))
                .getBooksPanel().refreshBooksPanel();
    }


    
 // This helper method iterates over the currently selected chapter rows,
 // collects their actual indices from the merged in-memory chapters list,
 // then removes each matching chapter from persistent storage and from currentChapters.
 private void deleteSelectedChaptersHelper() {
     List<Integer> indicesToDelete = new ArrayList<>();
     int[] selectedRows = table.getSelectedRows();
     // Assume displayedChapterIndices is your mapping from displayed row to actual chapter index.
     for (int viewRow : selectedRows) {
         int modelRow = table.convertRowIndexToModel(viewRow);
         if (modelRow < displayedChapterIndices.size() && currentChapters != null) {
             indicesToDelete.add(displayedChapterIndices.get(modelRow));
         }
     }
     // Remove from in-memory list in descending order so that indices don't shift.
     indicesToDelete.sort((a, b) -> b - a);
     for (int idx : indicesToDelete) {
         JSONObject chapter = currentChapters.getJSONObject(idx);
         long bookId = (currentBookId != -1)
                       ? currentBookId
                       : (chapter.has("bookId") ? chapter.getLong("bookId") : -1);
         if (bookId != -1) {
             JSONArray chaptersArray = Library.loadBookChapters(bookId);
             String chapterUrl = chapter.optString("url", "");
             // Remove matching chapters from the persistent array.
             for (int i = chaptersArray.length() - 1; i >= 0; i--) {
                 JSONObject ch = chaptersArray.getJSONObject(i);
                 if (ch.optString("url", "").equals(chapterUrl)) {
                     chaptersArray.remove(i);
                 }
             }
             Library.saveBookChapters(bookId, chaptersArray);
         }
         // Remove the chapter from the in-memory merged chapters list.
         currentChapters.remove(idx);
     }
 }

 // This public method is called by the RoyalRip menu to delete selected chapters.
 // It shows a confirmation dialog, then calls the helper and finally refreshes both the Chapters
 // and the Books panels using centralized refresh logic.
 public void deleteSelectedChapters() {
	    int confirm = JOptionPane.showConfirmDialog(this,
	            "Are you sure you want to delete the selected chapters?",
	            "Confirm Deletion", JOptionPane.YES_NO_OPTION);
	    if (confirm != JOptionPane.YES_OPTION) return;
	    
	    // Use the helper to delete the selected chapters.
	    deleteSelectedChaptersHelper();
	    
	    Library.updateStatus(currentBookId);
	    refreshTable();
	    ((RoyalRip) SwingUtilities.getWindowAncestor(this))
	            .getBooksPanel().refreshBooksPanel();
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
        // Check that exactly one chapter is selected.
        int[] selectedRows = table.getSelectedRows();
        if (selectedRows.length != 1) {
            JOptionPane.showMessageDialog(this, 
                "Please select exactly one chapter to edit.", 
                "Selection Error", 
                JOptionPane.WARNING_MESSAGE);
            return;
        }
        
        int modelRow = table.convertRowIndexToModel(selectedRows[0]);
        if (modelRow >= displayedChapterIndices.size()) {
            return;
        }
        int actualIndex = displayedChapterIndices.get(modelRow);
        JSONObject chapter = currentChapters.getJSONObject(actualIndex);

        // Determine a valid owner for the dialog.
        Window owner = SwingUtilities.getWindowAncestor(this);
        JDialog dialog;
        if (owner instanceof Frame) {
            dialog = new JDialog((Frame) owner, "Edit Chapter", true);
        } else if (owner instanceof Dialog) {
            dialog = new JDialog((Dialog) owner, "Edit Chapter", true);
        } else {
            dialog = new JDialog((Frame) null, "Edit Chapter", true);
        }
        
        dialog.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);

        int labelWidth = 100; // Fixed width for labels.
        
        // Helper to lock a label's width.
        java.util.function.Consumer<JLabel> fixLabelSize = label -> {
            Dimension fixedSize = new Dimension(labelWidth, label.getPreferredSize().height);
            label.setPreferredSize(fixedSize);
            label.setMinimumSize(fixedSize);
            label.setMaximumSize(fixedSize);
        };
        
        // Row 0: Title Label and Field.
        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0;
        gbc.fill = GridBagConstraints.NONE;
        gbc.anchor = GridBagConstraints.WEST;
        JLabel titleLabel = new JLabel("Title:");
        fixLabelSize.accept(titleLabel);
        dialog.add(titleLabel, gbc);
        
        gbc.gridx = 1;
        gbc.weightx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        JTextField titleField = new JTextField(chapter.optString("title", ""));
        dialog.add(titleField, gbc);
        
        // Row 1: URL Label and Field.
        gbc.gridx = 0;
        gbc.gridy++;
        gbc.weightx = 0;
        gbc.fill = GridBagConstraints.NONE;
        JLabel urlLabel = new JLabel("URL:");
        fixLabelSize.accept(urlLabel);
        dialog.add(urlLabel, gbc);
        
        gbc.gridx = 1;
        gbc.weightx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        JTextField urlField = new JTextField(chapter.optString("url", ""));
        dialog.add(urlField, gbc);
        
        // Row 2: HTML Content Label.
        gbc.gridx = 0;
        gbc.gridy++;
        gbc.weightx = 0;
        gbc.fill = GridBagConstraints.NONE;
        gbc.anchor = GridBagConstraints.NORTHWEST;
        JLabel htmlLabel = new JLabel("HTML Content:");
        fixLabelSize.accept(htmlLabel);
        dialog.add(htmlLabel, gbc);
        
        // Row 2: HTML Content TextArea inside a ScrollPane.
        gbc.gridx = 1;
        gbc.weightx = 1;
        gbc.weighty = 1; // Allow vertical expansion for the text area.
        gbc.fill = GridBagConstraints.BOTH;
        JTextArea htmlTextArea = new JTextArea(chapter.optString("html", ""), 16, 30);
        htmlTextArea.setLineWrap(true);
        htmlTextArea.setWrapStyleWord(true);
        JScrollPane scrollPane = new JScrollPane(htmlTextArea);
        dialog.add(scrollPane, gbc);
        
        // Reset weight for remaining rows.
        gbc.weighty = 0;
        gbc.fill = GridBagConstraints.NONE;
        gbc.anchor = GridBagConstraints.WEST;
        
        // Row 3: Read Checkbox.
        gbc.gridx = 0;
        gbc.gridy++;
        JLabel readLabel = new JLabel("Read:");
        fixLabelSize.accept(readLabel);
        dialog.add(readLabel, gbc);
        
        gbc.gridx = 1;
        gbc.weightx = 1;
        JCheckBox readCheckBox = new JCheckBox("", chapter.optBoolean("read", false));
        dialog.add(readCheckBox, gbc);
        
        // Row 4: Ignored Checkbox.
        gbc.gridx = 0;
        gbc.gridy++;
        JLabel ignoredLabel = new JLabel("Ignored:");
        fixLabelSize.accept(ignoredLabel);
        dialog.add(ignoredLabel, gbc);
        
        gbc.gridx = 1;
        JCheckBox ignoredCheckBox = new JCheckBox("", chapter.optBoolean("ignored", false));
        dialog.add(ignoredCheckBox, gbc);
        
        // Row 5: Button Panel with OK and Cancel.
        gbc.gridx = 0;
        gbc.gridy++;
        gbc.gridwidth = 2;
        gbc.anchor = GridBagConstraints.CENTER;
        JPanel buttonPanel = new JPanel();
        JButton okButton = new JButton("OK");
        JButton cancelButton = new JButton("Cancel");
        buttonPanel.add(okButton);
        buttonPanel.add(cancelButton);
        dialog.add(buttonPanel, gbc);
        
        okButton.addActionListener(e -> {
            // Update chapter with new values.
            chapter.put("title", titleField.getText());
            chapter.put("url", urlField.getText());
            chapter.put("html", htmlTextArea.getText());
            chapter.put("read", readCheckBox.isSelected());
            chapter.put("ignored", ignoredCheckBox.isSelected());
            
            // Persist changes and refresh panels.
            updateCurrentChaptersInLibrary();
            Library.updateStatus(currentBookId);
            refreshTable();
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(this);
            if (mainFrame != null) {
                mainFrame.getBooksPanel().refreshBooksPanel();
            }
            dialog.dispose();
        });
        
        cancelButton.addActionListener(e -> dialog.dispose());
        
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        dialog.setResizable(true);
        dialog.setVisible(true);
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
    /**
     * Iterates over each selected chapter and applies the provided action.
     * Displays a modal progress dialog showing "Chapter x of y" during iteration.
     *
     * @param chapterAction the action to perform on each selected chapter.
     */
    private void forEachSelectedChapterWithProgress(java.util.function.Consumer<JSONObject> chapterAction) {
        int[] selectedRows = table.getSelectedRows();
        if (selectedRows.length == 0) {
            JOptionPane.showMessageDialog(this, "Please select at least one chapter.",
                    "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        final int total = selectedRows.length;

        // Create a modal dialog with a label and progress bar.
        JDialog progressDialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Processing Chapters", Dialog.ModalityType.APPLICATION_MODAL);
        progressDialog.setLayout(new BorderLayout());
        JLabel progressLabel = new JLabel("Processing chapter 0 of " + total, SwingConstants.CENTER);
        JProgressBar progressBar = new JProgressBar(0, total);
        progressBar.setStringPainted(true);
        JPanel panel = new JPanel(new BorderLayout(5, 5));
        panel.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        panel.add(progressLabel, BorderLayout.NORTH);
        panel.add(progressBar, BorderLayout.CENTER);
        progressDialog.add(panel, BorderLayout.CENTER);
        progressDialog.setSize(new Dimension(300, 100));
        progressDialog.setLocationRelativeTo(this);

        // Use a SwingWorker to process the chapters in the background.
        SwingWorker<Void, Integer> worker = new SwingWorker<Void, Integer>() {
            @Override
            protected Void doInBackground() {
                // Loop through all selected rows.
                for (int i = 0; i < total; i++) {
                    int viewRow = selectedRows[i];
                    int modelRow = table.convertRowIndexToModel(viewRow);
                    if (modelRow < displayedChapterIndices.size() && currentChapters != null) {
                        int actualIndex = displayedChapterIndices.get(modelRow);
                        JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                        // Apply the provided action.
                        chapterAction.accept(chapter);
                    }
                    publish(i + 1); // update progress after processing each chapter
                    try {
                        // Optionally, add a slight delay so the user can see progress.
                        Thread.sleep(50);
                    } catch (InterruptedException ex) { /* ignore */ }
                }
                return null;
            }

            @Override
            protected void process(List<Integer> chunks) {
                // Get the latest progress value and update the progress UI.
                int progress = chunks.get(chunks.size() - 1);
                progressLabel.setText("Processing chapter " + progress + " of " + total);
                progressBar.setValue(progress);
            }

            @Override
            protected void done() {
                progressDialog.dispose();
            }
        };

        worker.execute();
        progressDialog.setVisible(true);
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

