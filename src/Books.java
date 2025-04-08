import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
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

        // Create table model and table.
        tableModel = new DefaultTableModel(columnNames, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = new JTable(tableModel);
        // Removed auto row sorter so that the natural order is preserved.
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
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

        // Add selection listener after table instantiation.
        table.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent e) {
                if (!e.getValueIsAdjusting()) {
                    int[] selectedRows = table.getSelectedRows();
                    List<Library.Book> selectedBooks = new ArrayList<Library.Book>();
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

    public void refreshTable(long selectedBookId) {
        SwingUtilities.invokeLater(() -> {
            loadedBooks = Library.loadBooks();
            tableModel.setRowCount(0);
            rowColors.clear();
            for (Library.Book book : loadedBooks) {
                String status = book.getStatus();
                boolean isDownloaded = downloadingBooks.contains(book.id);
                if (isDownloaded) {
                    if (status.toLowerCase().startsWith("<html>") && status.toLowerCase().endsWith("</html>")) {
                        // Insert the download symbol (with blue color) just before the closing </html> tag.
                        status = status.substring(0, status.length() - 7) 
                                 + "<span style='color: blue;'>📥</span>" 
                                 + "</html>";
                    } else {
                        status += "<span style='color: blue;'>📥</span>";
                    }
                }
                tableModel.addRow(new Object[]{book.author, book.name, status, "🔗", book.getChapterCount()});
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
            if (selectedBookId != -1) {
                for (int i = 0; i < loadedBooks.size(); i++) {
                    if (loadedBooks.get(i).id == selectedBookId) {
                        table.getSelectionModel().setSelectionInterval(i, i);
                        break;
                    }
                }
            } else {
                table.clearSelection();
            }
        });
    }




    // Default refreshTable method that clears any selection.
    public void refreshTable() {
        refreshTable(-1);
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
                    
                    // Only mark the book as updated if at least one chapter was downloaded.
                    if (chapterFetched > 0) {
                        System.out.println("DEBUG: Chapters downloaded for book ID " + book.id + ". Adding to downloadingBooks set.");
                        downloadingBooks.add(book.id);
                    } else {
                        System.out.println("DEBUG: No chapters downloaded for book ID " + book.id + ". Not adding to downloadingBooks set.");
                    }
                    
                    Library.updateStatus(book.id);
                    checkBookBannedPhrases(book);
                    
                    // Refresh the table immediately so the "📥" marker is visible.
                    SwingUtilities.invokeLater(() -> refreshTable());
                }
                return null;
            }

            @Override
            protected void done() {
                progressDialog.dispose();
                refreshTable();
                if (Settings.beep) {
                    Toolkit.getDefaultToolkit().beep();
                }
                // Print the final contents of downloadingBooks
                System.out.println("DEBUG: Final contents of downloadingBooks: " + downloadingBooks);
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
        
        // Convert view indices to model indices and sort them in ascending order
        int[] modelRows = new int[selectedRows.length];
        for (int i = 0; i < selectedRows.length; i++) {
            modelRows[i] = table.convertRowIndexToModel(selectedRows[i]);
        }
        Arrays.sort(modelRows);
        
        // Collect the IDs of books to remove and remove them from the loadedBooks list in reverse order
        List<Long> removedIds = new ArrayList<>();
        for (int i = modelRows.length - 1; i >= 0; i--) {
            int modelRow = modelRows[i];
            Library.Book book = loadedBooks.get(modelRow);
            removedIds.add(book.id);
            loadedBooks.remove(modelRow);
        }
        
        // Remove these books from the library JSON data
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

    // Function to check if all non-ignored chapters have banned phrases.
    public void checkBookBannedPhrases(Library.Book book) {
        JSONArray chapters = Library.loadBookChapters(book.id);
        int totalRelevantChapters = 0;
        int chaptersWithBanned = 0;
        for (int i = 0; i < chapters.length(); i++) {
            JSONObject chapter = chapters.getJSONObject(i);
            if (!chapter.optBoolean("ignored", false)) {
                totalRelevantChapters++;
                if (chapterContainsBanned(chapter)) {
                    chaptersWithBanned++;
                }
            }
        }
        boolean newBannedStatus = totalRelevantChapters > 0 && (chaptersWithBanned == totalRelevantChapters);
        if (book.bannedPhrases != newBannedStatus) {
            JSONArray indexArray = Library.loadBookDataArray();
            for (int i = 0; i < indexArray.length(); i++) {
                JSONObject bookObj = indexArray.getJSONObject(i);
                if (bookObj.optLong("id", 0) == book.id) {
                    bookObj.put("bannedPhrases", newBannedStatus);
                    break;
                }
            }
            Library.saveBookData(indexArray);
            refreshTable();
        }
    }

    // Helper method that checks if the chapter's HTML contains any banned phrase.
    private boolean chapterContainsBanned(JSONObject chapter) {
        String html = chapter.optString("html", "");
        if (html.isEmpty()) return false;
        ArrayList<String> bannedPhrases = new ArrayList<>();
        File bannedFile = new File("BannedPhrases.txt");
        if (bannedFile.exists()) {
            try (BufferedReader br = new BufferedReader(new FileReader(bannedFile))) {
                String line;
                while ((line = br.readLine()) != null) {
                    if (!line.trim().isEmpty()) {
                        bannedPhrases.add(line.trim());
                    }
                }
            } catch (IOException e) {
                System.err.println("Error reading banned phrases: " + e.getMessage());
            }
        }
        for (String phrase : bannedPhrases) {
            if (html.contains(phrase)) {
                return true;
            }
        }
        return false;
    }
    
    public void syncAllBooks() {
        List<Library.Book> books = Library.loadBooks();
        for (Library.Book book : books) {
            Library.updateStatus(book.id);
            checkBookBannedPhrases(book);
        }
        refreshTable();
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
