import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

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

    // Flag to suppress selection events during programmatic updates
    private boolean suppressSelectionEvents = false;

    public Chapters() {
        setLayout(new BorderLayout());
        
        // Top panel with buttons
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2));
        JButton toggleIgnoreButton = new JButton("Toggle Ignore");
        JButton toggleReadButton   = new JButton("Toggle Read");
        JButton setLabelButton     = new JButton("Set Label");
        JButton moveUpButton       = new JButton("↑");
        JButton moveDownButton     = new JButton("↓");

        // Toggle ignore status
        toggleIgnoreButton.addActionListener(e -> {
            forEachSelectedChapterWithProgress(chapter -> {
                boolean curr = chapter.optBoolean("ignored", false);
                updateChapterAttribute(chapter, "ignored", !curr);
            });
            Library.updateStatus(currentBookId);
            table.clearSelection();
            refreshTable(false);
            ((RoyalRip) SwingUtilities.getWindowAncestor(this))
                .getBooksPanel().refreshBooksPanel();
        });

        // Toggle read status
        toggleReadButton.addActionListener(e -> {
        	Debug.debug();
            forEachSelectedChapterWithProgress(chapter -> {
                boolean curr = chapter.optBoolean("read", false);
                updateChapterAttribute(chapter, "read", !curr);
            });
            Library.updateStatus(currentBookId);
            refreshTable();
            // ensure the Read pane reflects the new selection exactly once
            SwingUtilities.invokeLater(this::updateReadPaneFromSelection);
            ((RoyalRip) SwingUtilities.getWindowAncestor(this))
                .getBooksPanel().refreshBooksPanel();
        });
        
        // Set label
     // Set label (with prefill)
        setLabelButton.addActionListener(e -> {
            // figure out the current label of the first-selected chapter
            String defaultLabel = "";
            int[] sel = table.getSelectedRows();
            if (sel.length > 0) {
                int firstViewRow = sel[0];
                int firstModelRow = table.convertRowIndexToModel(firstViewRow);
                int actualIndex  = displayedChapterIndices.get(firstModelRow);
                JSONObject firstChap = currentChapters.getJSONObject(actualIndex);
                defaultLabel = firstChap.optString("label", "");
            }

            // show dialog with defaultLabel pre‑populated
            String label = (String)JOptionPane.showInputDialog(
                this,
                "Enter label for selected chapters:",
                "Set Label",
                JOptionPane.PLAIN_MESSAGE,
                null,                   // no custom icon
                null,                   // no fixed selection values
                defaultLabel           // initial value
            );
            if (label == null) return;

            forEachSelectedChapterWithProgress(chapter ->
                updateChapterAttribute(chapter, "label", label)
            );
            Library.updateStatus(currentBookId);
            refreshTable();
            ((RoyalRip)SwingUtilities.getWindowAncestor(this))
                .getBooksPanel().refreshBooksPanel();
        });


        // Move up
        moveUpButton.addActionListener(e -> {
            if (currentBookId == -1) {
                JOptionPane.showMessageDialog(this, "Move operation not available when multiple books are selected.",
                    "Operation Not Allowed", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int sel = table.getSelectedRow();
            if (sel < 0) {
                JOptionPane.showMessageDialog(this, "Please select a chapter to move.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int disp = table.convertRowIndexToModel(sel);
            if (disp == 0) return;
            int idxThis = displayedChapterIndices.get(disp);
            int idxAbove = displayedChapterIndices.get(disp - 1);
            JSONObject chapThis = currentChapters.getJSONObject(idxThis);
            JSONObject chapAbove = currentChapters.getJSONObject(idxAbove);
            currentChapters.put(idxThis, chapAbove);
            currentChapters.put(idxAbove, chapThis);
            updateCurrentChaptersInLibrary();
            Library.updateStatus(currentBookId);
            ArrayList<Integer> forced = new ArrayList<>(); forced.add(idxAbove);
            refreshTable(forced);
            ((RoyalRip) SwingUtilities.getWindowAncestor(this))
                .getBooksPanel().refreshTable(currentBookId);
        });

        // Move down
        moveDownButton.addActionListener(e -> {
            if (currentBookId == -1) {
                JOptionPane.showMessageDialog(this, "Move operation not available when multiple books are selected.",
                    "Operation Not Allowed", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int sel = table.getSelectedRow();
            if (sel < 0) {
                JOptionPane.showMessageDialog(this, "Please select a chapter to move.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int disp = table.convertRowIndexToModel(sel);
            if (disp >= displayedChapterIndices.size() - 1) return;
            int idxThis = displayedChapterIndices.get(disp);
            int idxBelow = displayedChapterIndices.get(disp + 1);
            JSONObject chapThis = currentChapters.getJSONObject(idxThis);
            JSONObject chapBelow = currentChapters.getJSONObject(idxBelow);
            currentChapters.put(idxThis, chapBelow);
            currentChapters.put(idxBelow, chapThis);
            updateCurrentChaptersInLibrary();
            Library.updateStatus(currentBookId);
            ArrayList<Integer> forced = new ArrayList<>(); forced.add(idxBelow);
            refreshTable(forced);
            ((RoyalRip) SwingUtilities.getWindowAncestor(this))
                .getBooksPanel().refreshTable(currentBookId);
        });

        topPanel.add(toggleIgnoreButton);
        topPanel.add(toggleReadButton);
        topPanel.add(setLabelButton);
        topPanel.add(moveUpButton);
        topPanel.add(moveDownButton);
        add(topPanel, BorderLayout.NORTH);

        // Table setup
        tableModel = new DefaultTableModel(columnNames, 0) {
            @Override public boolean isCellEditable(int row, int col) { return false; }
        };
        table = new JTable(tableModel);
        table.setAutoCreateRowSorter(false);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);

        table.getSelectionModel().addListSelectionListener(e -> {
            if (suppressSelectionEvents || e.getValueIsAdjusting()) return;
            Debug.debug();
            updateReadPaneFromSelection();
        });

        // Link click handler
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                int vr = table.rowAtPoint(e.getPoint());
                int vc = table.columnAtPoint(e.getPoint());
                if (vr >= 0 && vc == 3) {
                    int mr = table.convertRowIndexToModel(vr);
                    JSONObject ch = currentChapters.getJSONObject(displayedChapterIndices.get(mr));
                    String url = ch.optString("url", "");
                    if (!url.isEmpty()) {
                        try { Desktop.getDesktop().browse(new URI(url)); }
                        catch (Exception ex) {
                            JOptionPane.showMessageDialog(Chapters.this,
                                "Failed to open chapter link: " + ex.getMessage(),
                                "Error", JOptionPane.ERROR_MESSAGE);
                        }
                    }
                }
            }
        });

        // Renderers and settings
        for (int c = 0; c < 4; c++)
            table.getColumnModel().getColumn(c).setCellRenderer(new ChapterCellRenderer());
        Settings.loadChaptersTableSettings(table);
        table.getColumnModel().addColumnModelListener(new TableColumnModelListener() {
            public void columnMarginChanged(ChangeEvent e) { Settings.saveChaptersTableSettings(table); }
            public void columnAdded(TableColumnModelEvent e) {}
            public void columnRemoved(TableColumnModelEvent e) {}
            public void columnMoved(TableColumnModelEvent e) {}
            public void columnSelectionChanged(ListSelectionEvent e) {}
        });

        add(new JScrollPane(table), BorderLayout.CENTER);
    }

    private void updateReadPaneFromSelection() {
    	Debug.debug();
        int[] rows = table.getSelectedRows();
        List<JSONObject> sel = new ArrayList<>();
        for (int vr : rows) {
            int mr = table.convertRowIndexToModel(vr);
            if (mr < displayedChapterIndices.size())
                sel.add(currentChapters.getJSONObject(displayedChapterIndices.get(mr)));
        }
        RoyalRip main = (RoyalRip) SwingUtilities.getWindowAncestor(this);
        if (sel.isEmpty()) main.getReadPanel().setContent("");
        else              main.getReadPanel().setContentFromChapters(sel);
    }

    public void refreshTable(Set<String> preservedTitles) {
    	Debug.debug();
        SwingUtilities.invokeLater(() -> {
            suppressSelectionEvents = true;
            tableModel.setRowCount(0);
            chapterRowColors.clear();
            displayedChapterIndices.clear();

            for (int i = 0; i < currentChapters.length(); i++) {
                JSONObject chapter = currentChapters.getJSONObject(i);
                String title = chapter.optString("title", "");
                if (chapter.optBoolean("ignored", false)
                    && Settings.hideIgnoredChapters
                    && !preservedTitles.contains(title)) {
                    continue;
                }
                displayedChapterIndices.add(i);

                String label = chapter.optString("label", "");
                String status = "<html>"
                    + (!chapter.optString("html", "").trim().isEmpty()    ? "<span style='color: green;'>✔</span>" : "")
                    + (chapter.optBoolean("read", false)                  ? "<span style='color: blue;'>📖</span>" : "")
                    + (chapter.optBoolean("ignored", false)               ? "<span style='color: black;'>👁</span>" : "")
                    + (chapterContainsBanned(chapter)                     ? "<span style='color: red;'>🚫</span>" : "")
                    + "</html>";

                tableModel.addRow(new Object[]{ label, title, status, "🔗" });

                Color rowColor = chapter.optBoolean("ignored", false)
                    ? Color.decode("#d9d9d9")
                    : chapter.optBoolean("read",    false)
                        ? Color.decode("#d9ead3")
                        : Color.WHITE;
                chapterRowColors.add(rowColor);
            }

            tableModel.fireTableDataChanged();
            table.clearSelection();

            for (int dispRow = 0; dispRow < displayedChapterIndices.size(); dispRow++) {
                int actualIndex = displayedChapterIndices.get(dispRow);
                JSONObject chapter = currentChapters.getJSONObject(actualIndex);
                if (preservedTitles.contains(chapter.optString("title", ""))) {
                    table.getSelectionModel().addSelectionInterval(dispRow, dispRow);
                }
            }
            suppressSelectionEvents = false;
        });
    }

    public void refreshTable(boolean preserveSelection) {
    	Debug.debug();
        if (preserveSelection) {
            int[] selRows = table.getSelectedRows();
            ArrayList<Integer> forced = new ArrayList<>();
            for (int vr : selRows) {
                int mr = table.convertRowIndexToModel(vr);
                if (mr < displayedChapterIndices.size()) {
                    forced.add(displayedChapterIndices.get(mr));
                }
            }
            refreshTable(forced);
        } else {
            refreshTable(new ArrayList<>());
        }
    }

    public void refreshTable(ArrayList<Integer> forcedSelection) {
    	Debug.debug();
        SwingUtilities.invokeLater(() -> {
            suppressSelectionEvents = true;
            tableModel.setRowCount(0);
            chapterRowColors.clear();
            displayedChapterIndices.clear();

            for (int i = 0; i < currentChapters.length(); i++) {
                JSONObject chapter = currentChapters.getJSONObject(i);
                if (chapter.optBoolean("ignored", false)
                    && Settings.hideIgnoredChapters
                    && !forcedSelection.contains(i)) {
                    continue;
                }
                displayedChapterIndices.add(i);

                String label = chapter.optString("label", "");
                String title = chapter.optString("title", "");
                String status = "<html>"
                    + (!chapter.optString("html", "").trim().isEmpty()    ? "<span style='color: green;'>✔</span>" : "")
                    + (chapter.optBoolean("read", false)                  ? "<span style='color: blue;'>📖</span>" : "")
                    + (chapter.optBoolean("ignored", false)               ? "<span style='color: black;'>👁</span>" : "")
                    + (chapterContainsBanned(chapter)                     ? "<span style='color: red;'>🚫</span>" : "")
                    + "</html>";

                tableModel.addRow(new Object[]{ label, title, status, "🔗" });

                Color rowColor = chapter.optBoolean("ignored", false)
                    ? Color.decode("#d9d9d9")
                    : chapter.optBoolean("read",    false)
                        ? Color.decode("#d9ead3")
                        : Color.WHITE;
                chapterRowColors.add(rowColor);
            }

            tableModel.fireTableDataChanged();

            if (forcedSelection.isEmpty()) {
                table.clearSelection();
            } else {
                table.clearSelection();
                for (int dispRow = 0; dispRow < displayedChapterIndices.size(); dispRow++) {
                    int actualIndex = displayedChapterIndices.get(dispRow);
                    if (forcedSelection.contains(actualIndex)) {
                        table.getSelectionModel().addSelectionInterval(dispRow, dispRow);
                    }
                }
            }
            suppressSelectionEvents = false;
        });
    }

    public void refreshTable() {
    	Debug.debug();
        refreshTable(true);
    }
 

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

    private void updateCurrentChaptersInLibrary() {
    	Debug.debug();
        Library.saveBookChapters(currentBookId, currentChapters);
    }

    /**
     * Sets the current book by ID, always reloading chapters from storage.
     * @param bookId             The ID of the book to load.
     */
    public void setBook(long bookId) {
        setBook(bookId, true);
    }

    /**
     * Sets the current book by ID, always reloading chapters from storage,
     * and refreshes the table with optional selection preservation.
     *
     * @param bookId             The ID of the book to load.
     * @param preserveSelection  If true, preserves current selection where possible.
     */
    public void setBook(long bookId, boolean preserveSelection) {
        // Always reload the chapter array from persistent storage
        this.currentBookId = bookId;

        JSONObject bookObj = Library.getBookData(bookId);
        if (bookObj != null) {
            currentChapters = bookObj.optJSONArray("chapters");
            if (currentChapters == null) {
                currentChapters = new JSONArray();
            } else {
                String author = bookObj.optString("author", "Unknown Author");
                String bookName = bookObj.optString("name", "Unknown Book");
                for (int i = 0; i < currentChapters.length(); i++) {
                    JSONObject chapter = currentChapters.getJSONObject(i);
                    if (!chapter.has("author")) chapter.put("author", author);
                    if (!chapter.has("bookName")) chapter.put("bookName", bookName);
                }
            }
        } else {
            currentChapters = new JSONArray();
        }

        // Refresh the table view with freshly loaded data
        refreshTable(preserveSelection);
    }


    public void clearBook() {
        currentBookId = 0;
        currentChapters = new JSONArray();
        refreshTable(true);
    }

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

    public JTable getTable() {
        return table;
    }

    public void purgeSelectedChapters() {
        forEachSelectedChapterWithProgress(chapter -> {
             updateChapterAttribute(chapter, "html", "");
        });
        Library.updateStatus(currentBookId);
        refreshTable();
        ((RoyalRip) SwingUtilities.getWindowAncestor(this))
                .getBooksPanel().refreshBooksPanel();
    }

    private void deleteSelectedChaptersHelper() {
        List<Integer> indicesToDelete = new ArrayList<>();
        int[] selectedRows = table.getSelectedRows();
        for (int viewRow : selectedRows) {
            int modelRow = table.convertRowIndexToModel(viewRow);
            if (modelRow < displayedChapterIndices.size() && currentChapters != null) {
                indicesToDelete.add(displayedChapterIndices.get(modelRow));
            }
        }
        indicesToDelete.sort((a, b) -> b - a);
        for (int idx : indicesToDelete) {
            JSONObject chapter = currentChapters.getJSONObject(idx);
            long bookId = (currentBookId != -1)
                          ? currentBookId
                          : (chapter.has("bookId") ? chapter.getLong("bookId") : -1);
            if (bookId != -1) {
                JSONArray chaptersArray = Library.loadBookChapters(bookId);
                String chapterUrl = chapter.optString("url", "");
                for (int i = chaptersArray.length() - 1; i >= 0; i--) {
                    JSONObject ch = chaptersArray.getJSONObject(i);
                    if (ch.optString("url", "").equals(chapterUrl)) {
                        chaptersArray.remove(i);
                    }
                }
                Library.saveBookChapters(bookId, chaptersArray);
            }
            currentChapters.remove(idx);
        }
    }

    public void deleteSelectedChapters() {
        int confirm = JOptionPane.showConfirmDialog(this,
                "Are you sure you want to delete the selected chapters?",
                "Confirm Deletion", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) return;

        // 1) Grab the JSON of what we're about to delete
        JSONArray deleted = getSelectedChapters();

        // 2) Actually remove them from disk
        deleteSelectedChaptersHelper();

        // 3) Update status (and thus chapter count metadata) for each affected book
        if (currentBookId == -1) {
            // merged mode → collect all distinct bookIds from deleted chapters
            Set<Long> bookIds = new HashSet<>();
            for (int i = 0; i < deleted.length(); i++) {
                JSONObject ch = deleted.getJSONObject(i);
                long bid = ch.optLong("bookId", -1);
                if (bid != -1) bookIds.add(bid);
            }
            for (Long bid : bookIds) {
                Library.updateStatus(bid);
            }
        } else {
            // single‐book mode
            Library.updateStatus(currentBookId);
        }

        // 4) Refresh both panes
        refreshTable();  // chapter list
        RoyalRip main = (RoyalRip) SwingUtilities.getWindowAncestor(this);
        main.getBooksPanel().refreshBooksPanel();
    }


    public void editSelectedChapter() {
        int[] selectedRows = table.getSelectedRows();
        if (selectedRows.length != 1) {
            JOptionPane.showMessageDialog(this,
                "Please select exactly one chapter to edit.",
                "Selection Error",
                JOptionPane.WARNING_MESSAGE);
            return;
        }
        int modelRow = table.convertRowIndexToModel(selectedRows[0]);
        if (modelRow >= displayedChapterIndices.size()) return;
        int actualIndex = displayedChapterIndices.get(modelRow);
        JSONObject chapter = currentChapters.getJSONObject(actualIndex);
        
        Window owner = SwingUtilities.getWindowAncestor(this);
        JDialog dialog;
        if (owner instanceof Frame) dialog = new JDialog((Frame) owner, "Edit Chapter", true);
        else if (owner instanceof Dialog) dialog = new JDialog((Dialog) owner, "Edit Chapter", true);
        else dialog = new JDialog((Frame) null, "Edit Chapter", true);
        
        dialog.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);

        gbc.gridx = 0; gbc.gridy = 0; gbc.anchor = GridBagConstraints.WEST;
        dialog.add(new JLabel("Title"), gbc);
        gbc.gridy++; dialog.add(new JLabel("URL"), gbc);
        gbc.gridy++; dialog.add(new JLabel("HTML Content"), gbc);
        gbc.gridy++; dialog.add(new JLabel("Read"), gbc);
        gbc.gridy++; dialog.add(new JLabel("Ignored"), gbc);

        gbc.gridx = 1; gbc.gridy = 0; gbc.fill = GridBagConstraints.HORIZONTAL;
        JTextField titleField = new JTextField(chapter.optString("title", "")); dialog.add(titleField, gbc);
        gbc.gridy++; JTextField urlField = new JTextField(chapter.optString("url", "")); dialog.add(urlField, gbc);
        gbc.gridy++; gbc.fill = GridBagConstraints.BOTH; gbc.weighty = 1;
        JTextArea htmlTextArea = new JTextArea(chapter.optString("html", ""), 25, 80); htmlTextArea.setLineWrap(true); htmlTextArea.setWrapStyleWord(true);
        dialog.add(new JScrollPane(htmlTextArea), gbc);
        gbc.weighty = 0; gbc.fill = GridBagConstraints.NONE;
        gbc.gridy++; JCheckBox readCheckBox = new JCheckBox("", chapter.optBoolean("read", false)); dialog.add(readCheckBox, gbc);
        gbc.gridy++; JCheckBox ignoredCheckBox = new JCheckBox("", chapter.optBoolean("ignored", false)); dialog.add(ignoredCheckBox, gbc);

        gbc.gridy++; gbc.gridwidth = 2; gbc.anchor = GridBagConstraints.CENTER;
        JPanel buttonPanel = new JPanel(); JButton okButton = new JButton("OK"), cancelButton = new JButton("Cancel"); buttonPanel.add(okButton); buttonPanel.add(cancelButton);
        dialog.add(buttonPanel, gbc);
        
        okButton.addActionListener(e -> {
            chapter.put("title", titleField.getText());
            chapter.put("url", urlField.getText());
            chapter.put("html", htmlTextArea.getText());
            chapter.put("read", readCheckBox.isSelected());
            chapter.put("ignored", ignoredCheckBox.isSelected());
            updateCurrentChaptersInLibrary();
            Library.updateStatus(currentBookId);
            refreshTable();
            ((RoyalRip) SwingUtilities.getWindowAncestor(this)).getBooksPanel().refreshBooksPanel();
            dialog.dispose();
        });

        cancelButton.addActionListener(e -> dialog.dispose());
        dialog.pack(); dialog.setLocationRelativeTo(this); dialog.setVisible(true);
    }

    /**
     * Applies the given action to each selected chapter, showing a progress dialog.
     */
    private void forEachSelectedChapterWithProgress(java.util.function.Consumer<JSONObject> chapterAction) {
        int[] rows = table.getSelectedRows();
        if (rows.length == 0) {
            JOptionPane.showMessageDialog(this,
                "Please select at least one chapter.",
                "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        JDialog dlg = new JDialog(SwingUtilities.getWindowAncestor(this), "Processing Chapters", Dialog.ModalityType.APPLICATION_MODAL);
        JProgressBar pb = new JProgressBar(0, rows.length);
        pb.setStringPainted(true);
        JLabel lbl = new JLabel("Processing chapter 0 of " + rows.length, SwingConstants.CENTER);
        dlg.setLayout(new BorderLayout(5,5)); dlg.add(lbl, BorderLayout.NORTH); dlg.add(pb, BorderLayout.CENTER);
        dlg.setSize(300,100); dlg.setLocationRelativeTo(this);

        SwingWorker<Void,Integer> worker = new SwingWorker<Void,Integer>() {
            protected Void doInBackground() {
                for (int i = 0; i < rows.length; i++) {
                    int mr = table.convertRowIndexToModel(rows[i]);
                    if (mr < displayedChapterIndices.size()) {
                        JSONObject ch = currentChapters.getJSONObject(displayedChapterIndices.get(mr));
                        chapterAction.accept(ch);
                    }
                    publish(i+1);
                    try { Thread.sleep(50); } catch (InterruptedException ignored) {}
                }
                return null;
            }
            protected void process(List<Integer> chunks) {
                int v = chunks.get(chunks.size()-1);
                lbl.setText("Processing chapter " + v + " of " + rows.length);
                pb.setValue(v);
            }
            protected void done() { dlg.dispose(); }
        };
        worker.execute(); dlg.setVisible(true);
    }

    /**
     * Updates the given chapter attribute both in memory and persistent storage.
     */
    private void updateChapterAttribute(JSONObject chapter, String attributeName, Object value) {
        chapter.put(attributeName, value);
        long bookId = (currentBookId != -1) ? currentBookId : chapter.optLong("bookId", -1);
        if (bookId != -1) {
            JSONArray arr = Library.loadBookChapters(bookId);
            String url = chapter.optString("url", "");
            for (int i = 0; i < arr.length(); i++) {
                JSONObject ch = arr.getJSONObject(i);
                if (ch.optString("url","").equals(url)) ch.put(attributeName, value);
            }
            Library.saveBookChapters(bookId, arr);
        }
    }

    /**
     * Loads chapters from one or multiple books.
     */
    public void loadChaptersFromBooks(List<Library.Book> books) {
    	Debug.debug();
        if (books.size() == 1) {
            // Single book: load normally
            setBook(books.get(0).id);
            return;
        }
        // Multiple books: merge chapters
        JSONArray mergedChapters = new JSONArray();
        for (Library.Book book : books) {
            JSONArray chapters = Library.loadBookChapters(book.id);
            for (int i = 0; i < chapters.length(); i++) {
                JSONObject chapter = chapters.getJSONObject(i);
                chapter.put("bookId", book.id);
                chapter.put("bookName", book.name);
                chapter.put("author", book.author);
                mergedChapters.put(chapter);
            }
        }
        this.currentChapters = mergedChapters;
        this.currentBookId = -1; // merged mode
        refreshTable(true);
    }
    
    /**
     * Opens the URL of each selected chapter in the default browser,
     * showing a progress dialog just like toggleReadButton does.
     */
    public void openSelectedChapterLinks() {
        forEachSelectedChapterWithProgress(chapter -> {
            String url = chapter.optString("url", "");
            if (!url.isEmpty()) {
                try {
                    Desktop.getDesktop().browse(new URI(url));
                    Thread.sleep(500);
                } catch (Exception ex) {
                    // report any failures immediately on the EDT
                    SwingUtilities.invokeLater(() ->
                        JOptionPane.showMessageDialog(
                            Chapters.this,
                            "Failed to open chapter link: " + ex.getMessage(),
                            "Error",
                            JOptionPane.ERROR_MESSAGE
                        )
                    );
                }
            }
        });
    }

}
