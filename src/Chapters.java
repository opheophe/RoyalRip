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
        JButton fetchButton = new JButton("Fetch");
        JButton toggleIgnoreButton = new JButton("Toggle Ignore");
        JButton toggleReadButton = new JButton("Toggle Read");
        JButton setLabelButton = new JButton("Set Label");
        JButton moveUpButton = new JButton("↑");
        JButton moveDownButton = new JButton("↓");
        
        // Action listener for Fetch button.
        fetchButton.addActionListener(e -> {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter to fetch.",
                        "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            final JDialog progressDialog = new JDialog(SwingUtilities.getWindowAncestor(Chapters.this), 
                    "Fetching Chapters", Dialog.ModalityType.APPLICATION_MODAL);
            progressDialog.setLayout(new BorderLayout(10, 10));
            JLabel progressLabel = new JLabel("Fetching chapters: 0 of " + selectedRows.length);
            JProgressBar progressBar = new JProgressBar(0, selectedRows.length);
            progressBar.setStringPainted(true);
            JPanel progressPanel = new JPanel(new BorderLayout(5, 5));
            progressPanel.add(progressLabel, BorderLayout.NORTH);
            progressPanel.add(progressBar, BorderLayout.CENTER);
            progressDialog.add(progressPanel, BorderLayout.CENTER);
            progressDialog.setPreferredSize(new Dimension(300, 150));
            progressDialog.pack();
            progressDialog.setLocationRelativeTo(Chapters.this);
            
            SwingWorker<Void, Integer> worker = new SwingWorker<Void, Integer>() {
                protected Void doInBackground() throws Exception {
                    int count = 0;
                    for (int viewRow : selectedRows) {
                        int displayedRow = table.convertRowIndexToModel(viewRow);
                        if (displayedRow < displayedChapterIndices.size()) {
                            int actualIndex = displayedChapterIndices.get(displayedRow);
                            if (currentChapters != null && actualIndex < currentChapters.length()) {
                                JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                                String chapterUrl = chapter.optString("url", "");
                                if (!chapterUrl.isEmpty() && chapter.optString("html", "").trim().isEmpty()) {
                                    LibraryFetcher.fetchChapterContent(currentBookId, chapterUrl);
                                }
                            }
                        }
                        count++;
                        publish(count);
                        Thread.sleep(Settings.fetchDelay);
                    }
                    return null;
                }
                protected void process(java.util.List<Integer> chunks) {
                    int latest = chunks.get(chunks.size() - 1);
                    progressBar.setValue(latest);
                    progressLabel.setText("Fetching chapters: " + latest + " of " + selectedRows.length);
                }
                protected void done() {
                    progressDialog.dispose();
                    Library.updateStatus(currentBookId);
                    setBook(currentBookId);
                    RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
                    mainFrame.getBooksPanel().refreshTable();
                    
                    // Lookup the current book and trigger the banned phrases check.
                    Library.Book currentBook = null;
                    for (Library.Book b : mainFrame.getBooksPanel().getLoadedBooks()) {
                        if (b.id == currentBookId) {
                            currentBook = b;
                            break;
                        }
                    }
                    if (currentBook != null) {
                        mainFrame.getBooksPanel().checkBookBannedPhrases(currentBook);
                    }
                }
            };
            worker.execute();
            progressDialog.setVisible(true);
        });

        
        toggleIgnoreButton.addActionListener(e -> {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            for (int viewRow : selectedRows) {
                int displayedRow = table.convertRowIndexToModel(viewRow);
                if (displayedRow < displayedChapterIndices.size()) {
                    int actualIndex = displayedChapterIndices.get(displayedRow);
                    if (currentChapters != null && actualIndex < currentChapters.length()) {
                        JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                        boolean ignored = chapter.optBoolean("ignored", false);
                        chapter.put("ignored", !ignored);
                    }
                }
            }
            updateCurrentChaptersInLibrary();
            Library.updateStatus(currentBookId);
            refreshTable();
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
            mainFrame.getBooksPanel().refreshTable();
            
            // Explicitly call the banned phrases check after toggling ignore.
            Library.Book currentBook = null;
            for (Library.Book book : mainFrame.getBooksPanel().getLoadedBooks()) {
                if (book.id == currentBookId) {
                    currentBook = book;
                    break;
                }
            }
            if (currentBook != null) {
                mainFrame.getBooksPanel().checkBookBannedPhrases(currentBook);
            }
        });

        
        // Toggle Read button.
        toggleReadButton.addActionListener(e -> {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            for (int viewRow : selectedRows) {
                int displayedRow = table.convertRowIndexToModel(viewRow);
                if (displayedRow < displayedChapterIndices.size()) {
                    int actualIndex = displayedChapterIndices.get(displayedRow);
                    if (currentChapters != null && actualIndex < currentChapters.length()) {
                        JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                        boolean read = chapter.optBoolean("read", false);
                        chapter.put("read", !read);
                    }
                }
            }
            updateCurrentChaptersInLibrary();
            Library.updateStatus(currentBookId);
            refreshTable();
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
            mainFrame.getBooksPanel().refreshTable();
        });
        
        // Set Label button.
        setLabelButton.addActionListener(e -> {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String label = JOptionPane.showInputDialog(Chapters.this, "Enter label for selected chapters:");
            if (label == null) return;
            for (int viewRow : selectedRows) {
                int displayedRow = table.convertRowIndexToModel(viewRow);
                if (displayedRow < displayedChapterIndices.size()) {
                    int actualIndex = displayedChapterIndices.get(displayedRow);
                    if (currentChapters != null && actualIndex < currentChapters.length()) {
                        JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                        chapter.put("label", label);
                    }
                }
            }
            updateCurrentChaptersInLibrary();
            Library.updateStatus(currentBookId);
            refreshTable();
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
            mainFrame.getBooksPanel().refreshTable();
        });
        
        // Move Up button.
        moveUpButton.addActionListener(e -> {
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
            // Swap the two chapters in the full array.
            currentChapters.put(actualIndex, aboveChapter);
            currentChapters.put(aboveIndex, currentChapter);
            updateCurrentChaptersInLibrary();
            Library.updateStatus(currentBookId);
            refreshTable();
            // Set selection to the new position.
            table.setRowSelectionInterval(displayedRow - 1, displayedRow - 1);
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
            mainFrame.getBooksPanel().refreshTable();
        });
        
        // Move Down button.
        moveDownButton.addActionListener(e -> {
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
            // Swap the two chapters in the full array.
            currentChapters.put(actualIndex, belowChapter);
            currentChapters.put(belowIndex, currentChapter);
            updateCurrentChaptersInLibrary();
            Library.updateStatus(currentBookId);
            refreshTable();
            // Set selection to the new position.
            table.setRowSelectionInterval(displayedRow + 1, displayedRow + 1);
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
            mainFrame.getBooksPanel().refreshTable();
        });
        
        topPanel.add(fetchButton);
        topPanel.add(toggleIgnoreButton);
        topPanel.add(toggleReadButton);
        topPanel.add(setLabelButton);
        topPanel.add(moveUpButton);
        topPanel.add(moveDownButton);
        add(topPanel, BorderLayout.NORTH);
        
        // Create table model and table.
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
                // Assuming the "Link" column is column index 3
                if (viewRow >= 0 && viewCol == 3) {
                    int modelRow = table.convertRowIndexToModel(viewRow);
                    // Use the mapping from displayed rows to the actual chapter indices
                    if (modelRow < displayedChapterIndices.size()) {
                        int actualIndex = displayedChapterIndices.get(modelRow);
                        if (currentChapters != null && actualIndex < currentChapters.length()) {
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
            }
        });
        // Apply custom cell renderer.
        ChapterCellRenderer cellRenderer = new ChapterCellRenderer();
        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(cellRenderer);
        }
        
        // Load saved column widths.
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
    }
    
    // Refresh table: rebuilds model rows and precomputes row colors and mapping.
    public void refreshTable() {
        if (currentChapters != null) {
            tableModel.setRowCount(0);
            chapterRowColors.clear();
            displayedChapterIndices.clear();  // clear mapping before rebuilding
            for (int i = 0; i < currentChapters.length(); i++) {
                JSONObject chapter = currentChapters.getJSONObject(i);
                // Skip chapters marked as ignored if that setting is active.
                if (chapter.optBoolean("ignored", false) && Settings.hideIgnoredChapters) {
                    continue;
                }
                // Save mapping from displayed row to actual chapter index.
                displayedChapterIndices.add(i);
                
                String label = chapter.optString("label", "");
                String title = chapter.optString("title", "");
                String status = "<html>";  // Start the HTML string
                if (!chapter.optString("html", "").trim().isEmpty()) {
                    status += "<span style='color: green;'>✔</span>";
                }
                if (chapter.optBoolean("read", false)) {
                    status += "<span style='color: blue;'>📖</span>"; // Example: blue for "read"
                }
                if (chapter.optBoolean("ignored", false)) {
                    status += "<span style='color: black;'>👁</span>"; // Example: gray for "ignored"
                }
                if (chapterContainsBanned(chapter)) {
                    status += "<span style='color: red;'>🚫</span>";
                }
                status += "</html>"; // End the HTML string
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
        }        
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
    
    // Custom cell renderer for chapters that uses cached row colors.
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
    
    // Updates current chapters in the library (saves the chapters to the separate file).
    private void updateCurrentChaptersInLibrary() {
        Library.saveBookChapters(currentBookId, currentChapters);
    }
    
    // Public method: setBook - load chapters for a given book ID.
    public void setBook(long bookId) {
        this.currentBookId = bookId;
        JSONObject bookObj = Library.getBookData(bookId);
        if (bookObj != null) {
            currentChapters = bookObj.optJSONArray("chapters");
            if (currentChapters == null) {
                currentChapters = new JSONArray();
            }
        } else {
            currentChapters = new JSONArray();
        }
        refreshTable();
    }
    
    // Public method: clearBook - clears the current chapters.
    public void clearBook() {
        currentBookId = 0;
        currentChapters = new JSONArray();
        refreshTable();
    }
    
    // Public method: getSelectedChapters.
    public JSONArray getSelectedChapters() {
        JSONArray selected = new JSONArray();
        int[] selectedRows = table.getSelectedRows();
        for (int viewRow : selectedRows) {
            int displayedRow = table.convertRowIndexToModel(viewRow);
            if (displayedRow < displayedChapterIndices.size()) {
                int actualIndex = displayedChapterIndices.get(displayedRow);
                if (currentChapters != null && actualIndex < currentChapters.length()) {
                    selected.put(currentChapters.getJSONObject(actualIndex));
                }
            }
        }
        return selected;
    }
    
    // Public method: getTable.
    public JTable getTable() {
        return table;
    }
    
    // Purge: Clears the HTML content of selected chapters.
    public void purgeSelectedChapters() {
        int[] selectedRows = table.getSelectedRows();
        if (selectedRows.length == 0) {
            JOptionPane.showMessageDialog(this, "Please select at least one chapter to purge.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        for (int viewRow : selectedRows) {
            int displayedRow = table.convertRowIndexToModel(viewRow);
            if (displayedRow < displayedChapterIndices.size()) {
                int actualIndex = displayedChapterIndices.get(displayedRow);
                if (currentChapters != null && actualIndex < currentChapters.length()) {
                    JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                    chapter.put("html", "");
                }
            }
        }
        updateCurrentChaptersInLibrary();
        Library.updateStatus(currentBookId);
        refreshTable();
        RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
        mainFrame.getBooksPanel().refreshTable();
    }
    
    // Delete: Removes the selected chapters.
    public void deleteSelectedChapters() {
        int[] selectedRows = table.getSelectedRows();
        if (selectedRows.length == 0) {
            JOptionPane.showMessageDialog(this, "Please select at least one chapter to delete.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        
        // Confirm deletion with the user.
        int confirm = JOptionPane.showConfirmDialog(this, "Are you sure you want to delete the selected chapters?", "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        
        // Delete the chapters in reverse order to avoid index shifting issues.
        for (int i = selectedRows.length - 1; i >= 0; i--) {
            int viewRow = selectedRows[i];
            int modelRow = table.convertRowIndexToModel(viewRow);
            if (modelRow < displayedChapterIndices.size()) {
                int actualIndex = displayedChapterIndices.get(modelRow);
                currentChapters.remove(actualIndex);
            }
        }
        
        // Save the updated chapters array for the current book.
        Library.saveBookChapters(currentBookId, currentChapters);
        
        // Update the library status (this recalculates chapterCount and other flags).
        Library.updateStatus(currentBookId);
        
        // Refresh the chapters table.
        refreshTable();
        
        // Get the main frame (RoyalRip) to refresh the Books pane.
        RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(this);
        if (mainFrame != null) {
            mainFrame.getBooksPanel().refreshTable();
            
            // Find the current book from the Books pane using the currentBookId.
            Library.Book currentBook = null;
            for (Library.Book book : mainFrame.getBooksPanel().getLoadedBooks()) {
                if (book.id == currentBookId) {
                    currentBook = book;
                    break;
                }
            }
            
            // Trigger the banned phrases check for the current book.
            if (currentBook != null) {
                mainFrame.getBooksPanel().checkBookBannedPhrases(currentBook);
            }
        }
    }

    
    // View Raw: Displays the raw JSON of the selected chapter.
    public void viewRawChapter() {
        int selectedRow = table.getSelectedRow();
        if (selectedRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a chapter to view raw JSON.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int displayedRow = table.convertRowIndexToModel(selectedRow);
        if (displayedRow < displayedChapterIndices.size() && currentChapters != null) {
            int actualIndex = displayedChapterIndices.get(displayedRow);
            if (actualIndex < currentChapters.length()) {
                JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                JTextArea textArea = new JTextArea(chapter.toString(4));
                textArea.setEditable(false);
                textArea.setLineWrap(true);
                textArea.setWrapStyleWord(true);
                JScrollPane scrollPane = new JScrollPane(textArea);
                scrollPane.setPreferredSize(new Dimension(500, 400));
                JOptionPane.showMessageDialog(this, scrollPane, "Raw Chapter JSON", JOptionPane.INFORMATION_MESSAGE);
            }
        }
    }
    
    // Edit Chapter: Opens a dialog to edit the selected chapter.
    public void editSelectedChapter() {
        int selectedRow = table.getSelectedRow();
        if (selectedRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a chapter to edit.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int displayedRow = table.convertRowIndexToModel(selectedRow);
        if (displayedRow < displayedChapterIndices.size() && currentChapters != null) {
            int actualIndex = displayedChapterIndices.get(displayedRow);
            if (actualIndex < currentChapters.length()) {
                JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                String currentTitle = chapter.optString("title", "");
                String currentLabel = chapter.optString("label", "");
                String currentHtml = chapter.optString("html", "");

                // Create a dialog to edit chapter information.
                JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Edit Chapter", Dialog.ModalityType.APPLICATION_MODAL);
                dialog.setLayout(new BorderLayout(10, 10));

                // Panel for editing non-HTML fields (title and label).
                JPanel infoPanel = new JPanel(new GridBagLayout());
                GridBagConstraints gbc = new GridBagConstraints();
                gbc.insets = new Insets(5, 5, 5, 5);
                gbc.anchor = GridBagConstraints.WEST;
                gbc.fill = GridBagConstraints.HORIZONTAL;

                gbc.gridx = 0;
                gbc.gridy = 0;
                infoPanel.add(new JLabel("Title:"), gbc);
                gbc.gridx = 1;
                JTextField titleField = new JTextField(currentTitle, 30);
                infoPanel.add(titleField, gbc);

                gbc.gridx = 0;
                gbc.gridy = 1;
                infoPanel.add(new JLabel("Label:"), gbc);
                gbc.gridx = 1;
                JTextField labelField = new JTextField(currentLabel, 30);
                infoPanel.add(labelField, gbc);

                dialog.add(infoPanel, BorderLayout.NORTH);

                // Text area for HTML content.
                JTextArea htmlArea = new JTextArea(currentHtml);
                htmlArea.setLineWrap(true);
                htmlArea.setWrapStyleWord(true);
                JScrollPane scrollPane = new JScrollPane(htmlArea);
                scrollPane.setPreferredSize(new Dimension(800, 600));
                dialog.add(scrollPane, BorderLayout.CENTER);

                // Button panel.
                JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
                JButton saveButton = new JButton("Save");
                JButton cancelButton = new JButton("Cancel");
                buttonPanel.add(saveButton);
                buttonPanel.add(cancelButton);
                dialog.add(buttonPanel, BorderLayout.SOUTH);

                saveButton.addActionListener(e -> {
                    chapter.put("title", titleField.getText());
                    chapter.put("label", labelField.getText());
                    chapter.put("html", htmlArea.getText());
                    updateCurrentChaptersInLibrary();
                    Library.updateStatus(currentBookId);
                    refreshTable();
                    dialog.dispose();
                    RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
                    mainFrame.getBooksPanel().refreshTable();
                });
                cancelButton.addActionListener(e -> dialog.dispose());

                dialog.pack();
                dialog.setLocationRelativeTo(this);
                dialog.setVisible(true);
            }
        }
    }
}
