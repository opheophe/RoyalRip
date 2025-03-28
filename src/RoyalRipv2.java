import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.Desktop;
import java.net.URI;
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
        chaptersMenu.add(purgeChapterItem);
        chaptersMenu.add(deleteChapterItem);
        chaptersMenu.add(viewRawChapterItem);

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
        JMenuItem viewSettingsItem = new JMenuItem("View settings");
        viewSettingsItem.addActionListener(e -> Settings.showViewSettingsDialog(RoyalRipv2.this));
        settingsMenu.add(openProgramLocationItem);
        settingsMenu.add(fetchSettingsItem);
        settingsMenu.add(viewSettingsItem);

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

        // Listen for selection changes in the Books pane to update the Chapters pane.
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
                // Build combined HTML from selected chapters.
                JSONArray selectedChapters = chaptersPanel.getSelectedChapters();
                StringBuilder htmlBuilder = new StringBuilder("<html><body>");
                for (int i = 0; i < selectedChapters.length(); i++) {
                    JSONObject chapter = selectedChapters.getJSONObject(i);
                    String title = chapter.optString("title", "No Title");
                    String content = chapter.optString("html", "");
                    htmlBuilder.append("<h2>").append(title).append("</h2>");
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

    // This method is called after view settings are updated to refresh the Read pane.
    public void refreshReadPane() {
        // For example, force the Read pane to reset its content.
        // You might store the current content somewhere; here, we simulate a refresh.
        String currentContent = "<html><head><style>body { font-size: " + Settings.textSize + "px; }</style></head><body>Content refreshed based on new settings.</body></html>";
        readPanel.setContent(currentContent);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new RoyalRipv2());
    }
}
