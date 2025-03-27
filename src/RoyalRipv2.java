import javax.swing.*;
import java.awt.*;
import java.awt.event.*;

public class RoyalRipv2 extends JFrame {

    private Books booksPanel;

    public RoyalRipv2() {
        super("RoyalRipv2");

        // Load settings.
        Settings.loadSettings(this);

        JMenuBar menuBar = new JMenuBar();

        // Books menu with Add, Edit, and Remove book.
        JMenu booksMenu = new JMenu("Books");
        JMenuItem addBookItem = new JMenuItem("Add book");
        addBookItem.addActionListener(e -> Books.showAddBookDialog(RoyalRipv2.this, booksPanel));
        JMenuItem editBookItem = new JMenuItem("Edit book");
        editBookItem.addActionListener(e -> booksPanel.editSelectedBook());
        JMenuItem removeBookItem = new JMenuItem("Remove book");
        removeBookItem.addActionListener(e -> booksPanel.removeSelectedBook());
        booksMenu.add(addBookItem);
        booksMenu.add(editBookItem);
        booksMenu.add(removeBookItem);

        JMenu chaptersMenu = new JMenu("Chapters");
        JMenu bannedPhrasesMenu = new JMenu("Banned Phrases");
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

        menuBar.add(booksMenu);
        menuBar.add(chaptersMenu);
        menuBar.add(bannedPhrasesMenu);
        menuBar.add(settingsMenu);
        setJMenuBar(menuBar);

        // Create panels.
        JPanel panelContainer = new JPanel(new GridLayout(1, 3));
        booksPanel = new Books();
        panelContainer.add(booksPanel);
        panelContainer.add(new JPanel());
        panelContainer.add(new JPanel());
        add(panelContainer, BorderLayout.CENTER);

        addComponentListener(new ComponentAdapter() {
            public void componentMoved(ComponentEvent e) { Settings.saveSettings(RoyalRipv2.this); }
            public void componentResized(ComponentEvent e) { Settings.saveSettings(RoyalRipv2.this); }
        });

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setVisible(true);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new RoyalRipv2());
    }
}
