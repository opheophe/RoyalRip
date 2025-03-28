import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.Desktop;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

public class RoyalRipv2 extends JFrame {

    private Books booksPanel;
    private Chapters chaptersPanel;
    private Read readPanel;

    public RoyalRipv2() {
        super("RoyalRipv2");

        // Load saved window bounds and application settings.
        Settings.loadSettings(this);

        // Setup the menu bar.
        JMenuBar menuBar = new JMenuBar();

        // Books menu.
        JMenu booksMenu = new JMenu("Books");
        JMenuItem addBookItem = new JMenuItem("Add book");
        addBookItem.addActionListener(e -> Books.showAddBookDialog(RoyalRipv2.this, booksPanel));
        JMenuItem editBookItem = new JMenuItem("Edit book");
        editBookItem.addActionListener(e -> booksPanel.editSelectedBook());
        JMenuItem removeBookItem = new JMenuItem("Remove book");
        removeBookItem.addActionListener(e -> booksPanel.removeSelectedBook());
        JMenuItem fetchBookItem = new JMenuItem("Fetch Book");
        fetchBookItem.addActionListener(e -> booksPanel.fetchSelectedBook());
        JMenuItem fetchAllBooksItem = new JMenuItem("Fetch All");
        fetchAllBooksItem.addActionListener(e -> booksPanel.fetchAllBooks());
        booksMenu.add(addBookItem);
        booksMenu.add(editBookItem);
        booksMenu.add(removeBookItem);
        booksMenu.add(fetchBookItem);
        booksMenu.add(fetchAllBooksItem);

        // Chapters menu.
        JMenu chaptersMenu = new JMenu("Chapters");
        JMenuItem purgeChapterItem = new JMenuItem("Purge Chapter");
        purgeChapterItem.addActionListener(e -> chaptersPanel.purgeSelectedChapters());
        JMenuItem deleteChapterItem = new JMenuItem("Delete Chapter");
        deleteChapterItem.addActionListener(e -> chaptersPanel.deleteSelectedChapters());
        JMenuItem viewRawChapterItem = new JMenuItem("View Raw");
        viewRawChapterItem.addActionListener(e -> chaptersPanel.viewRawChapter());
        JMenuItem editChapterItem = new JMenuItem("Edit Chapter");
        editChapterItem.addActionListener(e -> chaptersPanel.editSelectedChapter());
        JMenuItem chapterStatsItem = new JMenuItem("Chapter stats");
        chapterStatsItem.addActionListener(e -> chaptersPanel.showChapterStats());
        chaptersMenu.add(purgeChapterItem);
        chaptersMenu.add(deleteChapterItem);
        chaptersMenu.add(viewRawChapterItem);
        chaptersMenu.add(editChapterItem);
        chaptersMenu.add(chapterStatsItem);

        // Banned Phrases menu.
        JMenu bannedPhrasesMenu = new JMenu("Banned Phrases");
        JMenuItem editBannedPhrasesItem = new JMenuItem("Edit Banned Phrases");
        editBannedPhrasesItem.addActionListener(e -> Banned.showEditor(RoyalRipv2.this));
        bannedPhrasesMenu.add(editBannedPhrasesItem);

        // Settings menu.
        JMenu settingsMenu = new JMenu("Settings");
        JMenuItem openProgramLocationItem = new JMenuItem("Open program location");
        openProgramLocationItem.addActionListener(e -> Settings.openProgramLocation());
        JMenuItem fetchSettingsItem = new JMenuItem("Fetch settings");
        fetchSettingsItem.addActionListener(e -> Settings.showFetchSettingsDialog(RoyalRipv2.this));
        JMenuItem readSettingsItem = new JMenuItem("Read settings");
        readSettingsItem.addActionListener(e -> {
            Settings.showReadSettingsDialog(RoyalRipv2.this);
            refreshReadPane();
        });
        settingsMenu.add(openProgramLocationItem);
        settingsMenu.add(fetchSettingsItem);
        settingsMenu.add(readSettingsItem);

        // Help menu.
        JMenu helpMenu = new JMenu("Help");
        JMenuItem statusHelpItem = new JMenuItem("Status Help");
        statusHelpItem.addActionListener(e -> Books.showStatusHelpDialog(RoyalRipv2.this));
        helpMenu.add(statusHelpItem);

        menuBar.add(booksMenu);
        menuBar.add(chaptersMenu);
        menuBar.add(bannedPhrasesMenu);
        menuBar.add(settingsMenu);
        menuBar.add(helpMenu);
        setJMenuBar(menuBar);

        // Create three equally sized panels arranged horizontally.
        JPanel panelContainer = new JPanel(new GridLayout(1, 3));
        booksPanel = new Books();
        chaptersPanel = new Chapters();
        readPanel = new Read();
        panelContainer.add(booksPanel);      // Left pane: Books.
        panelContainer.add(chaptersPanel);     // Middle pane: Chapters.
        panelContainer.add(readPanel);         // Right pane: Read.
        add(panelContainer, BorderLayout.CENTER);

        // When a book is selected, update the Chapters pane.
        booksPanel.getTable().getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int selectedRow = booksPanel.getTable().getSelectedRow();
                if (selectedRow >= 0) {
                    int modelRow = booksPanel.getTable().convertRowIndexToModel(selectedRow);
                    Library.Book selectedBook = booksPanel.getLoadedBooks().get(modelRow);
                    chaptersPanel.setBook(selectedBook.url);
                } else {
                    chaptersPanel.setBook("");
                }
            }
        });

        // When chapters are selected, update the Read pane.
        chaptersPanel.getTable().getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                JSONArray selectedChapters = chaptersPanel.getSelectedChapters();
                StringBuilder htmlBuilder = new StringBuilder("<html><body>");
                for (int i = 0; i < selectedChapters.length(); i++) {
                    JSONObject chapter = selectedChapters.getJSONObject(i);
                    String content = chapter.optString("html", "");
                    htmlBuilder.append(content);
                }
                htmlBuilder.append("</body></html>");
                readPanel.setContent(htmlBuilder.toString());
            }
        });

        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentMoved(ComponentEvent e) {
                Settings.saveSettings(RoyalRipv2.this);
            }
            @Override
            public void componentResized(ComponentEvent e) {
                Settings.saveSettings(RoyalRipv2.this);
            }
        });

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setVisible(true);
    }

    /**
     * Refreshes the Read pane based on current settings.
     * In a complete implementation, this would reprocess the current content (applying text size, banned phrase logic, etc.).
     */
    public void refreshReadPane() {
        // For demonstration, we assume the current content is reloaded.
        // In a real app, you might store the current content and reapply the processing logic.
        String currentContent = "<html><head><style>body { font-size: " + Settings.textSize + "px; }</style></head><body>"
                + "Read pane refreshed based on new settings."
                + "</body></html>";
        readPanel.setContent(currentContent);
    }

    public Books getBooksPanel() {
        return booksPanel;
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            // Show splash popup before loading settings and constructing UI.
            JDialog splash = new JDialog();
            splash.setUndecorated(true);
            splash.getContentPane().add(new JLabel("Loading, please wait...", SwingConstants.CENTER));
            splash.setSize(300, 100);
            splash.setLocationRelativeTo(null);
            splash.setVisible(true);

            SwingWorker<RoyalRipv2, Void> worker = new SwingWorker<RoyalRipv2, Void>() {
                @Override
                protected RoyalRipv2 doInBackground() throws Exception {
                    return new RoyalRipv2();
                }
                @Override
                protected void done() {
                    try {
                        RoyalRipv2 mainFrame = get();
                        splash.dispose();
                        mainFrame.setVisible(true);
                    } catch (Exception ex) {
                        ex.printStackTrace();
                        JOptionPane.showMessageDialog(null, "Error starting application: " + ex.getMessage());
                        System.exit(1);
                    }
                }
            };
            worker.execute();
        });
    }
}
