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
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;

public class Books extends JPanel {

    private JTable table;
    private DefaultTableModel tableModel;
    private String[] columnNames = {"Author", "Book", "Status", "Link", "Chapters"};
    // List of books loaded from the library JSON.
    private List<Library.Book> loadedBooks;

    public Books() {
        setLayout(new BorderLayout());

        // Top panel with buttons.
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2));
        JButton fetchBookButton = new JButton("Fetch Book");
        JButton fetchAllBooksButton = new JButton("Fetch All");

        fetchBookButton.addActionListener(e -> fetchSelectedBook());
        fetchAllBooksButton.addActionListener(e -> fetchAllBooks());

        topPanel.add(fetchBookButton);
        topPanel.add(fetchAllBooksButton);
        add(topPanel, BorderLayout.NORTH);

        // Initialize table model and table.
        tableModel = new DefaultTableModel(columnNames, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };
        table = new JTable(tableModel);
        table.setAutoCreateRowSorter(true);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);

        // Center the "Status", "Link", and "Chapters" columns.
        DefaultTableCellRenderer centerRenderer = new DefaultTableCellRenderer();
        centerRenderer.setHorizontalAlignment(JLabel.CENTER);
        table.getColumnModel().getColumn(2).setCellRenderer(centerRenderer);
        table.getColumnModel().getColumn(3).setCellRenderer(centerRenderer);
        table.getColumnModel().getColumn(4).setCellRenderer(centerRenderer);

        // Load saved column widths.
        Settings.loadLibraryTableSettings(table);
        table.getColumnModel().addColumnModelListener(new TableColumnModelListener() {
            public void columnMarginChanged(ChangeEvent e) {
                Settings.saveLibraryTableSettings(table);
            }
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
                if (viewRow >= 0 && viewCol == 3) { // "Link" column.
                    int modelRow = table.convertRowIndexToModel(viewRow);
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
        });

        JScrollPane scrollPane = new JScrollPane(table);
        add(scrollPane, BorderLayout.CENTER);

        refreshTable();
    }

    public JTable getTable() {
        return table;
    }
    
    public List<Library.Book> getLoadedBooks() {
        return loadedBooks;
    }
    
    // Refreshes the Books table.
    // For each book, it checks if every non-ignored chapter contains a banned phrase.
    // If yes, it appends the banned symbol (🚫) to the book's status.
    public void refreshTable() {
        loadedBooks = Library.loadBooks();
        Object[][] data = new Object[loadedBooks.size()][5];
        for (int i = 0; i < loadedBooks.size(); i++) {
            Library.Book book = loadedBooks.get(i);
            data[i][0] = book.author;
            data[i][1] = book.name;
            String status = book.getStatus();
            if (allNonIgnoredChaptersContainBanned(book)) {
                status += "🚫";
            }
            data[i][2] = status;
            data[i][3] = "🔗";
            data[i][4] = book.getChapterCount();
        }
        tableModel.setDataVector(data, columnNames);

        TableRowSorter<TableModel> sorter = new TableRowSorter<>(table.getModel());
        sorter.setSortKeys(Arrays.asList(new RowSorter.SortKey(2, SortOrder.ASCENDING)));
        table.setRowSorter(sorter);

        // Reapply centered renderers.
        DefaultTableCellRenderer centerRenderer = new DefaultTableCellRenderer();
        centerRenderer.setHorizontalAlignment(JLabel.CENTER);
        table.getColumnModel().getColumn(2).setCellRenderer(centerRenderer);
        table.getColumnModel().getColumn(3).setCellRenderer(centerRenderer);
        table.getColumnModel().getColumn(4).setCellRenderer(centerRenderer);
        
        Settings.loadLibraryTableSettings(table);
    }
    
    // Helper method: Checks whether every non-ignored chapter in the book contains a banned phrase.
    private boolean allNonIgnoredChaptersContainBanned(Library.Book book) {
        JSONObject bookObj = Library.getBookData(book.url);
        if (bookObj == null)
            return false;
        JSONArray chapters = bookObj.optJSONArray("chapters");
        if (chapters == null)
            return false;
        // Load banned phrases.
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
        if (banned.isEmpty())
            return false;
        boolean foundNonIgnored = false;
        for (int i = 0; i < chapters.length(); i++) {
            JSONObject chapter = chapters.getJSONObject(i);
            if (chapter.optBoolean("ignored", false))
                continue;
            foundNonIgnored = true;
            String html = chapter.optString("html", "");
            boolean containsBanned = false;
            for (String phrase : banned) {
                if (!phrase.isEmpty() && html.toLowerCase().contains(phrase.toLowerCase())) {
                    containsBanned = true;
                    break;
                }
            }
            if (!containsBanned)
                return false;
        }
        return foundNonIgnored;
    }
    
    // Fetches the selected book's chapters.
    public void fetchSelectedBook() {
        int selectedRow = table.getSelectedRow();
        if (selectedRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a book to fetch.", "No Selection", JOptionPane.WARNING_MESSAGE);
            return;
        }
        int modelRow = table.convertRowIndexToModel(selectedRow);
        Library.Book book = loadedBooks.get(modelRow);
        SwingWorker<Void, Void> worker = new SwingWorker<Void, Void>() {
            protected Void doInBackground() throws Exception {
                System.out.println("Fetching book: " + book.url);
                String result = LibraryFetcher.fetchData(book.url);
                if (result.startsWith("Error"))
                    throw new Exception(result);
                return null;
            }
            protected void done() {
                try {
                    get();
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(Books.this, "Error fetching book: " + ex.getMessage(),
                            "Error", JOptionPane.ERROR_MESSAGE);
                    return;
                }
                refreshTable();
                if (Settings.fetchChaptersAuto) {
                    fetchChaptersAutomatically(book);
                }
            }
        };
        worker.execute();
    }
    
    // Fetches all incomplete books using a unified progress dialog with two progress bars.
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
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        
        // Overall books progress.
        gbc.gridx = 0; gbc.gridy = 0;
        final JLabel overallLabel = new JLabel("Books: 0 of " + totalBooks);
        progressDialog.add(overallLabel, gbc);
        gbc.gridx = 0; gbc.gridy = 1;
        final JProgressBar overallBar = new JProgressBar(0, totalBooks);
        overallBar.setStringPainted(true);
        progressDialog.add(overallBar, gbc);
        
        // Chapter progress for current book.
        gbc.gridx = 0; gbc.gridy = 2;
        final JLabel chapterLabel = new JLabel("Chapters: 0 of 0");
        progressDialog.add(chapterLabel, gbc);
        gbc.gridx = 0; gbc.gridy = 3;
        final JProgressBar chapterBar = new JProgressBar(0, 1);
        chapterBar.setStringPainted(true);
        progressDialog.add(chapterBar, gbc);
        
        // Cancel button.
        gbc.gridx = 0; gbc.gridy = 4;
        JButton cancelButton = new JButton("Cancel");
        progressDialog.add(cancelButton, gbc);
        
        progressDialog.setPreferredSize(new Dimension(300, 200));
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
                    String result = LibraryFetcher.fetchData(book.url);
                    if (result.startsWith("Error"))
                        throw new Exception("Error fetching book " + book.name + ": " + result);
                    if (Settings.fetchChaptersAuto) {
                        JSONObject bookObj = Library.getBookData(book.url);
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
                                    LibraryFetcher.fetchChapterContent(book.url, ch.optString("url", ""));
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
        JSONObject bookObj = Library.getBookData(book.url);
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
        gbc.insets = new Insets(5, 5, 5, 5);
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
        progressDialog.setPreferredSize(new Dimension(300, 200));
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
                        LibraryFetcher.fetchChapterContent(book.url, ch.optString("url", ""));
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
            Library.removeBook(selectedBook.url);
            refreshTable();
        }
    }
    
    public static void showAddBookDialog(Component parent, Books booksPanel) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), "Add Book", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setLayout(new BorderLayout(10, 10));
        JPanel formPanel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.gridx = 0;
        gbc.gridy = 0;
        formPanel.add(new JLabel("Title:"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        JTextField titleField = new JTextField(25);
        formPanel.add(titleField, gbc);
        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        formPanel.add(new JLabel("URL:"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        JTextField urlField = new JTextField(25);
        formPanel.add(urlField, gbc);
        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        formPanel.add(new JLabel("Author:"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        JTextField authorField = new JTextField(25);
        formPanel.add(authorField, gbc);
        gbc.gridx = 0;
        gbc.gridy = 3;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        formPanel.add(new JLabel("Complete:"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        JCheckBox completeCheckbox = new JCheckBox();
        formPanel.add(completeCheckbox, gbc);
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton okButton = new JButton("OK");
        JButton cancelButton = new JButton("Cancel");
        buttonPanel.add(okButton);
        buttonPanel.add(cancelButton);
        dialog.add(formPanel, BorderLayout.CENTER);
        dialog.add(buttonPanel, BorderLayout.SOUTH);
        okButton.addActionListener(e -> {
            String title = titleField.getText().trim();
            String url = urlField.getText().trim();
            String author = authorField.getText().trim();
            boolean complete = completeCheckbox.isSelected();
            if (title.isEmpty() || url.isEmpty() || author.isEmpty()) {
                JOptionPane.showMessageDialog(dialog, "Please fill in all fields.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            Library.addBook(title, url, author, complete);
            booksPanel.refreshTable();
            dialog.dispose();
        });
        cancelButton.addActionListener(e -> dialog.dispose());
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }
    
    public static void showEditBookDialog(Component parent, Books booksPanel, Library.Book book) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), "Edit Book", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setLayout(new BorderLayout(10, 10));
        JPanel formPanel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5, 5, 5, 5);
        gbc.anchor = GridBagConstraints.WEST;
        gbc.gridx = 0;
        gbc.gridy = 0;
        formPanel.add(new JLabel("Title:"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        JTextField titleField = new JTextField(book.name, 25);
        formPanel.add(titleField, gbc);
        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        formPanel.add(new JLabel("URL:"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        JTextField urlField = new JTextField(book.url, 25);
        formPanel.add(urlField, gbc);
        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        formPanel.add(new JLabel("Author:"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        JTextField authorField = new JTextField(book.author, 25);
        formPanel.add(authorField, gbc);
        gbc.gridx = 0;
        gbc.gridy = 3;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        formPanel.add(new JLabel("Complete:"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        JCheckBox completeCheckbox = new JCheckBox();
        completeCheckbox.setSelected(book.complete);
        formPanel.add(completeCheckbox, gbc);
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton okButton = new JButton("OK");
        JButton cancelButton = new JButton("Cancel");
        buttonPanel.add(okButton);
        buttonPanel.add(cancelButton);
        dialog.add(formPanel, BorderLayout.CENTER);
        dialog.add(buttonPanel, BorderLayout.SOUTH);
        okButton.addActionListener(e -> {
            String newTitle = titleField.getText().trim();
            String newUrl = urlField.getText().trim();
            String newAuthor = authorField.getText().trim();
            boolean newComplete = completeCheckbox.isSelected();
            if (newTitle.isEmpty() || newUrl.isEmpty() || newAuthor.isEmpty()) {
                JOptionPane.showMessageDialog(dialog, "Please fill in all fields.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            Library.editBook(book.url, newTitle, newUrl, newAuthor, newComplete);
            booksPanel.refreshTable();
            dialog.dispose();
        });
        cancelButton.addActionListener(e -> dialog.dispose());
        dialog.pack();
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }
    public static void showStatusHelpDialog(Component parent) {
        String message = "Books Pane Status Explanation:\n\n" +
                         "🏆 - Book Completed (the book is marked as complete)\n" +
                         "✔ - All chapters have HTML content\n" +
                         "📖 - All non-ignored chapters are marked as read\n" +
                         "🚫 - Every non-ignored chapter contains a banned phrase\n\n" +
                         "Chapters Pane Status Explanation:\n\n" +
                         "✔ - Chapter has HTML content\n" +
                         "📖 - Chapter is marked as read\n" +
                         "👁 - Chapter is marked as ignored\n" +
                         "🚫 - Chapter contains a banned phrase";
        JOptionPane.showMessageDialog(parent, message, "Status Help", JOptionPane.INFORMATION_MESSAGE);
    }

}
