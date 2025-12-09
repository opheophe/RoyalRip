import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.net.URI;
import java.awt.Desktop;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONObject;

public class Books extends JPanel {

    private JTable table;
    private DefaultTableModel tableModel;
    // Define six columns—column 6 ("ID") holds the unique book identifier.
    // This column will be hidden from view but remains in the model.
    private String[] columnNames = {"Author", "Book", "Status", "Link", "Chapters", "ID"};
    private List<Library.Book> loadedBooks;
    // Cache computed row background colors.
    private List<Color> rowColors = new ArrayList<>();
    // Transient set of book IDs that are currently downloading.
    private static Set<Long> downloadingBooks = new HashSet<>();

    public Books() {
        setLayout(new BorderLayout());

        // Top panel with buttons.
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2));
        JButton fetchAllBooksButton = new JButton("Fetch All");
        JButton fetchBookButton = new JButton("Fetch Selected");
        JButton moveUpButton = new JButton("↑");
        JButton moveDownButton = new JButton("↓");

        fetchBookButton.addActionListener(e -> fetchSelectedBook());
        fetchAllBooksButton.addActionListener(e -> fetchAllBooks());

        // Action listener for Move Up button.
        moveUpButton.addActionListener(e -> {
            int selectedRow = table.getSelectedRow();
            if (selectedRow < 0) {
                JOptionPane.showMessageDialog(Books.this, "Please select a book to move.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int modelRow = table.convertRowIndexToModel(selectedRow);
            if (modelRow == 0) return; // Already at the top.

            Library.Book currentBook = loadedBooks.get(modelRow);
            Library.Book aboveBook = loadedBooks.get(modelRow - 1);

            // Load the JSON array representing the library.
            JSONArray indexArray = Library.loadBookDataArray();
            int indexCurrent = -1, indexAbove = -1;
            for (int i = 0; i < indexArray.length(); i++) {
                JSONObject obj = indexArray.getJSONObject(i);
                long id = obj.optLong("id", 0);
                if (id == currentBook.id) {
                    indexCurrent = i;
                }
                if (id == aboveBook.id) {
                    indexAbove = i;
                }
            }
            if (indexCurrent != -1 && indexAbove != -1) {
                JSONObject temp = indexArray.getJSONObject(indexAbove);
                indexArray.put(indexAbove, indexArray.getJSONObject(indexCurrent));
                indexArray.put(indexCurrent, temp);
                Library.saveBookData(indexArray);
            }
            // Refresh table and force selection of the moved book.
            refreshTable(currentBook.id);
            table.requestFocusInWindow();
        });

        // Action listener for Move Down button.
        moveDownButton.addActionListener(e -> {
            int selectedRow = table.getSelectedRow();
            if (selectedRow < 0) {
                JOptionPane.showMessageDialog(Books.this, "Please select a book to move.", "No Selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int modelRow = table.convertRowIndexToModel(selectedRow);
            if (modelRow >= loadedBooks.size() - 1) return; // Already at the bottom.

            Library.Book currentBook = loadedBooks.get(modelRow);
            Library.Book belowBook = loadedBooks.get(modelRow + 1);

            JSONArray indexArray = Library.loadBookDataArray();
            int indexCurrent = -1, indexBelow = -1;
            for (int i = 0; i < indexArray.length(); i++) {
                JSONObject obj = indexArray.getJSONObject(i);
                long id = obj.optLong("id", 0);
                if (id == currentBook.id) {
                    indexCurrent = i;
                }
                if (id == belowBook.id) {
                    indexBelow = i;
                }
            }
            if (indexCurrent != -1 && indexBelow != -1) {
                JSONObject temp = indexArray.getJSONObject(indexBelow);
                indexArray.put(indexBelow, indexArray.getJSONObject(indexCurrent));
                indexArray.put(indexCurrent, temp);
                Library.saveBookData(indexArray);
            }
            // Refresh table and force selection of the moved book.
            refreshTable(currentBook.id);
            table.requestFocusInWindow();
        });

        topPanel.add(fetchAllBooksButton);
        topPanel.add(fetchBookButton);
        topPanel.add(moveUpButton);
        topPanel.add(moveDownButton);
        add(topPanel, BorderLayout.NORTH);

        // Initialize the table model with six columns.
        tableModel = new DefaultTableModel(columnNames, 0) {
            @Override 
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = new JTable(tableModel);
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);

        // Instead of removing the "ID" column from the model, hide it by setting its width to zero.
        hideIdColumn();

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
            	Debug.debug();
                int viewRow = table.rowAtPoint(e.getPoint());
                int viewCol = table.columnAtPoint(e.getPoint());
                if (viewRow >= 0 && viewCol == 3) {  // "Link" column.
                    int modelRow = table.convertRowIndexToModel(viewRow);
                    if (loadedBooks != null && modelRow < loadedBooks.size()) {
                        Library.Book book = loadedBooks.get(modelRow);
                        try {
                            Desktop.getDesktop().browse(new URI(book.url));
                        } catch (Exception ex) {
                            JOptionPane.showMessageDialog(Books.this,
                                    "Failed to open link: " + ex.getMessage(),
                                    "Error", JOptionPane.ERROR_MESSAGE);
                        }
                    }
                }
            }
        });

        // Apply custom cell renderer for row coloring.
        CustomBookCellRenderer renderer = new CustomBookCellRenderer();
        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(renderer);
        }

        // Load saved column widths.
        Settings.loadLibraryTableSettings(table);
        table.getColumnModel().addColumnModelListener(new TableColumnModelListener() {
            public void columnMarginChanged(ChangeEvent e) {
                Settings.saveLibraryTableSettings(table);
            }
            public void columnAdded(TableColumnModelEvent e) {}
            public void columnRemoved(TableColumnModelEvent e) {}
            public void columnMoved(TableColumnModelEvent e) {}
            public void columnSelectionChanged(ListSelectionEvent e) {}
        });

        // Add selection listener to update the Chapters panel.
        table.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent e) {
            	Debug.debug();
                if (!e.getValueIsAdjusting()) {
                    int[] selectedRows = table.getSelectedRows();
                    List<Library.Book> selectedBooks = new ArrayList<>();
                    for (int viewRow : selectedRows) {
                        int modelRow = table.convertRowIndexToModel(viewRow);
                        selectedBooks.add(loadedBooks.get(modelRow));
                    }
                    RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Books.this);
                    if (!selectedBooks.isEmpty()) {
                        mainFrame.getChaptersPanel().loadChaptersFromBooks(selectedBooks);
                    }
                }
            }
        });

        refreshTable();
        JScrollPane scrollPane = new JScrollPane(table);
        add(scrollPane, BorderLayout.CENTER);
    }

    public JTable getTable() {
        return table;
    }

    public List<Library.Book> getLoadedBooks() {
        return loadedBooks;
    }

    /**
     * Private helper that reloads books, repopulates the table (with formatting and a hidden ID column),
     * and then reapplies selection based on the provided list of book IDs.
     *
     * @param selectedBookIds A list of book IDs to reselect after refresh.
     */
    private void refreshTableInternal(List<Long> selectedBookIds) {
        SwingUtilities.invokeLater(() -> {
            // Reload the books from persistent storage.
            loadedBooks = Library.loadBooks();
            tableModel.setRowCount(0);
            rowColors.clear();

            // Populate the table model with each book's data (including the hidden ID).
            for (Library.Book book : loadedBooks) {
                String status = book.getStatus();
                // Append a download icon if the book is currently downloading.
                if (downloadingBooks.contains(book.id)) {
                    if (status.toLowerCase().startsWith("<html>") && status.toLowerCase().endsWith("</html>")) {
                        status = status.substring(0, status.length() - 7)
                                + "<span style='color: blue;'>📥</span>"
                                + "</html>";
                    } else {
                        status += "<span style='color: blue;'>📥</span>";
                    }
                }
                // Add the row with the hidden ID in column index 5.
                tableModel.addRow(new Object[]{book.author, book.name, status, "🔗", book.getChapterCount(), book.id});

                // Compute row color based on status.
                Color bg;
                if (!status.contains("✔")) {
                    bg = Color.decode("#f4cccc");
                } else if (status.contains("📖")) {
                    bg = Color.decode("#d9ead3");
                } else {
                    bg = Color.decode("#ffffff");
                }
                rowColors.add(bg);
            }
            tableModel.fireTableDataChanged();

            // Hide the "ID" column in the view.
            hideIdColumn();

            // Reapply selection by reading the hidden ID from the table model.
            for (int i = 0; i < tableModel.getRowCount(); i++) {
                Long id = (Long) tableModel.getValueAt(i, 5);
                if (selectedBookIds.contains(id)) {
                    table.getSelectionModel().addSelectionInterval(i, i);
                }
            }
        });
    }

    /**
     * Public refresh method that preserves the current multi-selection.
     */
    public void refreshTable() {
        List<Long> selectedIds = new ArrayList<>();
        int[] selectedRows = table.getSelectedRows();
        // Capture selected book IDs from the model (using the hidden ID column).
        for (int viewRow : selectedRows) {
            int modelRow = table.convertRowIndexToModel(viewRow);
            if (modelRow >= 0 && modelRow < tableModel.getRowCount()) {
                Long id = (Long) tableModel.getValueAt(modelRow, 5);
                selectedIds.add(id);
            }
        }
        refreshTableInternal(selectedIds);
    }

    /**
     * Public refresh method that preserves a single selected book.
     *
     * @param selectedBookId The book ID that should remain selected.
     */
    public void refreshTable(long selectedBookId) {
        List<Long> selectedIds = new ArrayList<>();
        if (selectedBookId != -1) {
            selectedIds.add(selectedBookId);
        }
        refreshTableInternal(selectedIds);
    }

    /**
     * Hides the "ID" column (column index 5) from the JTable view by setting its width to zero.
     */
    private void hideIdColumn() {
        TableColumnModel columnModel = table.getColumnModel();
        if (columnModel.getColumnCount() > 5) {
            TableColumn idColumn = columnModel.getColumn(5);
            idColumn.setMinWidth(0);
            idColumn.setMaxWidth(0);
            idColumn.setPreferredWidth(0);
        }
    }

    // Custom cell renderer using the precomputed rowColors.
    private class CustomBookCellRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                boolean isSelected, boolean hasFocus, int row, int column) {
            Component c = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
            int modelRow = table.convertRowIndexToModel(row);
            if (rowColors != null && modelRow < rowColors.size()) {
                Color bg = rowColors.get(modelRow);
                if (isSelected) {
                    c.setBackground(table.getSelectionBackground());
                } else {
                    c.setBackground(bg);
                }
                c.setForeground(Color.BLACK);
            }
            if (column == 2 || column == 3 || column == 4) {
                setHorizontalAlignment(JLabel.CENTER);
            } else {
                setHorizontalAlignment(JLabel.LEFT);
            }
            return c;
        }
    }

    public void fetchBooks(List<Library.Book> booksToFetch) {
        final int totalBooks = booksToFetch.size();
        JDialog progressDialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Fetching Books", Dialog.ModalityType.APPLICATION_MODAL);
        progressDialog.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridx = 0;
        gbc.gridy = 0;
        JLabel booksLabel = new JLabel("Books: 0 of " + totalBooks);
        progressDialog.add(booksLabel, gbc);
        gbc.gridy = 1;
        JProgressBar booksBar = new JProgressBar(0, totalBooks);
        booksBar.setStringPainted(true);
        progressDialog.add(booksBar, gbc);
        final JLabel[] chaptersLabelRef = new JLabel[1];
        final JProgressBar[] chaptersBarRef = new JProgressBar[1];
        if (Settings.fetchChaptersAuto) {
            gbc.gridy = 2;
            chaptersLabelRef[0] = new JLabel("Chapters: 0 of 0");
            progressDialog.add(chaptersLabelRef[0], gbc);
            gbc.gridy = 3;
            chaptersBarRef[0] = new JProgressBar(0, 1);
            chaptersBarRef[0].setStringPainted(true);
            progressDialog.add(chaptersBarRef[0], gbc);
        }
        if (Settings.fetchChaptersAuto) {
            progressDialog.setPreferredSize(new Dimension(300, 200));
        } else {
            progressDialog.setPreferredSize(new Dimension(300, 130));
        }
        progressDialog.pack();
        progressDialog.setLocationRelativeTo(this);

        SwingWorker<Void, Void> worker = new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                int bookCounter = 0;
                for (Library.Book book : booksToFetch) {
                    bookCounter++;
                    final int currentBookIndex = bookCounter;
                    SwingUtilities.invokeLater(() -> {
                        booksLabel.setText("Books: " + currentBookIndex + " of " + totalBooks);
                        booksBar.setValue(currentBookIndex);
                    });
                    String result = LibraryFetcher.fetchData(book.id);
                    if (result.startsWith("Error")) {
                        System.err.println("Error fetching book " + book.name + ": " + result);
                    }
                    Library.updateBookData(book.id);

                    int chapterFetched = 0;
                    if (Settings.fetchChaptersAuto) {
                        JSONObject bookObj = Library.getBookData(book.id);
                        if (bookObj != null) {
                            JSONArray chapters = bookObj.optJSONArray("chapters");
                            if (chapters == null) {
                                chapters = new JSONArray();
                            }
                            int chaptersToFetch = 0;
                            for (int i = 0; i < chapters.length(); i++) {
                                JSONObject ch = chapters.getJSONObject(i);
                                if (!ch.optBoolean("ignored", false) && ch.optString("html", "").trim().isEmpty()) {
                                    chaptersToFetch++;
                                }
                            }
                            final int totalChapters = chaptersToFetch;
                            SwingUtilities.invokeLater(() -> {
                                if (chaptersLabelRef[0] != null) {
                                    chaptersLabelRef[0].setText("Chapters: 0 of " + totalChapters);
                                }
                                if (chaptersBarRef[0] != null) {
                                    chaptersBarRef[0].setMaximum(totalChapters);
                                    chaptersBarRef[0].setValue(0);
                                }
                            });
                            for (int i = 0; i < chapters.length(); i++) {
                                JSONObject ch = chapters.getJSONObject(i);
                                if (!ch.optBoolean("ignored", false) && ch.optString("html", "").trim().isEmpty()) {
                                    LibraryFetcher.fetchChapterContent(book.id, ch.optString("url", ""));
                                    chapterFetched++;
                                    final int fetchedCount = chapterFetched;
                                    SwingUtilities.invokeLater(() -> {
                                        if (chaptersLabelRef[0] != null) {
                                            chaptersLabelRef[0].setText("Chapters: " + fetchedCount + " of " + totalChapters);
                                        }
                                        if (chaptersBarRef[0] != null) {
                                            chaptersBarRef[0].setValue(fetchedCount);
                                        }
                                    });
                                    Thread.sleep(Settings.fetchDelay);
                                }
                            }
                        }
                    }
                    if (chapterFetched > 0) {
                        downloadingBooks.add(book.id);
                    }

                    Library.updateStatus(book.id);
                    SwingUtilities.invokeLater(() -> refreshTable());
                }
                return null;
            }

            @Override
            protected void done() {
                progressDialog.dispose();
                refreshTable();  // Books table

                // Re‑load chapters for whatever is selected (1 or N books)
                SwingUtilities.invokeLater(() -> {
                    RoyalRip mainFrame = (RoyalRip) SwingUtilities.getWindowAncestor(Books.this);

                    int[] selRows = table.getSelectedRows();
                    if (selRows.length == 0) {
                        // nothing selected → clear
                        mainFrame.getChaptersPanel().clearBook();
                        return;
                    }

                    List<Library.Book> selectedBooks = new ArrayList<>();
                    for (int viewRow : selRows) {
                        int modelRow = table.convertRowIndexToModel(viewRow);
                        selectedBooks.add(loadedBooks.get(modelRow));
                    }

                    // THIS single call handles both one‐book (calls setBook) and many‐books (merges)
                    mainFrame.getChaptersPanel().loadChaptersFromBooks(selectedBooks);
                });

                if (Settings.beep) Toolkit.getDefaultToolkit().beep();
            }

        };
        worker.execute();
        progressDialog.setVisible(true);
    }

    public void fetchSelectedBook() {
        int[] selectedRows = table.getSelectedRows();
        if (selectedRows.length == 0) {
            JOptionPane.showMessageDialog(this, "Please select at least one book to fetch.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        List<Library.Book> booksToFetch = new ArrayList<>();
        for (int viewRow : selectedRows) {
            int modelRow = table.convertRowIndexToModel(viewRow);
            booksToFetch.add(loadedBooks.get(modelRow));
        }
        fetchBooks(booksToFetch);
    }

    public void fetchAllBooks() {
        loadedBooks = Library.loadBooks();
        List<Library.Book> booksToFetch = new ArrayList<>();
        for (Library.Book book : loadedBooks) {
            if (!book.complete) {
                booksToFetch.add(book);
            }
        }
        fetchBooks(booksToFetch);
    }

    public void editSelectedBook() {
        int selectedRow = table.getSelectedRow();
        if (selectedRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a book to edit.", "No Selection", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int modelRow = table.convertRowIndexToModel(selectedRow);
        Library.Book selectedBook = loadedBooks.get(modelRow);
        showEditBookDialog(SwingUtilities.getWindowAncestor(this), this, selectedBook);
    }

    public void removeSelectedBook() {
        int[] selectedRows = table.getSelectedRows();
        if (selectedRows.length == 0) {
            JOptionPane.showMessageDialog(this, "Please select at least one book to remove.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }

        int confirm = JOptionPane.showConfirmDialog(this, "Are you sure you want to remove the selected book(s)?", "Confirm Removal", JOptionPane.YES_NO_OPTION);
        if (confirm != JOptionPane.YES_OPTION) {
            return;
        }

        int[] modelRows = new int[selectedRows.length];
        for (int i = 0; i < selectedRows.length; i++) {
            modelRows[i] = table.convertRowIndexToModel(selectedRows[i]);
        }
        Arrays.sort(modelRows);

        List<Long> removedIds = new ArrayList<>();
        for (int i = modelRows.length - 1; i >= 0; i--) {
            int modelRow = modelRows[i];
            Library.Book book = loadedBooks.get(modelRow);
            removedIds.add(book.id);
            loadedBooks.remove(modelRow);
        }

        JSONArray indexArray = Library.loadBookDataArray();
        for (int i = indexArray.length() - 1; i >= 0; i--) {
            JSONObject bookObj = indexArray.getJSONObject(i);
            long id = bookObj.optLong("id", 0);
            if (removedIds.contains(id)) {
                indexArray.remove(i);
            }
        }
        Library.saveBookData(indexArray);
        refreshTable();
    }

    public static void showAddBookDialog(Component parent, Books booksPanel) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), "Add Book", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        final JTextField titleField = new JTextField(20);
        final JTextField authorField = new JTextField(20);

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.weightx = 0;
        JLabel urlLabel = new JLabel("URL:");
        dialog.add(urlLabel, gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        final JTextField urlField = new JTextField(20) {
            @Override
            public void paste() {
                super.paste();
                SwingUtilities.invokeLater(() -> {
                    String url = getText().trim();
                    if (url.isEmpty()) return;
                    SwingWorker<String[], Void> worker = new SwingWorker<String[], Void>() {
                        @Override
                        protected String[] doInBackground() throws Exception {
                            return LibraryFetcher.fetchTitleAndAuthor(url);
                        }

                        @Override
                        protected void done() {
                            try {
                                String[] data = get();
                                if ("Error".equals(data[0])) {
                                    JOptionPane.showMessageDialog(dialog, "Failed to fetch data: " + data[1],
                                            "Error", JOptionPane.ERROR_MESSAGE);
                                } else {
                                    titleField.setText(data[0]);
                                    authorField.setText(data[1]);
                                }
                            } catch (Exception ex) {
                                JOptionPane.showMessageDialog(dialog, "Error: " + ex.getMessage(),
                                        "Error", JOptionPane.ERROR_MESSAGE);
                            }
                        }
                    };
                    worker.execute();
                });
            }
        };
        dialog.add(urlField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0;
        JLabel titleLabel = new JLabel("Title:");
        dialog.add(titleLabel, gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        dialog.add(titleField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.weightx = 0;
        JLabel authorLabel = new JLabel("Author:");
        dialog.add(authorLabel, gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        dialog.add(authorField, gbc);

        gbc.gridx = 0;
        gbc.gridy = 3;
        gbc.weightx = 0;
        JLabel completeLabel = new JLabel("Complete:");
        dialog.add(completeLabel, gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        JCheckBox completeCheckBox = new JCheckBox();
        dialog.add(completeCheckBox, gbc);

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton addButton = new JButton("Add");
        JButton cancelButton = new JButton("Cancel");
        buttonPanel.add(addButton);
        buttonPanel.add(cancelButton);
        gbc.gridx = 0;
        gbc.gridy = 4;
        gbc.gridwidth = 2;
        gbc.weightx = 1.0;
        dialog.add(buttonPanel, gbc);

        addButton.addActionListener(e -> {
            String title = titleField.getText().trim();
            String url = urlField.getText().trim();
            String author = authorField.getText().trim();
            boolean complete = completeCheckBox.isSelected();
            if (title.isEmpty() || url.isEmpty()) {
                JOptionPane.showMessageDialog(dialog, "Title and URL cannot be empty.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            Library.addBook(title, url, author, complete);
            booksPanel.refreshTable();
            dialog.dispose();
        });

        cancelButton.addActionListener(e -> dialog.dispose());
        dialog.setPreferredSize(new Dimension(500, 250));
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        SwingUtilities.invokeLater(() -> urlField.requestFocusInWindow());
        dialog.setVisible(true);
    }

    public static void showEditBookDialog(Window parent, Books booksPanel, Library.Book selectedBook) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), "Edit Book", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        int row = 0; // Initialize row counter

        // 1. JSON FILE PATH DISPLAY (NEW)
        String jsonFileName = "books/" + selectedBook.id + ".json";
        
        gbc.gridx = 0;
        gbc.gridy = row;
        dialog.add(new JLabel("JSON File:"), gbc);
        
        gbc.gridx = 1;
        gbc.gridy = row++;
        // Use a JLabel to display the filename
        JLabel jsonFileLabel = new JLabel(jsonFileName);
        // Style it to look like static data
        jsonFileLabel.setFont(jsonFileLabel.getFont().deriveFont(Font.ITALIC));
        dialog.add(jsonFileLabel, gbc);
        // --- End of NEW content ---
        
        // 2. Title Field
        final JTextField titleField = new JTextField(20);
        titleField.setText(selectedBook.name);
        
        gbc.gridx = 0;
        gbc.gridy = row;
        dialog.add(new JLabel("Title:"), gbc);

        gbc.gridx = 1;
        gbc.gridy = row++;
        dialog.add(titleField, gbc);

        // 3. Author Field
        final JTextField authorField = new JTextField(20);
        authorField.setText(selectedBook.author);
        
        gbc.gridx = 0;
        gbc.gridy = row;
        dialog.add(new JLabel("Author:"), gbc);

        gbc.gridx = 1;
        gbc.gridy = row++;
        dialog.add(authorField, gbc);

        // 4. URL Field
        final JTextField urlField = new JTextField(40);
        urlField.setText(selectedBook.url);
        
        gbc.gridx = 0;
        gbc.gridy = row;
        dialog.add(new JLabel("URL:"), gbc);

        gbc.gridx = 1;
        gbc.gridy = row++;
        dialog.add(urlField, gbc);

        // 5. Complete Checkbox
        final JCheckBox completeCheckbox = new JCheckBox("Mark as complete");
        completeCheckbox.setSelected(selectedBook.complete);
        
        gbc.gridx = 0;
        gbc.gridy = row++;
        gbc.gridwidth = 2; // Span across two columns
        dialog.add(completeCheckbox, gbc);
        
        // 6. Buttons
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton saveButton = new JButton("Save");
        JButton cancelButton = new JButton("Cancel");
        
        saveButton.addActionListener(e -> {
            String newTitle = titleField.getText().trim();
            String newAuthor = authorField.getText().trim();
            String newUrl = urlField.getText().trim();
            boolean newComplete = completeCheckbox.isSelected();
            
            if (newTitle.isEmpty() || newUrl.isEmpty()) {
                JOptionPane.showMessageDialog(dialog, "Title and URL cannot be empty.", "Input Error", JOptionPane.ERROR_MESSAGE);
                return;
            }

            // Save the updated book metadata in library.json
            Library.updateBookMetadata(selectedBook.id, newTitle, newAuthor, newUrl, newComplete);
            
            // Re‑sync status (which updates read/fetched flags and chapter count)
            Library.updateStatus(selectedBook.id);
            
            // Update the main books panel
            booksPanel.refreshTable(selectedBook.id);
            
            dialog.dispose();
        });

        cancelButton.addActionListener(e -> dialog.dispose());
        
        buttonPanel.add(saveButton);
        buttonPanel.add(cancelButton);
        
        gbc.gridx = 0;
        gbc.gridy = row++;
        gbc.gridwidth = 2;
        gbc.fill = GridBagConstraints.NONE;
        gbc.anchor = GridBagConstraints.EAST;
        dialog.add(buttonPanel, gbc);

        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        SwingUtilities.invokeLater(() -> titleField.requestFocusInWindow());
        dialog.setVisible(true);
    }

    public void syncAllBooks() {
        List<Library.Book> books = Library.loadBooks();
        for (Library.Book book : books) {
            Library.updateStatus(book.id);
        }
        refreshTable();
    }
    

    public void refreshBooksPanel() {
        List<Long> selectedIds = new ArrayList<>();
        int[] selectedRows = table.getSelectedRows();
        for (int viewRow : selectedRows) {
            int modelRow = table.convertRowIndexToModel(viewRow);
            if (modelRow >= 0 && modelRow < tableModel.getRowCount()) {
                // The "ID" is in column 5 (hidden)
                Long id = (Long) tableModel.getValueAt(modelRow, 5);
                selectedIds.add(id);
            }
        }
        // Call the internal refresh logic with the preserved selection.
        refreshTableInternal(selectedIds);
    }


    public static void showStatusHelpDialog(RoyalRip parent) {
        String helpText = "Status Colors:\n" +
                          "Orange: No banned phrases\n" +
                          "Light Gray: Completed and Fetched\n" +
                          "Green: Fetched\n" +
                          "Red: Not fetched";
        JOptionPane.showMessageDialog(parent, helpText, "Status Help", JOptionPane.INFORMATION_MESSAGE);
    }
    
    /**
     * Returns a list of the unique IDs of all currently selected books.
     */
    private List<Long> getSelectedBookIds() {
        List<Long> selectedIds = new ArrayList<>();
        int[] selectedRows = table.getSelectedRows();
        for (int viewRow : selectedRows) {
            int modelRow = table.convertRowIndexToModel(viewRow);
            if (modelRow >= 0 && modelRow < tableModel.getRowCount()) {
                // The "ID" is in column 5 (hidden)
                try {
                    Long id = (Long) tableModel.getValueAt(modelRow, 5);
                    if (id != null) {
                        selectedIds.add(id);
                    }
                } catch (ClassCastException e) {
                    System.err.println("Error casting book ID in table model: " + e.getMessage());
                }
            }
        }
        return selectedIds;
    }
    
    /**
     * Selects the row for the book with the given ID and scrolls to it.
     */
    public void selectBookById(long bookId) {
        for (int modelRow = 0; modelRow < tableModel.getRowCount(); modelRow++) {
            Long id = (Long) tableModel.getValueAt(modelRow, 5);
            if (id != null && id == bookId) {
                int viewRow = table.convertRowIndexToView(modelRow);
                if (viewRow != -1) {
                    table.getSelectionModel().clearSelection();
                    table.getSelectionModel().setSelectionInterval(viewRow, viewRow);
                    table.scrollRectToVisible(table.getCellRect(viewRow, 0, true));
                    return;
                }
            }
        }
    }

    /**
     * Clones the selected book. Shows a warning if more than one book is selected.
     */
    public void cloneSelectedBook() {
        List<Long> selectedBookIds = getSelectedBookIds();

        if (selectedBookIds.isEmpty()) {
            JOptionPane.showMessageDialog(this,
                    "Please select one book to clone.",
                    "Clone Book",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        if (selectedBookIds.size() > 1) {
            JOptionPane.showMessageDialog(this,
                    "Please select only ONE book to clone.",
                    "Clone Book Warning",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        long bookIdToClone = selectedBookIds.get(0);
        
        long newBookId = Library.cloneBook(bookIdToClone);

        if (newBookId != -1) {
            refreshTable(); // Refresh the table to show the new book
            selectBookById(newBookId); // Select the new clone
            JOptionPane.showMessageDialog(this,
                    "Book cloned successfully! The clone's name has been set to: 'Original Name - Clone'",
                    "Clone Book Success",
                    JOptionPane.INFORMATION_MESSAGE);
        } else {
            JOptionPane.showMessageDialog(this,
                    "Failed to clone the book. Check console output for errors.",
                    "Clone Book Error",
                    JOptionPane.ERROR_MESSAGE);
        }
    }
}
