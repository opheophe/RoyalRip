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
    private String currentBookUrl = "";

    public Chapters() {
        setLayout(new BorderLayout());
        
        // Top panel with buttons.
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2));
        JButton fetchButton = new JButton("Fetch");
    //    JButton fetchAllButton = new JButton("Fetch All");
        JButton toggleIgnoreButton = new JButton("Toggle Ignore");
        JButton toggleReadButton = new JButton("Toggle Read");
        JButton setLabelButton = new JButton("Set Label");
        
        // Fetch selected chapters with progress popup.
        fetchButton.addActionListener(e -> {
            int[] selectedRows = table.getSelectedRows();
            if (selectedRows.length == 0) {
                JOptionPane.showMessageDialog(Chapters.this, "Please select at least one chapter to fetch.",
                        "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            // Create a modal progress dialog.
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
                            // Only fetch if URL is non-empty and HTML content is empty.
                            if (!chapterUrl.isEmpty() && chapter.optString("html", "").trim().isEmpty()) {
                                LibraryFetcher.fetchChapterContent(currentBookUrl, chapterUrl);
                            }
                        }
                        count++;
                        publish(count);
                        Thread.sleep(Settings.fetchDelay);
                    }
                    return null;
                }
                
                protected void process(java.util.List<Integer> chunks) {
                    int latest = chunks.get(chunks.size()-1);
                    progressBar.setValue(latest);
                    progressLabel.setText("Fetching chapters: " + latest + " of " + selectedRows.length);
                }
                
                protected void done() {
                    progressDialog.dispose();
                    updateTable();
                }
            };
            worker.execute();
            progressDialog.setVisible(true);
        });
        
        // Fetch All button (placeholder).
     //   fetchAllButton.addActionListener(e -> {
    //        JOptionPane.showMessageDialog(Chapters.this, "Fetch All functionality not implemented.");
  //      });
        
        // Toggle Ignore: toggles the "ignored" flag.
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
            updateTable();
        });
        
        // Toggle Read: toggles the "read" flag.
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
            updateTable();
        });
        
        // Set Label: prompts for a new label and applies it.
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
            updateTable();
        });
        
        topPanel.add(fetchButton);
     //   topPanel.add(fetchAllButton);
        topPanel.add(toggleIgnoreButton);
        topPanel.add(toggleReadButton);
        topPanel.add(setLabelButton);
        add(topPanel, BorderLayout.NORTH);
        
        // Initialize table model and table.
        tableModel = new DefaultTableModel(columnNames, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        table = new JTable(tableModel);
        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        
        // Center the "Status" and "Link" columns.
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
            @Override public void mouseClicked(MouseEvent e) {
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
    
    // Loads chapters for the given book URL.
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
                if (chapterContainsBanned(chapter)) {
                    status += "🚫";
                }
                String link = "🔗";
                tableModel.addRow(new Object[]{label, title, status, link});
            }
        }
    }
    
    // Checks whether the chapter's HTML contains any banned phrase.
    private boolean chapterContainsBanned(JSONObject chapter) {
        String html = chapter.optString("html", "");
        if (html.isEmpty()) {
            return false;
        }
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
            textArea.setLineWrap(true);
            textArea.setWrapStyleWord(true);
            JScrollPane scrollPane = new JScrollPane(textArea);
            scrollPane.setPreferredSize(new Dimension(500, 400));
            JOptionPane.showMessageDialog(this, scrollPane, "Raw Chapter JSON", JOptionPane.INFORMATION_MESSAGE);
        }
    }
    
    // Edit Chapter: Opens a popup to edit the selected chapter's details.
    public void editSelectedChapter() {
        int selectedRow = table.getSelectedRow();
        if (selectedRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a chapter to edit.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int modelRow = table.convertRowIndexToModel(selectedRow);
        if (currentChapters == null || modelRow >= currentChapters.length()) {
            JOptionPane.showMessageDialog(this, "Invalid chapter selection.", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }
        JSONObject chapter = currentChapters.getJSONObject(modelRow);
        
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Edit Chapter", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setLayout(new BorderLayout(10,10));
        JPanel formPanel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5,5,5,5);
        gbc.anchor = GridBagConstraints.WEST;
        
        // Title field.
        gbc.gridx = 0; gbc.gridy = 0;
        formPanel.add(new JLabel("Title:"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        JTextField titleField = new JTextField(chapter.optString("title", ""), 25);
        formPanel.add(titleField, gbc);
        
        // URL field.
        gbc.gridx = 0; gbc.gridy = 1;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        formPanel.add(new JLabel("URL:"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        JTextField urlField = new JTextField(chapter.optString("url", ""), 25);
        formPanel.add(urlField, gbc);
        
        // Read status checkbox.
        gbc.gridx = 0; gbc.gridy = 2;
        formPanel.add(new JLabel("Read:"), gbc);
        gbc.gridx = 1;
        JCheckBox readCheck = new JCheckBox();
        readCheck.setSelected(chapter.optBoolean("read", false));
        formPanel.add(readCheck, gbc);
        
        // Ignored status checkbox.
        gbc.gridx = 0; gbc.gridy = 3;
        formPanel.add(new JLabel("Ignored:"), gbc);
        gbc.gridx = 1;
        JCheckBox ignoredCheck = new JCheckBox();
        ignoredCheck.setSelected(chapter.optBoolean("ignored", false));
        formPanel.add(ignoredCheck, gbc);
        
        // HTML content area.
        gbc.gridx = 0; gbc.gridy = 4;
        gbc.anchor = GridBagConstraints.NORTHWEST;
        formPanel.add(new JLabel("HTML:"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.BOTH;
        gbc.weightx = 1.0;
        gbc.weighty = 1.0;
        JTextArea htmlArea = new JTextArea(chapter.optString("html", ""), 10, 25);
        JScrollPane htmlScroll = new JScrollPane(htmlArea);
        formPanel.add(htmlScroll, gbc);
        
        dialog.add(formPanel, BorderLayout.CENTER);
        
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton okButton = new JButton("OK");
        JButton cancelButton = new JButton("Cancel");
        buttonPanel.add(okButton);
        buttonPanel.add(cancelButton);
        dialog.add(buttonPanel, BorderLayout.SOUTH);
        
        okButton.addActionListener(e -> {
            String newTitle = titleField.getText().trim();
            String newUrl = urlField.getText().trim();
            if (newTitle.isEmpty() || newUrl.isEmpty()) {
                JOptionPane.showMessageDialog(dialog, "Title and URL cannot be empty.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            chapter.put("title", newTitle);
            chapter.put("url", newUrl);
            chapter.put("read", readCheck.isSelected());
            chapter.put("ignored", ignoredCheck.isSelected());
            chapter.put("html", htmlArea.getText());
            updateCurrentChaptersInLibrary();
            updateTable();
            dialog.dispose();
        });
        
        cancelButton.addActionListener(e -> dialog.dispose());
        
        dialog.pack();
        dialog.setLocationRelativeTo(this);
        dialog.setVisible(true);
    }
    
    // Shows chapter statistics: total word and letter count (ignoring HTML tags).
    public void showChapterStats() {
        JSONArray selected = getSelectedChapters();
        if (selected.length() == 0) {
            JOptionPane.showMessageDialog(this, "Please select at least one chapter to view stats.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int totalWords = 0;
        int totalLetters = 0;
        for (int i = 0; i < selected.length(); i++) {
            JSONObject chapter = selected.getJSONObject(i);
            String html = chapter.optString("html", "");
            // Remove HTML tags.
            String plainText = html.replaceAll("<[^>]*>", " ").trim();
            if (!plainText.isEmpty()) {
                String[] words = plainText.split("\\s+");
                totalWords += words.length;
            }
            for (char ch : plainText.toCharArray()) {
                if (Character.isLetter(ch)) {
                    totalLetters++;
                }
            }
        }
        JOptionPane.showMessageDialog(this, "Total Words: " + totalWords + "\nTotal Letters: " + totalLetters,
                "Chapter Stats", JOptionPane.INFORMATION_MESSAGE);
    }
    
    // Updates the current chapters back to the library data.
    private void updateCurrentChaptersInLibrary() {
        JSONObject lib = Library.loadBookData();
        if (lib.has(currentBookUrl)) {
            JSONObject book = lib.getJSONObject(currentBookUrl);
            book.put("chapters", currentChapters);
            Library.saveBookData(lib);
        }
    }
}
