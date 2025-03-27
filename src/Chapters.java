import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.Desktop;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Arrays;

public class Chapters extends JPanel {

    private JTable table;
    private DefaultTableModel tableModel;
    private String[] columnNames = {"Label", "Chapter", "Status", "Link"};
    
    // Holds the chapters for the currently selected book.
    private JSONArray currentChapters = null;
    private String currentBookUrl = "";

    public Chapters() {
        setLayout(new BorderLayout());
        
        // Top panel with five buttons.
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2));
        JButton fetchButton = new JButton("Fetch");
        JButton fetchAllButton = new JButton("Fetch All");
        JButton toggleIgnoreButton = new JButton("Toggle Ignore");
        JButton toggleReadButton = new JButton("Toggle Read");
        JButton setLabelButton = new JButton("Set Label");
        
        // Fetch selected chapters.
        fetchButton.addActionListener(e -> {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter to fetch.",
                        "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            SwingWorker<Void, Void> worker = new SwingWorker<Void, Void>() {
                protected Void doInBackground() throws Exception {
                    for (int viewRow : selectedRows) {
                        int modelRow = table.convertRowIndexToModel(viewRow);
                        if (currentChapters != null && modelRow < currentChapters.length()) {
                            JSONObject chapter = currentChapters.getJSONObject(modelRow);
                            String chapterUrl = chapter.optString("url", "");
                            if (!chapterUrl.isEmpty()) {
                                // Fetch the chapter content (this updates the JSON via LibraryFetcher)
                                LibraryFetcher.fetchChapterContent(currentBookUrl, chapterUrl);
                            }
                        }
                        Thread.sleep(Settings.fetchDelay);
                    }
                    return null;
                }
                protected void done() {
                    updateTable();
                }
            };
            worker.execute();
        });
        
        // Fetch All button for chapters (placeholder - could be extended similarly)
        fetchAllButton.addActionListener(e -> {
            // For now, simply show a message (or you can iterate over all chapters)
            JOptionPane.showMessageDialog(Chapters.this, "Fetch All for chapters not yet implemented.");
        });
        
        // Toggle Ignore: Toggle the "ignored" flag for selected chapters.
        toggleIgnoreButton.addActionListener(e -> {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter.",
                        "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            for (int viewRow : selectedRows) {
                int modelRow = table.convertRowIndexToModel(viewRow);
                if (currentChapters != null && modelRow < currentChapters.length()) {
                    JSONObject chapter = currentChapters.getJSONObject(modelRow);
                    boolean ignored = chapter.optBoolean("ignored", false);
                    chapter.put("ignored", !ignored);
                }
            }
            updateCurrentChaptersInLibrary();
            updateTable();
        });
        
        // Toggle Read: Toggle the "read" flag for selected chapters.
        toggleReadButton.addActionListener(e -> {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter.",
                        "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            for (int viewRow : selectedRows) {
                int modelRow = table.convertRowIndexToModel(viewRow);
                if (currentChapters != null && modelRow < currentChapters.length()) {
                    JSONObject chapter = currentChapters.getJSONObject(modelRow);
                    boolean read = chapter.optBoolean("read", false);
                    chapter.put("read", !read);
                }
            }
            updateCurrentChaptersInLibrary();
            updateTable();
        });
        
        // Set Label: Prompt for a new label and apply to selected chapters.
        setLabelButton.addActionListener(e -> {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter.",
                        "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String label = JOptionPane.showInputDialog(Chapters.this, "Enter label for selected chapters:");
            if (label == null) return; // Cancelled
            for (int viewRow : selectedRows) {
                int modelRow = table.convertRowIndexToModel(viewRow);
                if (currentChapters != null && modelRow < currentChapters.length()) {
                    JSONObject chapter = currentChapters.getJSONObject(modelRow);
                    chapter.put("label", label);
                }
            }
            updateCurrentChaptersInLibrary();
            updateTable();
        });
        
        topPanel.add(fetchButton);
        topPanel.add(fetchAllButton);
        topPanel.add(toggleIgnoreButton);
        topPanel.add(toggleReadButton);
        topPanel.add(setLabelButton);
        add(topPanel, BorderLayout.NORTH);
        
        // Create table model and table.
        tableModel = new DefaultTableModel(columnNames, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        table = new JTable(tableModel);
        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        
        // Center "Status" and "Link" columns.
        DefaultTableCellRenderer centerRenderer = new DefaultTableCellRenderer();
        centerRenderer.setHorizontalAlignment(JLabel.CENTER);
        table.getColumnModel().getColumn(2).setCellRenderer(centerRenderer);
        table.getColumnModel().getColumn(3).setCellRenderer(centerRenderer);
        
        Settings.loadChaptersTableSettings(table);
        table.getColumnModel().addColumnModelListener(new TableColumnModelListener() {
            public void columnMarginChanged(ChangeEvent e) { Settings.saveChaptersTableSettings(table); }
            public void columnAdded(TableColumnModelEvent e) { }
            public void columnRemoved(TableColumnModelEvent e) { }
            public void columnMoved(TableColumnModelEvent e) { }
            public void columnSelectionChanged(ListSelectionEvent e) { }
        });
        
        // Mouse listener for clickable "Link" column.
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int viewRow = table.rowAtPoint(e.getPoint());
                int viewCol = table.columnAtPoint(e.getPoint());
                if (viewRow >= 0 && viewCol == 3) {
                    int modelRow = table.convertRowIndexToModel(viewRow);
                    if (currentChapters != null && modelRow < currentChapters.length()) {
                        JSONObject chapter = currentChapters.getJSONObject(modelRow);
                        String chapterUrl = chapter.optString("url", "");
                        if (!chapterUrl.isEmpty()) {
                            try {
                                Desktop.getDesktop().browse(new java.net.URI(chapterUrl));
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
        
        JScrollPane scrollPane = new JScrollPane(table);
        add(scrollPane, BorderLayout.CENTER);
    }
    
    // Called when a new book is selected; loads its chapters.
    public void setBook(String bookUrl) {
        this.currentBookUrl = bookUrl;
        JSONObject bookObj = Library.getBookData(bookUrl);
        if (bookObj != null) {
            currentChapters = bookObj.optJSONArray("chapters");
            if (currentChapters == null) {
                currentChapters = new JSONArray();
            }
        } else {
            currentChapters = new JSONArray();
        }
        updateTable();
    }
    
    // Updates the table model based on currentChapters.
    private void updateTable() {
        tableModel.setRowCount(0);
        if (currentChapters != null) {
            for (int i = 0; i < currentChapters.length(); i++) {
                JSONObject chapter = currentChapters.getJSONObject(i);
                String label = chapter.optString("label", "");
                String title = chapter.optString("title", "");
                String status = "";
                if (!chapter.optString("html", "").trim().isEmpty()) {
                    status += "✔";
                }
                if (chapter.optBoolean("read", false)) {
                    status += "📖";
                }
                if (chapter.optBoolean("ignored", false)) {
                    status += "👁";
                }
                String link = "🔗";
                tableModel.addRow(new Object[]{label, title, status, link});
            }
        }
    }
    
    // Updates the current chapters back to the library (assumes Library.saveBookData exists).
    private void updateCurrentChaptersInLibrary() {
        JSONObject lib = Library.loadBookData();
        if (lib.has(currentBookUrl)) {
            JSONObject book = lib.getJSONObject(currentBookUrl);
            book.put("chapters", currentChapters);
            Library.saveBookData(lib);
        }
    }
    
    // Returns a JSONArray containing the JSON objects of the selected chapters.
    public JSONArray getSelectedChapters() {
        JSONArray selected = new JSONArray();
        int[] selectedRows = table.getSelectedRows();
        for (int i = 0; i < selectedRows.length; i++) {
            int modelRow = table.convertRowIndexToModel(selectedRows[i]);
            if (currentChapters != null && modelRow < currentChapters.length()) {
                selected.put(currentChapters.getJSONObject(modelRow));
            }
        }
        return selected;
    }
    
    // Returns the JTable so that external classes can access it.
    public JTable getTable() {
        return table;
    }
    
    // Purge: Removes the HTML content from selected chapters.
    public void purgeSelectedChapters() {
        int[] selectedRows = table.getSelectedRows();
        if (selectedRows.length == 0) {
            JOptionPane.showMessageDialog(this, "Please select at least one chapter to purge.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        for (int viewRow : selectedRows) {
            int modelRow = table.convertRowIndexToModel(viewRow);
            if (currentChapters != null && modelRow < currentChapters.length()) {
                JSONObject chapter = currentChapters.getJSONObject(modelRow);
                chapter.put("html", "");
            }
        }
        updateCurrentChaptersInLibrary();
        updateTable();
    }
    
    // Delete: Removes the selected chapters.
    public void deleteSelectedChapters() {
        int[] selectedRows = table.getSelectedRows();
        if (selectedRows.length == 0) {
            JOptionPane.showMessageDialog(this, "Please select at least one chapter to delete.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        Arrays.sort(selectedRows);
        for (int i = selectedRows.length - 1; i >= 0; i--) {
            int modelRow = table.convertRowIndexToModel(selectedRows[i]);
            if (currentChapters != null && modelRow < currentChapters.length()) {
                currentChapters.remove(modelRow);
            }
        }
        updateCurrentChaptersInLibrary();
        updateTable();
    }
    
    // View Raw: Shows a popup with the raw JSON of the selected chapter.
    public void viewRawChapter() {
        int selectedRow = table.getSelectedRow();
        if (selectedRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a chapter to view raw JSON.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int modelRow = table.convertRowIndexToModel(selectedRow);
        if (currentChapters != null && modelRow < currentChapters.length()) {
            JSONObject chapter = currentChapters.getJSONObject(modelRow);
            JTextArea textArea = new JTextArea(chapter.toString(4));
            textArea.setEditable(false);
            JScrollPane scrollPane = new JScrollPane(textArea);
            scrollPane.setPreferredSize(new Dimension(500, 400));
            JOptionPane.showMessageDialog(this, scrollPane, "Raw Chapter JSON", JOptionPane.INFORMATION_MESSAGE);
        }
    }
}
