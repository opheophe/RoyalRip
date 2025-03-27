import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.net.URI;
import java.util.Arrays;
import java.util.List;

public class Books extends JPanel {

    private JTable table;
    private DefaultTableModel tableModel;
    private String[] columnNames = {"Author", "Book", "Status", "Link", "Chapters"};
    // Keep a reference to the currently loaded books (in table model order)
    private List<Library.Book> loadedBooks;

    public Books() {
        setLayout(new BorderLayout());

        // Top panel with buttons.
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2));
        JButton fetchAllButton = new JButton("Fetch All");
        JButton fetchBookButton = new JButton("Fetch Book");
        topPanel.add(fetchAllButton);
        topPanel.add(fetchBookButton);
        add(topPanel, BorderLayout.NORTH);

        // Initialize table model with no rows yet.
        tableModel = new DefaultTableModel(columnNames, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false;
            }
        };

        table = new JTable(tableModel);
        table.setAutoCreateRowSorter(true);

        // Set default sorting by "Status" column (index 2).
        TableRowSorter<TableModel> sorter = new TableRowSorter<>(table.getModel());
        sorter.setSortKeys(Arrays.asList(new RowSorter.SortKey(2, SortOrder.ASCENDING)));
        table.setRowSorter(sorter);

        // Center the "Chapters" column (index 4).
        DefaultTableCellRenderer centerRenderer = new DefaultTableCellRenderer();
        centerRenderer.setHorizontalAlignment(JLabel.CENTER);
        table.getColumnModel().getColumn(4).setCellRenderer(centerRenderer);

        // Load saved column widths.
        Settings.loadLibraryTableSettings(table);

        // Save column widths when they are resized.
        table.getColumnModel().addColumnModelListener(new TableColumnModelListener() {
            public void columnMarginChanged(ChangeEvent e) {
                Settings.saveLibraryTableSettings(table);
            }
            public void columnAdded(TableColumnModelEvent e) {}
            public void columnRemoved(TableColumnModelEvent e) {}
            public void columnMoved(TableColumnModelEvent e) {}
            public void columnSelectionChanged(ListSelectionEvent e) {}
        });

        // Add mouse listener for clickable hyperlink on the "Link" column.
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int viewRow = table.rowAtPoint(e.getPoint());
                int viewColumn = table.columnAtPoint(e.getPoint());
                // Check if the clicked column is the "Link" column (index 3).
                if (viewRow >= 0 && viewColumn == 3) {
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

        // Load table data initially.
        refreshTable();
    }

    // Refreshes the table data from library.json.
    public void refreshTable() {
        loadedBooks = Library.loadBooks();
        Object[][] data = new Object[loadedBooks.size()][5];
        for (int i = 0; i < loadedBooks.size(); i++) {
            Library.Book book = loadedBooks.get(i);
            String status = book.complete ? "Complete" : "Incomplete";
            data[i][0] = book.author;
            data[i][1] = book.name;
            data[i][2] = status;
            data[i][3] = "🔗"; // hyperlink icon
            data[i][4] = book.chapterCount;
        }
        tableModel.setDataVector(data, columnNames);

        // Reapply default sorting by "Status" column.
        TableRowSorter<TableModel> sorter = new TableRowSorter<>(table.getModel());
        sorter.setSortKeys(Arrays.asList(new RowSorter.SortKey(2, SortOrder.ASCENDING)));
        table.setRowSorter(sorter);

        // Reapply centered renderer to the "Chapters" column.
        DefaultTableCellRenderer centerRenderer = new DefaultTableCellRenderer();
        centerRenderer.setHorizontalAlignment(JLabel.CENTER);
        table.getColumnModel().getColumn(4).setCellRenderer(centerRenderer);

        // Reload saved column widths.
        Settings.loadLibraryTableSettings(table);
    }

    // Displays the "Add Book" dialog.
    // When a book is added, Library.addBook is called and the table is refreshed.
    public static void showAddBookDialog(Component parent, Books booksPanel) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), "Add Book", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setLayout(new BorderLayout(10, 10));

        JPanel formPanel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5,5,5,5);
        gbc.anchor = GridBagConstraints.WEST;

        // Title row.
        gbc.gridx = 0;
        gbc.gridy = 0;
        formPanel.add(new JLabel("Title:"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        JTextField titleField = new JTextField(25);
        formPanel.add(titleField, gbc);

        // URL row.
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

        // Author row.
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

        // Complete row.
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

    // Displays the "Edit Book" dialog for the selected book.
    public static void showEditBookDialog(Component parent, Books booksPanel, Library.Book book) {
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), "Edit Book", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setLayout(new BorderLayout(10, 10));

        JPanel formPanel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(5,5,5,5);
        gbc.anchor = GridBagConstraints.WEST;

        // Pre-fill fields with the existing book data.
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

    // Initiates editing for the currently selected book.
    public void editSelectedBook() {
        int viewRow = table.getSelectedRow();
        if(viewRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a book to edit.", "No Selection", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int modelRow = table.convertRowIndexToModel(viewRow);
        Library.Book selectedBook = loadedBooks.get(modelRow);
        showEditBookDialog(this, this, selectedBook);
    }

    // Initiates removal of the currently selected book.
    public void removeSelectedBook() {
        int viewRow = table.getSelectedRow();
        if(viewRow < 0) {
            JOptionPane.showMessageDialog(this, "Please select a book to remove.", "No Selection", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int modelRow = table.convertRowIndexToModel(viewRow);
        Library.Book selectedBook = loadedBooks.get(modelRow);
        int confirm = JOptionPane.showConfirmDialog(this, "Are you sure you want to remove the selected book?", "Confirm Remove", JOptionPane.YES_NO_OPTION);
        if(confirm == JOptionPane.YES_OPTION) {
            Library.removeBook(selectedBook.url);
            refreshTable();
        }
    }
}
