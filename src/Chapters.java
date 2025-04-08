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
    // Preserved selection: actual indices of chapters that were selected.
    private ArrayList<Integer> preservedSelection = new ArrayList<>();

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
        JButton testButton= new JButton("T");
        
        // --- Fetch Action ---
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
                @Override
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
                                    long bookIdToUse = (currentBookId != -1) ? currentBookId 
                                            : (chapter.has("bookId") ? chapter.getLong("bookId") : currentBookId);
                                    LibraryFetcher.fetchChapterContent(bookIdToUse, chapterUrl);
                                }
                            }
                        }
                        count++;
                        publish(count);
                        Thread.sleep(Settings.fetchDelay);
                    }
                    return null;
                }
                @Override
                protected void process(java.util.List<Integer> chunks) {
                    int latest = chunks.get(chunks.size() - 1);
                    progressBar.setValue(latest);
                    progressLabel.setText("Fetching chapters: " + latest + " of " + selectedRows.length);
                }
                @Override
                protected void done() {
                    progressDialog.dispose();
                    Library.updateStatus(currentBookId);
                    refreshTable(true);
                    RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
                    mainFrame.getBooksPanel().refreshTable(currentBookId);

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
        
        // --- Toggle Ignore Action ---
        toggleIgnoreButton.addActionListener(e -> {
            Set<String> preservedTitles = new HashSet<>();
            int[] selRows = table.getSelectedRows();
            if (selRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            for (int viewRow : selRows) {
                int modelRow = table.convertRowIndexToModel(viewRow);
                if (modelRow < displayedChapterIndices.size() && currentChapters != null) {
                    JSONObject chapter = currentChapters.getJSONObject(displayedChapterIndices.get(modelRow));
                    String title = chapter.optString("title", "");
                    preservedTitles.add(title);
                }
            }
            for (int viewRow : selRows) {
                int modelRow = table.convertRowIndexToModel(viewRow);
                if (modelRow < displayedChapterIndices.size() && currentChapters != null) {
                    int actualIndex = displayedChapterIndices.get(modelRow);
                    JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                    boolean ignored = chapter.optBoolean("ignored", false);
                    chapter.put("ignored", !ignored);
                    long bookId = (currentBookId != -1) ? currentBookId : (chapter.has("bookId") ? chapter.getLong("bookId") : -1);
                    if (bookId != -1) {
                        JSONArray chaptersArray = Library.loadBookChapters(bookId);
                        String chapterUrl = chapter.optString("url", "");
                        for (int i = 0; i < chaptersArray.length(); i++) {
                            JSONObject ch = chaptersArray.getJSONObject(i);
                            if (ch.optString("url", "").equals(chapterUrl)) {
                                ch.put("ignored", !ignored);
                            }
                        }
                        Library.saveBookChapters(bookId, chaptersArray);
                    }
                }
            }
            Library.updateStatus(currentBookId);
            refreshTable(preservedTitles);
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
            mainFrame.getBooksPanel().refreshTable(currentBookId);
        });
        
        // --- Toggle Read Action ---
        toggleReadButton.addActionListener(e -> {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            for (int viewRow : selectedRows) {
                int modelRow = table.convertRowIndexToModel(viewRow);
                if (modelRow < displayedChapterIndices.size() && currentChapters != null) {
                    int actualIndex = displayedChapterIndices.get(modelRow);
                    JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                    boolean read = chapter.optBoolean("read", false);
                    chapter.put("read", !read);
                    long bookId = (currentBookId != -1) ? currentBookId : (chapter.has("bookId") ? chapter.getLong("bookId") : -1);
                    if (bookId != -1) {
                        JSONArray chaptersArray = Library.loadBookChapters(bookId);
                        String chapterUrl = chapter.optString("url", "");
                        for (int i = 0; i < chaptersArray.length(); i++) {
                            JSONObject ch = chaptersArray.getJSONObject(i);
                            if (ch.optString("url", "").equals(chapterUrl)) {
                                ch.put("read", !read);
                            }
                        }
                        Library.saveBookChapters(bookId, chaptersArray);
                    }
                }
            }
            Library.updateStatus(currentBookId);
            refreshTable(true);
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
            mainFrame.getBooksPanel().refreshTable(currentBookId);
        });
        
        // --- Set Label Action ---
        setLabelButton.addActionListener(e -> {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String label = JOptionPane.showInputDialog(Chapters.this, "Enter label for selected chapters:");
            if (label == null) return;
            for (int viewRow : selectedRows) {
                int modelRow = table.convertRowIndexToModel(viewRow);
                if (modelRow < displayedChapterIndices.size() && currentChapters != null) {
                    int actualIndex = displayedChapterIndices.get(modelRow);
                    JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                    chapter.put("label", label);
                    long bookId = (currentBookId != -1) ? currentBookId : (chapter.has("bookId") ? chapter.getLong("bookId") : -1);
                    if (bookId != -1) {
                        JSONArray chaptersArray = Library.loadBookChapters(bookId);
                        String chapterUrl = chapter.optString("url", "");
                        for (int i = 0; i < chaptersArray.length(); i++) {
                            JSONObject ch = chaptersArray.getJSONObject(i);
                            if (ch.optString("url", "").equals(chapterUrl)) {
                                ch.put("label", label);
                            }
                        }
                        Library.saveBookChapters(bookId, chaptersArray);
                    }
                }
            }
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
        
        testButton.addActionListener(e -> {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "At least one chapter must be selected", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            System.out.println("Bob");
            for (int viewRow : selectedRows) {
                int modelRow = table.convertRowIndexToModel(viewRow);
                if (modelRow < displayedChapterIndices.size() && currentChapters != null) {
                    int actualIndex = displayedChapterIndices.get(modelRow);
                    JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                    System.out.println("b");
                 
                }
            }
            Library.updateStatus(currentBookId);
            

        });

        
        // Add buttons to the top panel.
        topPanel.add(fetchButton);
        topPanel.add(toggleIgnoreButton);
        topPanel.add(toggleReadButton);
        topPanel.add(setLabelButton);
        topPanel.add(moveUpButton);
        topPanel.add(moveDownButton);
        topPanel.add(testButton);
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
    
    // Purge means clearing the chapter’s HTML content without removing the chapter entry.
    public void purgeSelectedChapters() {
        int[] selectedRows = table.getSelectedRows();
        if (selectedRows.length == 0) {
            JOptionPane.showMessageDialog(this, "Please select at least one chapter to purge.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(this, "Are you sure you want to purge the selected chapter(s)?", "Confirm Purge", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        for (int i = selectedRows.length - 1; i >= 0; i--) {
            int viewRow = selectedRows[i];
            int modelRow = table.convertRowIndexToModel(viewRow);
            if (modelRow < displayedChapterIndices.size()) {
                int actualIndex = displayedChapterIndices.get(modelRow);
                JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                long bookId = chapter.has("bookId") ? chapter.getLong("bookId") : currentBookId;
                JSONArray chaptersArray = Library.loadBookChapters(bookId);
                String chapterUrl = chapter.optString("url", "");
                for (int j = chaptersArray.length() - 1; j >= 0; j--) {
                    JSONObject ch = chaptersArray.getJSONObject(j);
                    if (ch.optString("url", "").equals(chapterUrl)) {
                        ch.put("html", "");
                    }
                }
                Library.saveBookChapters(bookId, chaptersArray);
            }
        }
        if (currentBookId != -1) {
            refreshTable(true);
        } else {
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(this);
            int[] selectedBookRows = mainFrame.getBooksPanel().getTable().getSelectedRows();
            List<Library.Book> selectedBooks = new ArrayList<>();
            for (int viewRow : selectedBookRows) {
                int modelRow = mainFrame.getBooksPanel().getTable().convertRowIndexToModel(viewRow);
                selectedBooks.add(mainFrame.getBooksPanel().getLoadedBooks().get(modelRow));
            }
            loadChaptersFromBooks(selectedBooks);
        }
    }
    
    // Delete removes the chapter entry entirely.
    public void deleteSelectedChapters() {
        int[] selectedRows = table.getSelectedRows();
        if (selectedRows.length == 0) {
            JOptionPane.showMessageDialog(this, "Please select at least one chapter to delete.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(this, "Are you sure you want to permanently delete the selected chapter(s)?", "Confirm Deletion", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }
        for (int i = selectedRows.length - 1; i >= 0; i--) {
            int viewRow = selectedRows[i];
            int modelRow = table.convertRowIndexToModel(viewRow);
            if (modelRow < displayedChapterIndices.size()) {
                int actualIndex = displayedChapterIndices.get(modelRow);
                JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                long bookId = chapter.has("bookId") ? chapter.getLong("bookId") : currentBookId;
                JSONArray chaptersArray = Library.loadBookChapters(bookId);
                String chapterUrl = chapter.optString("url", "");
                for (int j = chaptersArray.length() - 1; j >= 0; j--) {
                    JSONObject ch = chaptersArray.getJSONObject(j);
                    if (ch.optString("url", "").equals(chapterUrl)) {
                        chaptersArray.remove(j);
                    }
                }
                Library.saveBookChapters(bookId, chaptersArray);
            }
        }
        if (currentBookId != -1) {
            refreshTable(true);
        } else {
            RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(this);
            int[] selectedBookRows = mainFrame.getBooksPanel().getTable().getSelectedRows();
            List<Library.Book> selectedBooks = new ArrayList<>();
            for (int viewRow : selectedBookRows) {
                int modelRow = mainFrame.getBooksPanel().getTable().convertRowIndexToModel(viewRow);
                selectedBooks.add(mainFrame.getBooksPanel().getLoadedBooks().get(modelRow));
            }
            loadChaptersFromBooks(selectedBooks);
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
            JSONObject chapter = currentChapters.getJSONObject(actualIndex);
            String currentTitle = chapter.optString("title", "");
            String currentLabel = chapter.optString("label", "");
            String currentHtml = chapter.optString("html", "");

            JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Edit Chapter", Dialog.ModalityType.APPLICATION_MODAL);
            dialog.setLayout(new BorderLayout(10, 10));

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

            JTextArea htmlArea = new JTextArea(currentHtml);
            htmlArea.setLineWrap(true);
            htmlArea.setWrapStyleWord(true);
            JScrollPane scrollPane = new JScrollPane(htmlArea);
            scrollPane.setPreferredSize(new Dimension(800, 600));
            dialog.add(scrollPane, BorderLayout.CENTER);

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
                refreshTable(true);
                dialog.dispose();
                RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
                mainFrame.getBooksPanel().refreshTable(currentBookId);
            });
            cancelButton.addActionListener(e -> dialog.dispose());

            dialog.pack();
            dialog.setLocationRelativeTo(this);
            dialog.setVisible(true);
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


}
