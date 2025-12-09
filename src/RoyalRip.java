import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.NumberFormat;
import javax.swing.table.DefaultTableCellRenderer;

/**
 * RoyalRip - Main application frame.
 * This class sets up the main window, menu bar, and integrates the Books, Chapters, and Read panels.
 * It now works with the new storage design where library.json holds only metadata and each book’s
 * detailed chapters are stored in a separate file.
 */
public class RoyalRip extends JFrame {

    private Books booksPanel;
    private Chapters chaptersPanel;
    private Read readPanel;

    public RoyalRip() {
        super("RoyalRipv2");

     //   ImageIcon imgIcon = new ImageIcon(getClass().getResource("icon.png"));
      //  setIconImage(imgIcon.getImage());
        
        // Load saved window bounds and application settings.
        Settings.loadSettings(this);
        LibraryBackup.runBackupProcess();
        // Setup the menu bar.
        JMenuBar menuBar = new JMenuBar();

        // ----------------------
        // Books Menu
        // ----------------------
        JMenu booksMenu = new JMenu("Books");
        JMenuItem addBookItem = new JMenuItem("Add book");
        addBookItem.addActionListener(e -> Books.showAddBookDialog(RoyalRip.this, booksPanel));
        JMenuItem editBookItem = new JMenuItem("Edit book");
        editBookItem.addActionListener(e -> booksPanel.editSelectedBook());
        JMenuItem removeBookItem = new JMenuItem("Remove book");
        removeBookItem.addActionListener(e -> booksPanel.removeSelectedBook());
        JMenuItem fetchBookItem = new JMenuItem("Fetch Book");
        fetchBookItem.addActionListener(e -> booksPanel.fetchSelectedBook());
        JMenuItem fetchAllBooksItem = new JMenuItem("Fetch All");
        fetchAllBooksItem.addActionListener(e -> booksPanel.fetchAllBooks());
        JMenuItem cloneBookItem = new JMenuItem("Clone");
        cloneBookItem.addActionListener(e -> booksPanel.cloneSelectedBook());
        booksMenu.add(addBookItem);
        booksMenu.add(editBookItem);
        booksMenu.add(removeBookItem);
        booksMenu.add(fetchBookItem);
        booksMenu.add(fetchAllBooksItem);
        booksMenu.add(cloneBookItem);

        JMenuItem bookStatsItem = new JMenuItem("Book statistics");
        bookStatsItem.addActionListener(e -> {
            Books booksPanel = getBooksPanel(); // Using updated Books panel.
            int selectedRow = booksPanel.getTable().getSelectedRow();
            if (selectedRow < 0) {
                JOptionPane.showMessageDialog(RoyalRip.this, "Please select a book.", "No selection", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int modelRow = booksPanel.getTable().convertRowIndexToModel(selectedRow);
            Library.Book selectedBook = booksPanel.getLoadedBooks().get(modelRow);
            // Get the merged book data (metadata + detailed chapters) via the updated Library API.
            JSONObject bookObj = Library.getBookData(selectedBook.id);
            if (bookObj == null) {
                JOptionPane.showMessageDialog(RoyalRip.this, "Book data not found.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            JSONArray chapters = bookObj.optJSONArray("chapters");
            if (chapters == null || chapters.length() == 0) {
                JOptionPane.showMessageDialog(RoyalRip.this, "No chapters found for this book.", "No chapters", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            
            int chapterCount = chapters.length();
            int totalWordCount = 0;
            int totalCharCount = 0;
            
            // Process each chapter: strip HTML and count words/characters.
            for (int i = 0; i < chapters.length(); i++) {
                JSONObject chapter = chapters.getJSONObject(i);
                String html = chapter.optString("html", "");
                String plainText = html.replaceAll("<[^>]*>", "").trim();
                int words = plainText.isEmpty() ? 0 : plainText.split("\\s+").length;
                int chars = plainText.length();
                totalWordCount += words;
                totalCharCount += chars;
            }
            
            // Compute averages as whole numbers.
            int avgWords = chapterCount > 0 ? totalWordCount / chapterCount : 0;
            int avgChars = chapterCount > 0 ? totalCharCount / chapterCount : 0;
            
            // Format numbers with thousand separators.
            NumberFormat nf = NumberFormat.getIntegerInstance();
            
            // Create table data.
            Object[][] data = {
                {"Chapter Count", nf.format(chapterCount)},
                {"Total Word Count", nf.format(totalWordCount)},
                {"Average Words per Chapter", nf.format(avgWords)},
                {"Total Character Count", nf.format(totalCharCount)},
                {"Average Characters per Chapter", nf.format(avgChars)}
            };
            Object[] columnNames = {"Statistic", "Value"};
            
            JTable statsTable = new JTable(data, columnNames);
            statsTable.setFillsViewportHeight(true);
            // Disable auto-resize so we can set custom column widths.
            statsTable.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
            
            // Set preferred widths for columns.
            statsTable.getColumnModel().getColumn(0).setPreferredWidth(220);
            statsTable.getColumnModel().getColumn(1).setPreferredWidth(60);
            
            // Right-align the values column.
            DefaultTableCellRenderer rightRenderer = new DefaultTableCellRenderer();
            rightRenderer.setHorizontalAlignment(JLabel.RIGHT);
            statsTable.getColumnModel().getColumn(1).setCellRenderer(rightRenderer);
            
            JScrollPane scrollPane = new JScrollPane(statsTable);
            scrollPane.setPreferredSize(new Dimension(288, 103));
     
            JOptionPane.showMessageDialog(RoyalRip.this, scrollPane, "Book Statistics", JOptionPane.INFORMATION_MESSAGE);
        });
        booksMenu.add(bookStatsItem);
        
        JMenuItem syncAllItem = new JMenuItem("Sync All");
        syncAllItem.addActionListener(e -> {
            // Call the syncAllBooks method in the Books panel.
            booksPanel.syncAllBooks();
            // Inform the user that the sync is complete.
            JOptionPane.showMessageDialog(RoyalRip.this, "All books synchronized.");
        });
        booksMenu.add(syncAllItem);
        
        // ----------------------
        // Chapters Menu
        // ----------------------
        JMenu chaptersMenu = new JMenu("Chapters");
        JMenuItem purgeChapterItem = new JMenuItem("Purge Chapter");
        purgeChapterItem.addActionListener(e -> chaptersPanel.purgeSelectedChapters());
        JMenuItem deleteChapterItem = new JMenuItem("Delete Chapter");
        deleteChapterItem.addActionListener(e -> chaptersPanel.deleteSelectedChapters());
        JMenuItem editChapterItem = new JMenuItem("Edit Chapter");
        editChapterItem.addActionListener(e -> chaptersPanel.editSelectedChapter());
        JMenuItem openChapterLink = new JMenuItem("Open Chapter Links");
        openChapterLink.addActionListener(e -> chaptersPanel.openSelectedChapterLinks());
        chaptersMenu.add(purgeChapterItem);
        chaptersMenu.add(deleteChapterItem);
        chaptersMenu.add(editChapterItem);
        chaptersMenu.add(openChapterLink);

        // ----------------------
        // Banned Phrases Menu
        // ----------------------
        JMenu bannedPhrasesMenu = new JMenu("Banned Phrases");
        JMenuItem editBannedPhrasesItem = new JMenuItem("Edit Banned Phrases");
        editBannedPhrasesItem.addActionListener(e -> Banned.showEditor(RoyalRip.this));
        bannedPhrasesMenu.add(editBannedPhrasesItem);

        // ----------------------
        // Settings Menu
        // ----------------------
        JMenu settingsMenu = new JMenu("Settings");
        JMenuItem openProgramLocationItem = new JMenuItem("Open program location");
        openProgramLocationItem.addActionListener(e -> Settings.openProgramLocation());
        JMenuItem fetchSettingsItem = new JMenuItem("Fetch settings");
        fetchSettingsItem.addActionListener(e -> Settings.showFetchSettingsDialog(RoyalRip.this));
        JMenuItem chapterSettingsItem = new JMenuItem("Chapter Settings");
        chapterSettingsItem.addActionListener(e -> Settings.showChapterSettingsDialog(RoyalRip.this));
        JMenuItem readSettingsItem = new JMenuItem("Read settings");
        readSettingsItem.addActionListener(e -> {
            Settings.showReadSettingsDialog(RoyalRip.this);
           // refreshReadPane();
        });
        settingsMenu.add(openProgramLocationItem);
        settingsMenu.add(fetchSettingsItem);
        settingsMenu.add(chapterSettingsItem);
        settingsMenu.add(readSettingsItem);
        
        // ----------------------
        // Help Menu
        // ----------------------
        JMenu helpMenu = new JMenu("Help");
        JMenuItem statusHelpItem = new JMenuItem("Status Help");
        statusHelpItem.addActionListener(e -> Books.showStatusHelpDialog(RoyalRip.this));
        helpMenu.add(statusHelpItem);
        JMenuItem kindleHelpItem = new JMenuItem("How to Kindle");
        kindleHelpItem.addActionListener(e -> {
            String message = "<html>"
                    + "<h2>How to Kindle</h2>"
                    + "<p>If you want to use a file with Kindle:</p>"
                    + "<ol>"
                    + "<li>Save as HTML.</li>"
                    + "<li>Import the file to Calibre.</li>"
                    + "<li>Download Calibre: <a href='https://calibre-ebook.com/download'>https://calibre-ebook.com/download</a></li>"
                    + "<li>Convert to epub.</li>"
                    + "<li>Export to device as mobi.</li>"
                    + "</ol>"
                    + "<p>For me, if I don't convert to epub first before exporting to mobi the chapters don't work properly.</p>"
                    + "</html>";
            JOptionPane.showMessageDialog(RoyalRip.this, message, "How to Kindle", JOptionPane.INFORMATION_MESSAGE);
        });
        helpMenu.add(kindleHelpItem);

        // Add all menus to the menu bar.
        menuBar.add(booksMenu);
        menuBar.add(chaptersMenu);
        menuBar.add(bannedPhrasesMenu);
        menuBar.add(settingsMenu);
        menuBar.add(helpMenu);
        setJMenuBar(menuBar);

        // ----------------------
        // Main Panel Setup
        // ----------------------
        // Create the three panels.
        booksPanel = new Books();
        chaptersPanel = new Chapters();
        readPanel = new Read();
        
        // Create the left split pane (Books and Chapters).
        JSplitPane leftSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, booksPanel, chaptersPanel);
        leftSplit.setResizeWeight(0.3); // Books panel takes about 30% of the width

        // Create the main split pane (leftSplit and Read).
        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, leftSplit, readPanel);
        mainSplit.setResizeWeight(0.7); // Left side takes 70% of the total width

        // Restore saved divider positions from settings.
        int savedLeftDivider = Settings.getLeftSplitDivider();
        int savedMainDivider = Settings.getMainSplitDivider();
        if (savedLeftDivider > 0) {
            leftSplit.setDividerLocation(savedLeftDivider);
        }
        if (savedMainDivider > 0) {
            mainSplit.setDividerLocation(savedMainDivider);
        }

        // Add listeners to save new positions when dividers are moved.
        leftSplit.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, evt -> {
            int leftLocation = leftSplit.getDividerLocation();
            int mainLocation = mainSplit.getDividerLocation();
            Settings.saveSplitPanePositions(leftLocation, mainLocation);
        });
        mainSplit.addPropertyChangeListener(JSplitPane.DIVIDER_LOCATION_PROPERTY, evt -> {
            int leftLocation = leftSplit.getDividerLocation();
            int mainLocation = mainSplit.getDividerLocation();
            Settings.saveSplitPanePositions(leftLocation, mainLocation);
        });

        add(mainSplit, BorderLayout.CENTER);

        // ----------------------
        // Synchronize Books and Chapters Panels
        // ----------------------
//        booksPanel.getTable().getSelectionModel().addListSelectionListener(e -> {
//            if (!e.getValueIsAdjusting()) {
//                int selectedRow = booksPanel.getTable().getSelectedRow();
//                if (selectedRow >= 0) {
//                    int modelRow = booksPanel.getTable().convertRowIndexToModel(selectedRow);
//                    Library.Book selectedBook = booksPanel.getLoadedBooks().get(modelRow);
//                    // Using updated Library API to load the detailed data.
//                    chaptersPanel.setBook(selectedBook.id);
//                } else {
//                    chaptersPanel.clearBook();
//                }
//            }
//        });

        // When chapters are selected, update the Read pane.
//        chaptersPanel.getTable().getSelectionModel().addListSelectionListener(e -> {
//        	Debug.debug();
//            if (!e.getValueIsAdjusting()) {
//                JSONArray selectedChapters = chaptersPanel.getSelectedChapters();
//                StringBuilder htmlBuilder = new StringBuilder("<html><body>");
//                for (int i = 0; i < selectedChapters.length(); i++) {
//                    JSONObject chapter = selectedChapters.getJSONObject(i);
//                    String content = chapter.optString("html", "");
//                    htmlBuilder.append(content);
//                }
//                htmlBuilder.append("</body></html>");
//                readPanel.setContent(htmlBuilder.toString());
//            }
//        });

        // Save window settings on move/resize.
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentMoved(ComponentEvent e) {
                Settings.saveSettings(RoyalRip.this);
            }
            @Override
            public void componentResized(ComponentEvent e) {
                Settings.saveSettings(RoyalRip.this);
            }
        });

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setVisible(true);
        // Automatically fetch all books on startup if enabled.
        if (Settings.fetchOnStart) {
            booksPanel.fetchAllBooks();
        }
    }

    // Refresh the Read pane.
    public void refreshReadPane() {
        // Get the selected chapters from the chapters panel.
        JSONArray selectedChapters = chaptersPanel.getSelectedChapters();
        StringBuilder htmlBuilder = new StringBuilder();
        // Build HTML with updated text size.
        htmlBuilder.append("<html><head><meta charset='UTF-8'><style>body { font-size: ")
                   .append(Settings.textSize)
                   .append("px; }</style></head><body>");
        if (selectedChapters.length() > 0) {
            for (int i = 0; i < selectedChapters.length(); i++) {
                JSONObject chapter = selectedChapters.getJSONObject(i);
                String content = chapter.optString("html", "");
                htmlBuilder.append(content);
            }
        } else {
            htmlBuilder.append("No chapter selected.");
        }
        htmlBuilder.append("</body></html>");
        readPanel.setContent(htmlBuilder.toString());
    }

    public Books getBooksPanel() {
        return booksPanel;
    }
    
    public Chapters getChaptersPanel() {
        return chaptersPanel;
    }

    public Read getReadPanel() {
        return readPanel;
    }
    
    // Main method with a splash screen.
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            // Create a splash screen.
            JDialog splash = new JDialog();
            splash.setUndecorated(true);
            JLabel splashLabel = new JLabel("Loading RoyalRip...", SwingConstants.CENTER);
            splashLabel.setFont(new Font("Arial", Font.BOLD, 24));
            splash.getContentPane().add(splashLabel);
            splash.setSize(300, 200);
            splash.setLocationRelativeTo(null);
            splash.setVisible(true);

            // Simulate loading time then dispose the splash and launch the main app.
            Timer timer = new Timer(2000, new ActionListener() {
                @Override
                public void actionPerformed(ActionEvent e) {
                    splash.dispose();
                }
            });
            timer.setRepeats(false);
            timer.start();
        });
        new RoyalRip();
    }
}
