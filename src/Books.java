import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.net.URI;
import java.awt.Desktop;
import java.io.*;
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
    private String[] columnNames = {"Author", "Book", "Status", "Link", "Chapters"};
    private List<Library.Book> loadedBooks;
    // Cache computed row colors so the renderer doesn't do heavy work every time.
    private List<Color> rowColors = new ArrayList<>();
    // Transient set of book IDs that are currently downloading (this is not saved between sessions)
    private static Set<Long> downloadingBooks = new HashSet<>();

    public Books() {
        setLayout(new BorderLayout());

        // Top panel with buttons.
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2));
        JButton fetchAllBooksButton = new JButton("Fetch All Books");
        JButton fetchBookButton = new JButton("Fetch Book");

        fetchBookButton.addActionListener(e -> fetchSelectedBook());
        fetchAllBooksButton.addActionListener(e -> fetchAllBooks());
        topPanel.add(fetchAllBooksButton);
        topPanel.add(fetchBookButton);
        add(topPanel, BorderLayout.NORTH);

        // Create table model and table.
        tableModel = new DefaultTableModel(columnNames, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = new JTable(tableModel);
        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        // Allow column resizing.
        table.setAutoResizeMode(JTable.AUTO_RESIZE_SUBSEQUENT_COLUMNS);

        // Mouse listener for clickable "Link" column.
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int viewRow = table.rowAtPoint(e.getPoint());
                int viewCol = table.columnAtPoint(e.getPoint());
                if (viewRow >= 0 && viewCol == 3) {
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
        // (The renderer will use the precomputed rowColors list.)
        CustomBookCellRenderer renderer = new CustomBookCellRenderer();
        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(renderer);
        }

        // Load saved column widths once.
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

    // Refresh the table data and precompute row colors.
    // Library.loadBooks() is now updated to read only metadata from library.json.
    public void refreshTable() {
        loadedBooks = Library.loadBooks();
        System.out.println("Loaded books: " + loadedBooks.size());
        tableModel.setRowCount(0);
        rowColors.clear();
        // Load banned phrases once.
        List<String> banned = loadBannedPhrases();

        for (Library.Book book : loadedBooks) {
            String status = book.getStatus();
            if (allNonIgnoredChaptersContainBanned(book, banned)) {
                status += "🚫";
            }
            // Append the download marker if this book is currently downloading.
            if (downloadingBooks.contains(book.id)) {
                status += "📥";
            }
            tableModel.addRow(new Object[]{book.author, book.name, status, "🔗", book.getChapterCount()});
            // Compute the row color for this book.
            boolean hasBanned = checkBookHasBanned(book, banned);
            boolean fetched = checkBookFetched(book);
            Color bg;
            if (!hasBanned) {
                bg = Color.ORANGE;
            } else if (book.complete && fetched) {
                bg = Color.LIGHT_GRAY;
            } else if (fetched) {
                bg = Color.GREEN;
            } else {
                bg = Color.RED;
            }
            rowColors.add(bg);
        }
        tableModel.fireTableDataChanged();

        // Reapply custom renderer.
        CustomBookCellRenderer renderer = new CustomBookCellRenderer();
        for (int i = 0; i < table.getColumnCount(); i++) {
            table.getColumnModel().getColumn(i).setCellRenderer(renderer);
        }

        TableRowSorter<TableModel> sorter = new TableRowSorter<>(table.getModel());
        sorter.setSortKeys(Arrays.asList(new RowSorter.SortKey(2, SortOrder.ASCENDING)));
        table.setRowSorter(sorter);

        // Do not reload saved widths here to preserve user resizing.
    }

    // Load banned phrases from file once.
    private List<String> loadBannedPhrases() {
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
        return banned;
    }

    // Check if all non-ignored chapters contain banned phrases using preloaded banned list.
    private boolean allNonIgnoredChaptersContainBanned(Library.Book book, List<String> banned) {
        JSONObject bookObj = Library.getBookData(book.id);
        if (bookObj == null) return false;
        JSONArray chapters = bookObj.optJSONArray("chapters");
        if (chapters == null) return false;
        boolean foundNonIgnored = false;
        for (int i = 0; i < chapters.length(); i++) {
            JSONObject chapter = chapters.getJSONObject(i);
            if (chapter.optBoolean("ignored", false)) continue;
            foundNonIgnored = true;
            String html = chapter.optString("html", "").toLowerCase();
            boolean containsBanned = false;
            for (String phrase : banned) {
                if (!phrase.isEmpty() && html.contains(phrase.toLowerCase())) {
                    containsBanned = true;
                    break;
                }
            }
            if (!containsBanned) return false;
        }
        return foundNonIgnored;
    }

    // Check if the book has any banned phrases.
    private boolean checkBookHasBanned(Library.Book book, List<String> banned) {
        JSONObject bookObj = Library.getBookData(book.id);
        if (bookObj == null) return false;
        JSONArray chapters = bookObj.optJSONArray("chapters");
        if (chapters == null) return false;
        for (int i = 0; i < chapters.length(); i++) {
            JSONObject chapter = chapters.getJSONObject(i);
            if (chapter.optBoolean("ignored", false)) continue;
            String html = chapter.optString("html", "").toLowerCase();
            for (String phrase : banned) {
                if (!phrase.isEmpty() && html.contains(phrase.toLowerCase())) {
                    return true;
                }
            }
        }
        return false;
    }

    // Check if all chapters have been fetched (non-empty HTML).
    private boolean checkBookFetched(Library.Book book) {
        JSONObject bookObj = Library.getBookData(book.id);
        if (bookObj == null) return false;
        JSONArray chapters = bookObj.optJSONArray("chapters");
        if (chapters == null || chapters.length() == 0) return false;
        for (int i = 0; i < chapters.length(); i++) {
            JSONObject chapter = chapters.getJSONObject(i);
            if (chapter.optString("html", "").trim().isEmpty()) return false;
        }
        return true;
    }

    // Custom cell renderer that uses the precomputed rowColors.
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
            // Center align columns 2, 3, and 4. Left align others.
            if (column == 2 || column == 3 || column == 4) {
                setHorizontalAlignment(JLabel.CENTER);
            } else {
                setHorizontalAlignment(JLabel.LEFT);
            }
            return c;
        }
    }

    // Fetch the selected book.
    public void fetchSelectedBook() {
        int selectedRow = table.getSelectedRow();
        if (selectedRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a book to fetch.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int modelRow = table.convertRowIndexToModel(selectedRow);
        Library.Book book = loadedBooks.get(modelRow);
        // Get the current chapter count for the book.
        JSONObject bookObjBefore = Library.getBookData(book.id);
        int chaptersBefore = (bookObjBefore != null && bookObjBefore.optJSONArray("chapters") != null)
                               ? bookObjBefore.optJSONArray("chapters").length() : 0;
        refreshTable();
        SwingWorker<String, Void> worker = new SwingWorker<String, Void>() {
            protected String doInBackground() throws Exception {
                System.out.println("Fetching book: " + book.url);
                String result = LibraryFetcher.fetchData(book.id);
                if (result.startsWith("Error"))
                    throw new Exception(result);
                return result;
            }
            protected void done() {
                try {
                    get();
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(Books.this, "Error fetching book: " + ex.getMessage(),
                            "Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                // Update the individual book file and metadata.
                Library.updateBookData(book.id);
                // Check if new chapters were added.
                JSONObject bookObjAfter = Library.getBookData(book.id);
                int chaptersAfter = (bookObjAfter != null && bookObjAfter.optJSONArray("chapters") != null)
                                    ? bookObjAfter.optJSONArray("chapters").length() : 0;
                if (chaptersAfter > chaptersBefore) {
                    // Only add the marker if new chapters were added.
                    downloadingBooks.add(book.id);
                }
                refreshTable();
                if (Settings.fetchChaptersAuto) {
                    fetchChaptersAutomatically(book);
                }
            }
        };
        worker.execute();
    }

    // Bulk fetch all books.
    public void fetchAllBooks() {
        loadedBooks = Library.loadBooks();
        List<Library.Book> booksToFetch = new ArrayList<>();
        for (Library.Book book : loadedBooks) {
            if (!book.complete) {
                booksToFetch.add(book);
            }
        }
        final int totalBooks = booksToFetch.size();
        final JDialog progressDialog = new JDialog(SwingUtilities.getWindowAncestor(this),
                "Fetching All Books and Chapters", Dialog.ModalityType.APPLICATION_MODAL);
        progressDialog.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5,5,5,5);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        gbc.gridx = 0; gbc.gridy = 0;
        final JLabel overallLabel = new JLabel("Books: 0 of " + totalBooks);
        progressDialog.add(overallLabel, gbc);
        gbc.gridx = 0; gbc.gridy = 1;
        final JProgressBar overallBar = new JProgressBar(0, totalBooks);
        overallBar.setStringPainted(true);
        progressDialog.add(overallBar, gbc);

        gbc.gridx = 0; gbc.gridy = 2;
        final JLabel chapterLabel = new JLabel("Chapters: 0 of 0");
        progressDialog.add(chapterLabel, gbc);
        gbc.gridx = 0; gbc.gridy = 3;
        final JProgressBar chapterBar = new JProgressBar(0, 1);
        chapterBar.setStringPainted(true);
        progressDialog.add(chapterBar, gbc);

        gbc.gridx = 0; gbc.gridy = 4;
        JButton cancelButton = new JButton("Cancel");
        progressDialog.add(cancelButton, gbc);

        progressDialog.setPreferredSize(new Dimension(300,200));
        progressDialog.pack();
        progressDialog.setLocationRelativeTo(this);

        final boolean[] cancelled = {false};
        cancelButton.addActionListener(e -> cancelled[0] = true);

        SwingWorker<Void, Void> worker = new SwingWorker<Void, Void>() {
            protected Void doInBackground() throws Exception {
                for (int i = 0; i < totalBooks; i++) {
                    if (cancelled[0])
                        break;
                    Library.Book book = booksToFetch.get(i);
                    final int bookIndex = i;
                    SwingUtilities.invokeLater(() -> {
                        overallLabel.setText("Books: " + (bookIndex + 1) + " of " + totalBooks);
                        overallBar.setValue(bookIndex + 1);
                    });
                    // Get the current chapter count before fetching.
                    JSONObject bookObjBefore = Library.getBookData(book.id);
                    int chaptersBefore = (bookObjBefore != null && bookObjBefore.optJSONArray("chapters") != null)
                                           ? bookObjBefore.optJSONArray("chapters").length() : 0;
                    String result = LibraryFetcher.fetchData(book.id);
                    if (result.startsWith("Error"))
                        throw new Exception("Error fetching book " + book.name + ": " + result);
                    // Update the individual book file and metadata.
                    Library.updateBookData(book.id);
                    // Only add the marker if new chapters were added.
                    JSONObject bookObjAfter = Library.getBookData(book.id);
                    int chaptersAfter = (bookObjAfter != null && bookObjAfter.optJSONArray("chapters") != null)
                                          ? bookObjAfter.optJSONArray("chapters").length() : 0;
                    if (chaptersAfter > chaptersBefore) {
                        downloadingBooks.add(book.id);
                    }
                    if (Settings.fetchChaptersAuto) {
                        JSONObject bookObj = Library.getBookData(book.id);
                        if (bookObj != null) {
                            JSONArray chapters = bookObj.optJSONArray("chapters");
                            if (chapters == null)
                                chapters = new JSONArray();
                            int chaptersToFetch = 0;
                            for (int j = 0; j < chapters.length(); j++) {
                                JSONObject ch = chapters.getJSONObject(j);
                                if (!ch.optBoolean("ignored", false) && ch.optString("html", "").trim().isEmpty()) {
                                    chaptersToFetch++;
                                }
                            }
                            final int totalChapters = chaptersToFetch;
                            SwingUtilities.invokeLater(() -> {
                                chapterBar.setMaximum(totalChapters);
                                chapterBar.setValue(0);
                                chapterLabel.setText("Chapters: 0 of " + totalChapters);
                            });
                            int chapterFetched = 0;
                            for (int j = 0; j < chapters.length(); j++) {
                                if (cancelled[0])
                                    break;
                                JSONObject ch = chapters.getJSONObject(j);
                                if (!ch.optBoolean("ignored", false) && ch.optString("html", "").trim().isEmpty()) {
                                    LibraryFetcher.fetchChapterContent(book.id, ch.optString("url", ""));
                                    chapterFetched++;
                                    final int chapFetchedFinal = chapterFetched;
                                    SwingUtilities.invokeLater(() -> {
                                        chapterBar.setValue(chapFetchedFinal);
                                        chapterLabel.setText("Chapters: " + chapFetchedFinal + " of " + totalChapters);
                                    });
                                    Thread.sleep(Settings.fetchDelay);
                                }
                            }
                        }
                    }
                    Thread.sleep(Settings.fetchDelay);
                }
                return null;
            }
            protected void done() {
                progressDialog.dispose();
                try {
                    get();
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(Books.this, "Error fetching all books: " + ex.getMessage(),
                            "Error", JOptionPane.ERROR_MESSAGE);
                }
                refreshTable();
            }
        };
        worker.execute();
        progressDialog.setVisible(true);
    }

    // Helper method to automatically fetch chapters for a given book.
    private void fetchChaptersAutomatically(Library.Book book) {
        JSONObject bookObj = Library.getBookData(book.id);
        if (bookObj == null)
            return;
        JSONArray chapters = bookObj.optJSONArray("chapters");
        if (chapters == null)
            return;
        int count = 0;
        for (int j = 0; j < chapters.length(); j++) {
            JSONObject ch = chapters.getJSONObject(j);
            if (!ch.optBoolean("ignored", false) && ch.optString("html", "").trim().isEmpty()) {
                count++;
            }
        }
        if (count == 0)
            return;
        final int totalChapters = count;

        JDialog progressDialog = new JDialog(SwingUtilities.getWindowAncestor(this), "Fetching Chapters for " + book.name, Dialog.ModalityType.APPLICATION_MODAL);
        progressDialog.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5,5,5,5);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.gridx = 0; gbc.gridy = 0;
        JLabel chapterLabel = new JLabel("Fetching chapters: 0 of " + totalChapters);
        progressDialog.add(chapterLabel, gbc);
        gbc.gridx = 0; gbc.gridy = 1;
        JProgressBar chapterBar = new JProgressBar(0, totalChapters);
        chapterBar.setStringPainted(true);
        progressDialog.add(chapterBar, gbc);
        gbc.gridx = 0; gbc.gridy = 2;
        JButton cancelButton = new JButton("Cancel");
        progressDialog.add(cancelButton, gbc);
        progressDialog.setPreferredSize(new Dimension(300,200));
        progressDialog.pack();
        progressDialog.setLocationRelativeTo(this);

        final boolean[] cancelled = {false};
        cancelButton.addActionListener(e -> cancelled[0] = true);

        SwingWorker<Void, Integer> chapterWorker = new SwingWorker<Void, Integer>() {
            protected Void doInBackground() throws Exception {
                int chapterFetched = 0;
                for (int j = 0; j < chapters.length(); j++) {
                    if (cancelled[0])
                        break;
                    JSONObject ch = chapters.getJSONObject(j);
                    if (!ch.optBoolean("ignored", false) && ch.optString("html", "").trim().isEmpty()) {
                        LibraryFetcher.fetchChapterContent(book.id, ch.optString("url", ""));
                        chapterFetched++;
                        publish(chapterFetched);
                        Thread.sleep(Settings.fetchDelay);
                    }
                }
                return null;
            }
            protected void process(java.util.List<Integer> chunks) {
                int progress = chunks.get(chunks.size() - 1);
                chapterBar.setValue(progress);
                chapterLabel.setText("Fetching chapters: " + progress + " of " + totalChapters);
            }
            protected void done() {
                progressDialog.dispose();
                refreshTable();
            }
        };
        chapterWorker.execute();
        progressDialog.setVisible(true);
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
        int selectedRow = table.getSelectedRow();
        if (selectedRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a book to remove.", "No Selection", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int modelRow = table.convertRowIndexToModel(selectedRow);
        Library.Book selectedBook = loadedBooks.get(modelRow);
        int confirm = JOptionPane.showConfirmDialog(this, "Are you sure you want to remove the selected book?",
                "Confirm Remove", JOptionPane.YES_NO_OPTION);
        if (confirm == JOptionPane.YES_OPTION) {
            Library.removeBook(selectedBook.id);
            refreshTable();
        }
    }

    public static void showAddBookDialog(Component parent, Books booksPanel) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), "Add Book", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setLayout(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        // Declare fields referenced in multiple places.
        final JTextField titleField = new JTextField(20);
        final JTextField authorField = new JTextField(20);

        // Row 0: URL (with overridden paste() method)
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
                            return urlfetch.fetchTitleAndAuthor(url);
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

        // Row 1: Title
        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.weightx = 0;
        JLabel titleLabel = new JLabel("Title:");
        dialog.add(titleLabel, gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        dialog.add(titleField, gbc);

        // Row 2: Author
        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.weightx = 0;
        JLabel authorLabel = new JLabel("Author:");
        dialog.add(authorLabel, gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        dialog.add(authorField, gbc);

        // Row 3: Complete
        gbc.gridx = 0;
        gbc.gridy = 3;
        gbc.weightx = 0;
        JLabel completeLabel = new JLabel("Complete:");
        dialog.add(completeLabel, gbc);
        gbc.gridx = 1;
        gbc.weightx = 1.0;
        JCheckBox completeCheckBox = new JCheckBox();
        dialog.add(completeCheckBox, gbc);

        // Row 4: Buttons (only "Add" and "Cancel")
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

        // Action listener for the add button.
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
        // Place the cursor in the URL field when the dialog opens.
        SwingUtilities.invokeLater(() -> urlField.requestFocusInWindow());
        dialog.setVisible(true);
    }

    public static void showEditBookDialog(Window parent, Books booksPanel, Library.Book selectedBook) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), "Edit Book", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setLayout(new GridLayout(5,2,5,5));
        JLabel titleLabel = new JLabel("Title:");
        JTextField titleField = new JTextField(selectedBook.name);
        JLabel urlLabel = new JLabel("URL:");
        JTextField urlField = new JTextField(selectedBook.url);
        JLabel authorLabel = new JLabel("Author:");
        JTextField authorField = new JTextField(selectedBook.author);
        JLabel completeLabel = new JLabel("Complete:");
        JCheckBox completeCheckBox = new JCheckBox();
        completeCheckBox.setSelected(selectedBook.complete);
        JButton saveButton = new JButton("Save");
        JButton cancelButton = new JButton("Cancel");
        dialog.add(titleLabel);
        dialog.add(titleField);
        dialog.add(urlLabel);
        dialog.add(urlField);
        dialog.add(authorLabel);
        dialog.add(authorField);
        dialog.add(completeLabel);
        dialog.add(completeCheckBox);
        dialog.add(saveButton);
        dialog.add(cancelButton);
        saveButton.addActionListener(e -> {
            String title = titleField.getText().trim();
            String url = urlField.getText().trim();
            String author = authorField.getText().trim();
            boolean complete = completeCheckBox.isSelected();
            if (title.isEmpty() || url.isEmpty()) {
                JOptionPane.showMessageDialog(dialog, "Title and URL cannot be empty.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            Library.editBook(selectedBook.id, title, url, author, complete);
            booksPanel.refreshTable();
            dialog.dispose();
        });
        cancelButton.addActionListener(e -> dialog.dispose());
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }

    public static void showStatusHelpDialog(RoyalRip parent) {
        String helpText = "Status Colors:\n" +
                          "Orange: No banned phrases\n" +
                          "Light Gray: Completed and Fetched\n" +
                          "Green: Fetched\n" +
                          "Red: Not fetched";
        JOptionPane.showMessageDialog(parent, helpText, "Status Help", JOptionPane.INFORMATION_MESSAGE);
    }
}
