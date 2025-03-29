import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.Desktop;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;

public class Chapters extends JPanel {

    private JTable table;
    private DefaultTableModel tableModel;
    private String[] columnNames = {"Label", "Chapter", "Status", "Link"};
    
    // Holds the chapters for the currently selected book.
    private JSONArray currentChapters = null;
    private long currentBookId = 0;
    
    // Cache for chapter row background colors.
    private ArrayList<Color> chapterRowColors = new ArrayList<>();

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
                        int modelRow = table.convertRowIndexToModel(viewRow);
                        if (currentChapters != null && modelRow < currentChapters.length()) {
                            JSONObject chapter = currentChapters.getJSONObject(modelRow);
                            String chapterUrl = chapter.optString("url", "");
                            if (!chapterUrl.isEmpty() && chapter.optString("html", "").trim().isEmpty()) {
                                LibraryFetcher.fetchChapterContent(currentBookId, chapterUrl);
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
                    // Reload the current book to update the chapter pane.
                    setBook(currentBookId);
                    // Update the books pane.
                    RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Chapters.this);
                    mainFrame.getBooksPanel().refreshTable();
                }
            };
            worker.execute();
            progressDialog.setVisible(true);
        });

        
        // Toggle Ignore button.
        toggleIgnoreButton.addActionListener(e -> {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter.", "No Selection", JOptionPane.WARNING_MESSAGE);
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
            refreshTable();
        });
        
        // Toggle Read button.
        toggleReadButton.addActionListener(e -> {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter.", "No Selection", JOptionPane.WARNING_MESSAGE);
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
            refreshTable();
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
                int modelRow = table.convertRowIndexToModel(viewRow);
                if (currentChapters != null && modelRow < currentChapters.length()) {
                    JSONObject chapter = currentChapters.getJSONObject(modelRow);
                    chapter.put("label", label);
                }
            }
            updateCurrentChaptersInLibrary();
            refreshTable();
        });
        
        // Move Up button.
        moveUpButton.addActionListener(e -> {
            int selectedRow = table.getSelectedRow();
            if (selectedRow < 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select a chapter to move.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int modelRow = table.convertRowIndexToModel(selectedRow);
            if (modelRow == 0) return; // Already at the top.
            JSONObject currentChapter = currentChapters.getJSONObject(modelRow);
            JSONObject aboveChapter = currentChapters.getJSONObject(modelRow - 1);
            currentChapters.put(modelRow, aboveChapter);
            currentChapters.put(modelRow - 1, currentChapter);
            updateCurrentChaptersInLibrary();
            refreshTable();
            table.setRowSelectionInterval(modelRow - 1, modelRow - 1);
        });
        
        // Move Down button.
        moveDownButton.addActionListener(e -> {
            int selectedRow = table.getSelectedRow();
            if (selectedRow < 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select a chapter to move.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int modelRow = table.convertRowIndexToModel(selectedRow);
            if (modelRow == currentChapters.length() - 1) return; // Already at the bottom.
            JSONObject currentChapter = currentChapters.getJSONObject(modelRow);
            JSONObject belowChapter = currentChapters.getJSONObject(modelRow + 1);
            currentChapters.put(modelRow, belowChapter);
            currentChapters.put(modelRow + 1, currentChapter);
            updateCurrentChaptersInLibrary();
            refreshTable();
            table.setRowSelectionInterval(modelRow + 1, modelRow + 1);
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
        
        // Apply custom cell renderer that uses cached row colors.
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
    
    // Refresh table: rebuilds model rows and precomputes row colors.
    public void refreshTable() {
        if (currentChapters != null) {
            tableModel.setRowCount(0);
            chapterRowColors.clear();
            for (int i = 0; i < currentChapters.length(); i++) {
                JSONObject chapter = currentChapters.getJSONObject(i);
                // Skip chapters marked as ignored when the setting is active.
                if (chapter.optBoolean("ignored", false) && Settings.hideIgnoredChapters) {
                    continue;
                }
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
                if (chapterContainsBanned(chapter)) {
                    status += "🚫";
                }
                tableModel.addRow(new Object[]{label, title, status, "🔗"});
                // Determine row color.
                Color rowColor;
                if (chapter.optBoolean("ignored", false)) {
                    rowColor = Color.GRAY;
                } else if (chapter.optBoolean("read", false)) {
                    rowColor = Color.GREEN;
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
                if (isSelected) {
                    c.setBackground(table.getSelectionBackground());
                } else {
                    c.setBackground(bgColor);
                }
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
    
    // Updates current chapters in the library JSON.
    private void updateCurrentChaptersInLibrary() {
        JSONObject bookObj = Library.getBookData(currentBookId);
        if (bookObj != null) {
            bookObj.put("chapters", currentChapters);
            JSONArray jsonArray = Library.loadBookDataArray();
            for (int i = 0; i < jsonArray.length(); i++) {
                JSONObject b = jsonArray.getJSONObject(i);
                if (b.optLong("id", 0) == currentBookId) {
                    jsonArray.put(i, bookObj);
                    break;
                }
            }
            Library.saveBookData(jsonArray);
        }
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
        for (int i = 0; i < selectedRows.length; i++) {
            int modelRow = table.convertRowIndexToModel(selectedRows[i]);
            if (currentChapters != null && modelRow < currentChapters.length()) {
                selected.put(currentChapters.getJSONObject(modelRow));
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
            int modelRow = table.convertRowIndexToModel(viewRow);
            if (currentChapters != null && modelRow < currentChapters.length()) {
                JSONObject chapter = currentChapters.getJSONObject(modelRow);
                chapter.put("html", "");
            }
        }
        updateCurrentChaptersInLibrary();
        refreshTable();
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
        refreshTable();
    }
    
    // View Raw: Displays the raw JSON of the selected chapter.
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
        int modelRow = table.convertRowIndexToModel(selectedRow);
        if (currentChapters != null && modelRow < currentChapters.length()) {
            JSONObject chapter = currentChapters.getJSONObject(modelRow);
            String currentTitle = chapter.optString("title", "");
            String currentLabel = chapter.optString("label", "");
            String currentHtml = chapter.optString("html", "");

            // Create a dialog to edit chapter information.
            JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Edit Chapter", Dialog.ModalityType.APPLICATION_MODAL);
            dialog.setLayout(new BorderLayout(10, 10));

            // Panel for editing non-HTML fields (e.g., title and label)
            JPanel infoPanel = new JPanel(new GridBagLayout());
            GridBagConstraints gbc = new GridBagConstraints();
            gbc.insets = new Insets(5, 5, 5, 5);
            gbc.anchor = GridBagConstraints.WEST;
            gbc.fill = GridBagConstraints.HORIZONTAL;

            // Title field.
            gbc.gridx = 0;
            gbc.gridy = 0;
            infoPanel.add(new JLabel("Title:"), gbc);
            gbc.gridx = 1;
            JTextField titleField = new JTextField(currentTitle, 30);
            infoPanel.add(titleField, gbc);

            // Label field.
            gbc.gridx = 0;
            gbc.gridy = 1;
            infoPanel.add(new JLabel("Label:"), gbc);
            gbc.gridx = 1;
            JTextField labelField = new JTextField(currentLabel, 30);
            infoPanel.add(labelField, gbc);

            dialog.add(infoPanel, BorderLayout.NORTH);

            // Text area for HTML content with line wrapping enabled.
            JTextArea htmlArea = new JTextArea(currentHtml);
            htmlArea.setLineWrap(true);
            htmlArea.setWrapStyleWord(true);
            JScrollPane scrollPane = new JScrollPane(htmlArea);
            scrollPane.setPreferredSize(new Dimension(800, 600));
            dialog.add(scrollPane, BorderLayout.CENTER);

            // Button panel with Save and Cancel.
            JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
            JButton saveButton = new JButton("Save");
            JButton cancelButton = new JButton("Cancel");
            buttonPanel.add(saveButton);
            buttonPanel.add(cancelButton);
            dialog.add(buttonPanel, BorderLayout.SOUTH);

            // Save action: update chapter info and refresh the table.
            saveButton.addActionListener(e -> {
                chapter.put("title", titleField.getText());
                chapter.put("label", labelField.getText());
                chapter.put("html", htmlArea.getText());
                updateCurrentChaptersInLibrary();
                refreshTable();
                dialog.dispose();
            });

            cancelButton.addActionListener(e -> dialog.dispose());

            dialog.pack();
            dialog.setLocationRelativeTo(this);
            dialog.setVisible(true);
        }
    }


    
    // Show Chapter Stats: Displays total, read, and ignored counts.
    public void showChapterStats() {
        int total = currentChapters != null ? currentChapters.length() : 0;
        int read = 0;
        int ignored = 0;
        for (int i = 0; i < total; i++) {
            JSONObject chapter = currentChapters.getJSONObject(i);
            if (chapter.optBoolean("read", false))
                read++;
            if (chapter.optBoolean("ignored", false))
                ignored++;
        }
        String message = "Total chapters: " + total + "\nRead: " + read + "\nIgnored: " + ignored;
        JOptionPane.showMessageDialog(this, message, "Chapter Stats", JOptionPane.INFORMATION_MESSAGE);
    }
}
