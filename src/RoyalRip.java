import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableColumn;
import javax.swing.table.TableRowSorter;
import javax.swing.RowSorter;
import javax.swing.SortOrder;
import javax.swing.text.html.HTMLEditorKit;
import javax.swing.text.html.StyleSheet;
import org.json.JSONArray;
import org.json.JSONObject;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.net.URI;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@SuppressWarnings("serial")
public class RoyalRip extends JFrame {
    private static final long serialVersionUID = 1L;
    
    // Fields loaded from settings.ini
    private String fetchDelay = "0";
    private String textSize = "16px";
    // New fetch settings:
    private boolean fetchOnStart = false;
    private boolean fetchChaptersAuto = false;
    // New extra pagebreak removal setting:
    private boolean removeExtraPagebreaksSetting = false;
    
    // Field to hold the current raw HTML (before banned phrases processing)
    private String currentRawHtml = "";
    
    // Left pane: Books table with columns: Author, Book, Status, Link, Fetched, URL (hidden)
    private DefaultTableModel leftTableModel = new DefaultTableModel(
        new Object[]{"Author", "Book", "Status", "Link", "Fetched", "URL"}, 0) {
        @Override 
        public boolean isCellEditable(int row, int column) { 
            return false; 
        }
    };
    
    // Override prepareRenderer so that the entire row is painted appropriately.
    private JTable leftTable = new JTable(leftTableModel) {
        @Override
        public Component prepareRenderer(javax.swing.table.TableCellRenderer renderer, int row, int column) {
            Component comp = super.prepareRenderer(renderer, row, column);
            if (isRowSelected(row)) {
                comp.setBackground(getSelectionBackground());
            } else {
                int modelRow = convertRowIndexToModel(row);
                String status = (String) leftTableModel.getValueAt(modelRow, 2);
                Color bg;
                if ("Complete".equals(status)) {
                    bg = Color.LIGHT_GRAY;
                } else if ("Fetched".equals(status)) {
                    bg = new Color(200, 255, 200);
                } else if ("Unfetched".equals(status)) {
                    bg = new Color(255, 230, 200);
                } else {
                    bg = getBackground();
                }
                comp.setBackground(bg);
            }
            return comp;
        }
    };
    
    // Middle pane: Chapters table (columns: Label, Chapter, Link, Status, URL)
    private DefaultTableModel fetchedTableModel = new DefaultTableModel(
        new Object[]{"Label", "Chapter", "Link", "Status", "URL"}, 0) {
        @Override 
        public boolean isCellEditable(int row, int column) { 
            return false; 
        }
    };
    private JTable fetchedTable = new JTable(fetchedTableModel) {
        @Override
        public Component prepareRenderer(javax.swing.table.TableCellRenderer renderer, int row, int column) {
            Component comp = super.prepareRenderer(renderer, row, column);
            if (isRowSelected(row)) {
                comp.setBackground(getSelectionBackground());
                comp.setForeground(getSelectionForeground());
            } else {
                Object statusObj = getModel().getValueAt(row, 3);
                String status = (statusObj != null) ? statusObj.toString() : "";
                if (status.contains("👁")) {
                    comp.setBackground(new Color(220, 220, 220));
                } else if (status.contains("✔")) {
                    comp.setBackground(new Color(200, 255, 200));
                } else if (status.contains("❌")) {
                    comp.setBackground(new Color(255, 200, 200));
                } else {
                    comp.setBackground(Color.WHITE);
                }
                if (status.contains("👁")) {
                    comp.setForeground(Color.GRAY);
                } else if (status.contains("✔")) {
                    comp.setForeground(new Color(0, 128, 0));
                } else if (status.contains("❌")) {
                    comp.setForeground(Color.RED);
                } else {
                    comp.setForeground(Color.BLACK);
                }
            }
            if ((column == 2 || column == 3) && comp instanceof JLabel) {
                ((JLabel) comp).setHorizontalAlignment(JLabel.CENTER);
            }
            return comp;
        }
    };
    
    // Right pane: JEditorPane to display combined HTML.
    private JEditorPane chapterContentEditor = new JEditorPane();
    // Existing checkbox: "Hide banned" (default checked)
    private JCheckBox hideBannedCheckBox = new JCheckBox("Hide banned", true);
    
    private final String SETTINGS_FILE = "settings.ini";
    
    // Helper method to unescape HTML entities.
    private static String unescapeHtml(String s) {
        if (s == null) return null;
        return s.replace("&#x27;", "'").replace("&#27;", "'").replace("&#x2019;", "'");
    }
    
    // Helper method to decode HTML numeric entities.
    private static String decodeHtmlEntities(String s) {
        if (s == null) return null;
        Pattern pattern = Pattern.compile("&#(x?)([0-9A-Fa-f]+);");
        Matcher matcher = pattern.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (matcher.find()) {
            String isHex = matcher.group(1);
            int code;
            if ("x".equalsIgnoreCase(isHex)) {
                code = Integer.parseInt(matcher.group(2), 16);
            } else {
                code = Integer.parseInt(matcher.group(2), 10);
            }
            matcher.appendReplacement(sb, Matcher.quoteReplacement(new String(Character.toChars(code))));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }
    
    // Custom cell renderer for the chapter list that decodes HTML entities.
    private class ChapterCellRenderer extends DefaultTableCellRenderer {
        private static final long serialVersionUID = 1L;
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                       boolean isSelected, boolean hasFocus,
                                                       int row, int column) {
            JLabel label = (JLabel) super.getTableCellRendererComponent(
                    table, value, isSelected, hasFocus, row, column);
            if (value != null) {
                String decodedText = decodeHtmlEntities(value.toString());
                label.setText(unescapeHtml(decodedText));
                label.setHorizontalAlignment(JLabel.LEFT);
            }
            return label;
        }
    }
    
    /**
     * Processes the given HTML text to handle banned phrases.
     */
    private String processBannedPhrases(String html) {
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
        boolean hide = hideBannedCheckBox.isSelected();
        for (String phrase : banned) {
            String trimmedPhrase = phrase.trim();
            if (!trimmedPhrase.isEmpty()) {
                if (hide) {
                    html = html.replaceAll("(?i)" + Pattern.quote(trimmedPhrase), "");
                } else {
                    html = html.replaceAll("(?i)" + Pattern.quote(trimmedPhrase), "<span style=\"color:red;\">" + trimmedPhrase + "</span>");
                }
            }
        }
        if (hide) {
            html = html.replaceAll("(?i)<p>\\s*</p>", "");
            html = html.replaceAll("(?i)<br\\s*/?>", "");
        }
        return html;
    }
    
    // --- Updated Worker: FetchBookAndChaptersWorker ---
    // Now we always call fetchData(bookUrl) to update the TOC.
    private class FetchBookAndChaptersWorker extends SwingWorker<Void, int[]> {
        private String bookUrl;
        private JDialog progressDialog;
        private JProgressBar tocProgressBar;
        private JProgressBar chapterProgressBar;
        
        public FetchBookAndChaptersWorker(String bookUrl) {
            this.bookUrl = bookUrl;
            progressDialog = new JDialog(RoyalRip.this, "Fetching Books", true);
            progressDialog.setLayout(new BorderLayout(5, 5));
            
            tocProgressBar = new JProgressBar(0, 1);
            tocProgressBar.setString("Fetching Books...");
            tocProgressBar.setStringPainted(true);
            chapterProgressBar = new JProgressBar(0, 100);
            chapterProgressBar.setString("Fetching Chapters...");
            chapterProgressBar.setStringPainted(true);
            
            JPanel progressPanel = new JPanel(new GridLayout(2, 1, 5, 5));
            progressPanel.add(tocProgressBar);
            progressPanel.add(chapterProgressBar);
            
            JButton cancelButton = new JButton("Cancel");
            cancelButton.addActionListener(e -> {
                cancel(true);
            });
            
            JPanel mainPanel = new JPanel(new BorderLayout());
            mainPanel.add(progressPanel, BorderLayout.CENTER);
            mainPanel.add(cancelButton, BorderLayout.SOUTH);
            progressDialog.getContentPane().add(mainPanel, BorderLayout.CENTER);
            progressDialog.setSize(400, 150);
            progressDialog.setLocationRelativeTo(RoyalRip.this);
        }
        
        @Override
        protected Void doInBackground() throws Exception {
            // Always update the TOC by calling fetchData.
            String fetchedData = BookFetcher.fetchData(bookUrl);
            if (fetchedData.startsWith("Error")) {
                JOptionPane.showMessageDialog(RoyalRip.this, fetchedData, "Fetch Error", JOptionPane.ERROR_MESSAGE);
                return null;
            }
            publish(new int[]{1, 0});
            JSONArray chapters = BookStorage.getChapters(bookUrl);
            
            // Fetch missing chapters if auto-fetch is enabled.
            if (fetchChaptersAuto) {
                int totalChapters = chapters.length();
                for (int i = 0; i < totalChapters; i++) {
                    if (isCancelled()) break;
                    JSONObject chapter = chapters.getJSONObject(i);
                    // Only fetch if the chapter's HTML is empty (ignoring the "❌" check)
                    if (chapter.optString("html", "").trim().isEmpty()) {
                        BookFetcher.fetchChapterContent(bookUrl, chapter.getString("url"));
                    }
                    publish(new int[]{1, (int)(((double)(i + 1) / totalChapters) * 100)});
                    try {
                        int delay = Integer.parseInt(fetchDelay);
                        Thread.sleep(delay);
                    } catch (NumberFormatException ex) {
                        // If delay is invalid, continue immediately.
                    }
                }
            }
            return null;
        }
        
        @Override
        protected void process(List<int[]> chunks) {
            int[] latest = chunks.get(chunks.size() - 1);
            tocProgressBar.setValue(latest[0]);
            chapterProgressBar.setValue(latest[1]);
        }
        
        @Override
        protected void done() {
            progressDialog.dispose();
            if (!isCancelled()) {
                updateLeftTableRow(bookUrl);
                int viewRow = leftTable.getSelectedRow();
                if (viewRow != -1) {
                    int modelRow = leftTable.convertRowIndexToModel(viewRow);
                    String selectedBookUrl = (String) leftTableModel.getValueAt(modelRow, 5);
                    if (selectedBookUrl.equals(bookUrl)) {
                        leftTableSelectionChanged();
                    }
                }
            }
        }
        
        public void start() {
            execute();
            progressDialog.setVisible(true);
        }
    }
    
    // ----- End Updated Worker -----
    
    // Constructor – builds UI, menus, panels, and sets up event listeners.
    public RoyalRip() {
    	
    	loadWindowSettings();
        // --- Set Up Menu Bar ---
        JMenuBar menuBar = new JMenuBar();
        
        // Books Menu
        JMenu booksMenu = new JMenu("Books");
        JMenuItem addBookItem = new JMenuItem("Add book");
        JMenuItem editBookItem = new JMenuItem("Edit book");
        JMenuItem removeBookItem = new JMenuItem("Remove book");
        booksMenu.add(addBookItem);
        booksMenu.add(editBookItem);
        booksMenu.add(removeBookItem);
        
        // Chapters Menu
        JMenu chaptersMenu = new JMenu("Chapters");
        JMenuItem viewRawItem = new JMenuItem("View Raw");
        JMenuItem deleteChaptersItem = new JMenuItem("Delete chapters");
        JMenuItem editTitleItem = new JMenuItem("Edit title");
        chaptersMenu.add(viewRawItem);
        chaptersMenu.add(deleteChaptersItem);
        chaptersMenu.add(editTitleItem);
        
        // Settings Menu
        JMenu settingsMenu = new JMenu("Settings");
        JMenuItem openLocationItem = new JMenuItem("Open program location");
        JMenuItem setBannedPhrasesItem = new JMenuItem("Set banned phrases");
        JMenuItem fetchDelayItem = new JMenuItem("Fetch delay");
        JMenuItem setTextSizeItem = new JMenuItem("Set text size");
        // New fetch settings menu item
        JMenuItem fetchSettingsItem = new JMenuItem("Fetch Settings");
        fetchSettingsItem.addActionListener(e -> showFetchSettingsDialog());
        settingsMenu.add(openLocationItem);
        settingsMenu.add(setBannedPhrasesItem);
        settingsMenu.add(fetchDelayItem);
        settingsMenu.add(setTextSizeItem);
        settingsMenu.add(fetchSettingsItem);
        // UPDATE: This line now reflects the loaded value of removeExtraPagebreaksSetting
        JMenuItem extraPagebreaksItem = new JMenuItem("Remove extra pagebreaks: " + (removeExtraPagebreaksSetting ? "ON" : "OFF"));
        extraPagebreaksItem.addActionListener(e -> {
            removeExtraPagebreaksSetting = !removeExtraPagebreaksSetting;
            extraPagebreaksItem.setText("Remove extra pagebreaks: " + (removeExtraPagebreaksSetting ? "ON" : "OFF"));
            saveWindowSettings();
            updateChapterContentDisplay();
        });
        settingsMenu.add(extraPagebreaksItem);
        
        menuBar.add(booksMenu);
        menuBar.add(chaptersMenu);
        menuBar.add(settingsMenu);
        setJMenuBar(menuBar);
        
        // Action for "View Raw" menu item.
        viewRawItem.addActionListener(e -> {
            int selectedRow = fetchedTable.getSelectedRow();
            if (selectedRow == -1) {
                JOptionPane.showMessageDialog(RoyalRip.this, "No chapter selected.", "Error", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int selectedBookRow = leftTable.getSelectedRow();
            if (selectedBookRow == -1) {
                JOptionPane.showMessageDialog(RoyalRip.this, "No book selected.", "Error", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int bookModelRow = leftTable.convertRowIndexToModel(selectedBookRow);
            String bookUrl = (String) leftTableModel.getValueAt(bookModelRow, 5);
            int chapterModelRow = fetchedTable.convertRowIndexToModel(selectedRow);
            String chapterUrl = (String) fetchedTableModel.getValueAt(chapterModelRow, 4);
            JSONArray chapters = BookStorage.getChapters(bookUrl);
            JSONObject selectedChapter = null;
            for (int i = 0; i < chapters.length(); i++) {
                JSONObject chapter = chapters.getJSONObject(i);
                if (chapter.getString("url").equals(chapterUrl)) {
                    selectedChapter = chapter;
                    break;
                }
            }
            if (selectedChapter == null) {
                JOptionPane.showMessageDialog(RoyalRip.this, "Chapter JSON not found.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            String rawJson = selectedChapter.toString(4);
            JTextArea jsonArea = new JTextArea(rawJson);
            jsonArea.setEditable(false);
            jsonArea.setLineWrap(true);
            jsonArea.setWrapStyleWord(true);
            JScrollPane scrollPane = new JScrollPane(jsonArea);
            scrollPane.setPreferredSize(new Dimension(1200, 600));
            JOptionPane.showMessageDialog(RoyalRip.this, scrollPane, "Chapter Raw JSON", JOptionPane.INFORMATION_MESSAGE);
        });
        
        // Action for "Delete chapters" menu item.
        deleteChaptersItem.addActionListener(e -> {
            int[] selectedRows = fetchedTable.getSelectedRows();
            if (selectedRows == null || selectedRows.length == 0) {
                JOptionPane.showMessageDialog(RoyalRip.this, "No chapters selected for deletion.", "Delete Chapters", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int selectedBookRow = leftTable.getSelectedRow();
            if (selectedBookRow == -1) {
                JOptionPane.showMessageDialog(RoyalRip.this, "No book selected.", "Delete Chapters", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int bookModelRow = leftTable.convertRowIndexToModel(selectedBookRow);
            String bookUrl = (String) leftTableModel.getValueAt(bookModelRow, 5);
            JSONArray chapters = BookStorage.getChapters(bookUrl);
            Set<String> urlsToDelete = new HashSet<>();
            for (int row : selectedRows) {
                int chapterModelRow = fetchedTable.convertRowIndexToModel(row);
                String chapterUrl = (String) fetchedTableModel.getValueAt(chapterModelRow, 4);
                urlsToDelete.add(chapterUrl);
            }
            for (int i = chapters.length() - 1; i >= 0; i--) {
                JSONObject chapter = chapters.getJSONObject(i);
                if (urlsToDelete.contains(chapter.getString("url"))) {
                    chapters.remove(i);
                }
            }
            BookStorage.saveBookData();
            updateLeftTableRow(bookUrl);
            fetchedTableModel.setRowCount(0);
            chapterContentEditor.setText("");
        });
        
        // Action for "Edit title" menu item.
        editTitleItem.addActionListener(e -> {
            int selectedRow = fetchedTable.getSelectedRow();
            if (selectedRow == -1) {
                JOptionPane.showMessageDialog(RoyalRip.this, "No chapter selected.", "Error", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int selectedBookRow = leftTable.getSelectedRow();
            if (selectedBookRow == -1) {
                JOptionPane.showMessageDialog(RoyalRip.this, "No book selected.", "Error", JOptionPane.WARNING_MESSAGE);
                return;
            }
            int bookModelRow = leftTable.convertRowIndexToModel(selectedBookRow);
            String bookUrl = (String) leftTableModel.getValueAt(bookModelRow, 5);
            int chapterModelRow = fetchedTable.convertRowIndexToModel(selectedRow);
            String chapterUrl = (String) fetchedTableModel.getValueAt(chapterModelRow, 4);
            JSONArray chapters = BookStorage.getChapters(bookUrl);
            JSONObject selectedChapter = null;
            for (int i = 0; i < chapters.length(); i++) {
                JSONObject chapter = chapters.getJSONObject(i);
                if (chapter.getString("url").equals(chapterUrl)) {
                    selectedChapter = chapter;
                    break;
                }
            }
            if (selectedChapter == null) {
                JOptionPane.showMessageDialog(RoyalRip.this, "Chapter JSON not found.", "Error", JOptionPane.ERROR_MESSAGE);
                return;
            }
            String currentTitle = selectedChapter.optString("title", "No Title");
            String newTitle = JOptionPane.showInputDialog(RoyalRip.this, "Edit Chapter Title:", currentTitle);
            if (newTitle != null && !newTitle.trim().isEmpty()) {
                selectedChapter.put("title", newTitle.trim());
                BookStorage.saveBookData();
                loadChaptersForBook(bookUrl);
                JOptionPane.showMessageDialog(RoyalRip.this, "Chapter title updated.", "Success", JOptionPane.INFORMATION_MESSAGE);
            }
        });
        
        openLocationItem.addActionListener(e -> {
            try {
                Desktop.getDesktop().open(new File(System.getProperty("user.dir")));
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(RoyalRip.this, "Failed to open program location: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
        
        setBannedPhrasesItem.addActionListener(e -> new BannedPhrases().setVisible(true));
        
        fetchDelayItem.addActionListener(e -> {
            String newDelay = JOptionPane.showInputDialog(RoyalRip.this, "Enter fetch delay in ms:", fetchDelay);
            if (newDelay != null && !newDelay.trim().isEmpty()) {
                fetchDelay = newDelay.trim();
                saveWindowSettings();
            }
        });
        
        setTextSizeItem.addActionListener(e -> {
            String input = JOptionPane.showInputDialog(RoyalRip.this, "Enter text size in px:", textSize.replace("px", ""));
            if (input != null && !input.trim().isEmpty()) {
                textSize = input.trim() + "px";
                updateTextSize();
                saveWindowSettings();
            }
        });
        
        // --- Book Menu Actions ---
        addBookItem.addActionListener(e -> {
            JPanel panel = new JPanel(new GridLayout(3, 2, 5, 5));
            panel.add(new JLabel("Book URL:"));
            JTextField urlField = new JTextField();
            panel.add(urlField);
            panel.add(new JLabel("Book Name:"));
            JTextField nameField = new JTextField();
            panel.add(nameField);
            panel.add(new JLabel("Author:"));
            JTextField authorField = new JTextField();
            panel.add(authorField);
            int result = JOptionPane.showConfirmDialog(RoyalRip.this, panel, "Add Book", JOptionPane.OK_CANCEL_OPTION);
            if (result == JOptionPane.OK_OPTION) {
                String newUrl = urlField.getText().trim();
                String newName = nameField.getText().trim();
                String newAuthor = authorField.getText().trim();
                if (!newUrl.isEmpty()) {
                    BookStorage.addBook(newUrl, newName, newAuthor);
                    addBookToLeftTable(newUrl);
                } else {
                    JOptionPane.showMessageDialog(RoyalRip.this, "Book URL cannot be empty.", "Input Error", JOptionPane.WARNING_MESSAGE);
                }
            }
        });
        
        // --- Updated Edit Book Popup with "Complete" checkbox ---
        editBookItem.addActionListener(e -> {
            int selectedRow = leftTable.getSelectedRow();
            if (selectedRow != -1) {
                int modelRow = leftTable.convertRowIndexToModel(selectedRow);
                String oldUrl = (String) leftTableModel.getValueAt(modelRow, 5);
                String currentName = BookStorage.getBookName(oldUrl);
                String currentAuthor = BookStorage.getBookAuthor(oldUrl);
                boolean currentComplete = BookStorage.getBookComplete(oldUrl);
                JPanel panel = new JPanel(new GridLayout(4, 2, 5, 5));
                panel.add(new JLabel("New Book URL:"));
                JTextField urlField = new JTextField(oldUrl);
                panel.add(urlField);
                panel.add(new JLabel("New Book Name:"));
                JTextField nameField = new JTextField(currentName);
                panel.add(nameField);
                panel.add(new JLabel("New Author:"));
                JTextField authorField = new JTextField(currentAuthor);
                panel.add(authorField);
                panel.add(new JLabel("Complete:"));
                JCheckBox completeCheckBox = new JCheckBox("Complete");
                completeCheckBox.setSelected(currentComplete);
                panel.add(completeCheckBox);
                
                int result = JOptionPane.showConfirmDialog(RoyalRip.this, panel, "Edit Book", JOptionPane.OK_CANCEL_OPTION);
                if (result == JOptionPane.OK_OPTION) {
                    String newUrl = urlField.getText().trim();
                    String newName = nameField.getText().trim();
                    String newAuthor = authorField.getText().trim();
                    boolean complete = completeCheckBox.isSelected();
                    if (!newUrl.isEmpty()) {
                        BookStorage.editBook(oldUrl, newUrl, newName, newAuthor, complete);
                        leftTableModel.removeRow(modelRow);
                        addBookToLeftTable(newUrl);
                    } else {
                        JOptionPane.showMessageDialog(RoyalRip.this, "Book URL cannot be empty.", "Input Error", JOptionPane.WARNING_MESSAGE);
                    }
                }
            } else {
                JOptionPane.showMessageDialog(RoyalRip.this, "No book selected to edit.", "Edit Book", JOptionPane.WARNING_MESSAGE);
            }
        });
        
        removeBookItem.addActionListener(e -> {
            int selectedRow = leftTable.getSelectedRow();
            if (selectedRow != -1) {
                int modelRow = leftTable.convertRowIndexToModel(selectedRow);
                int confirm = JOptionPane.showConfirmDialog(RoyalRip.this, "Are you sure you want to remove the selected book?", "Confirm Removal", JOptionPane.YES_NO_OPTION);
                if (confirm == JOptionPane.YES_OPTION) {
                    String bookUrl = (String) leftTableModel.getValueAt(modelRow, 5);
                    leftTableModel.removeRow(modelRow);
                    BookStorage.removeBook(bookUrl);
                    fetchedTableModel.setRowCount(0);
                }
            } else {
                JOptionPane.showMessageDialog(RoyalRip.this, "No book selected to remove.", "Remove Book", JOptionPane.WARNING_MESSAGE);
            }
        });
        
        setTitle("Royal Road");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1600, 800);
       // loadWindowSettings();
        updateTextSize();
        addComponentListener(new ComponentAdapter() {
            @Override 
            public void componentMoved(ComponentEvent e) { 
                saveWindowSettings(); 
            }
        });
        
        chapterContentEditor.setContentType("text/html");
        chapterContentEditor.setEditable(false);
        
        loadBooksIntoLeftTable();
        
        // --- Left Table Setup ---
        leftTable.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        leftTable.setSelectionBackground(new Color(255, 255, 153));
        leftTable.setSelectionForeground(Color.BLACK);
        leftTable.getColumnModel().getColumn(0).setPreferredWidth(300);
        leftTable.getColumnModel().getColumn(1).setPreferredWidth(300);
        leftTable.getColumnModel().getColumn(2).setPreferredWidth(100);
        leftTable.getColumnModel().getColumn(3).setPreferredWidth(50);
        leftTable.getColumnModel().getColumn(4).setPreferredWidth(100);
        TableColumn leftUrlColumn = leftTable.getColumnModel().getColumn(5);
        leftUrlColumn.setMinWidth(0);
        leftUrlColumn.setMaxWidth(0);
        leftUrlColumn.setPreferredWidth(0);
        DefaultTableCellRenderer centerRenderer = new DefaultTableCellRenderer();
        centerRenderer.setHorizontalAlignment(JLabel.CENTER);
        leftTable.getColumnModel().getColumn(3).setCellRenderer(centerRenderer);
        DefaultTableCellRenderer centerFetchedRenderer = new DefaultTableCellRenderer();
        centerFetchedRenderer.setHorizontalAlignment(JLabel.CENTER);
        leftTable.getColumnModel().getColumn(4).setCellRenderer(centerFetchedRenderer);
        
        // --- Set up sorting on the left table ---
        TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(leftTableModel);
        sorter.setComparator(2, new Comparator<String>() {
            @Override
            public int compare(String s1, String s2) {
                return Integer.compare(getStatusRank(s1), getStatusRank(s2));
            }
        });
        List<RowSorter.SortKey> sortKeys = new ArrayList<>();
        sortKeys.add(new RowSorter.SortKey(2, SortOrder.ASCENDING));
        sortKeys.add(new RowSorter.SortKey(1, SortOrder.ASCENDING));
        sorter.setSortKeys(sortKeys);
        sorter.sort();
        leftTable.setRowSorter(sorter);
        
        leftTable.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) {
                int viewRow = leftTable.rowAtPoint(e.getPoint());
                if (viewRow != -1) {
                    int modelRow = leftTable.convertRowIndexToModel(viewRow);
                    int col = leftTable.columnAtPoint(e.getPoint());
                    if (col == 3) {
                        String url = (String) leftTableModel.getValueAt(modelRow, 5);
                        try {
                            if (Desktop.isDesktopSupported()) {
                                Desktop.getDesktop().browse(new URI(url));
                            }
                        } catch (Exception ex) {
                            JOptionPane.showMessageDialog(RoyalRip.this, "Failed to open URL: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                        }
                    }
                    leftTableSelectionChanged();
                }
            }
        });
        
        // --- Middle Table Setup ---
        fetchedTable.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        fetchedTable.getColumnModel().getColumn(0).setPreferredWidth(100);
        fetchedTable.getColumnModel().getColumn(1).setPreferredWidth(500);
        fetchedTable.getColumnModel().getColumn(2).setPreferredWidth(50);
        fetchedTable.getColumnModel().getColumn(3).setPreferredWidth(80);
        TableColumn fetchedUrlColumn = fetchedTable.getColumnModel().getColumn(4);
        fetchedUrlColumn.setMinWidth(0);
        fetchedUrlColumn.setMaxWidth(0);
        fetchedUrlColumn.setPreferredWidth(0);
        fetchedTable.getColumnModel().getColumn(1).setCellRenderer(new ChapterCellRenderer());
        fetchedTable.getColumnModel().getColumn(2).setCellRenderer(centerRenderer);
        fetchedTable.setSelectionBackground(new Color(255, 255, 153));
        fetchedTable.setSelectionForeground(Color.BLACK);
        
        fetchedTable.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) {
                int row = fetchedTable.rowAtPoint(e.getPoint());
                int col = fetchedTable.columnAtPoint(e.getPoint());
                if (row != -1 && col == 2) {
                    String chapterUrl = (String) fetchedTableModel.getValueAt(row, 4);
                    try {
                        if (Desktop.isDesktopSupported()) {
                            Desktop.getDesktop().browse(new URI(chapterUrl));
                        }
                    } catch (Exception ex) {
                        JOptionPane.showMessageDialog(RoyalRip.this, "Failed to open chapter URL: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                    }
                }
            }
        });
        
        fetchedTable.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                int[] selectedRows = fetchedTable.getSelectedRows();
                if (selectedRows.length > 0) {
                    int viewRow = leftTable.getSelectedRow();
                    if (viewRow != -1) {
                        int modelRow = leftTable.convertRowIndexToModel(viewRow);
                        String bookUrl = (String) leftTableModel.getValueAt(modelRow, 5);
                        StringBuilder combinedHtml = new StringBuilder();
                        JSONArray chapters = BookStorage.getChapters(bookUrl);
                        if (selectedRows.length == 1) {
                            int row = selectedRows[0];
                            String chapterUrl = (String) fetchedTableModel.getValueAt(row, 4);
                            String chapterContent = "Chapter not fetched yet.";
                            for (int i = 0; i < chapters.length(); i++) {
                                JSONObject chapter = chapters.getJSONObject(i);
                                if (chapter.getString("url").equals(chapterUrl)) {
                                    String html = chapter.optString("html", "");
                                    if (!html.isEmpty()) {
                                        chapterContent = html;
                                    }
                                    break;
                                }
                            }
                            combinedHtml.append(chapterContent);
                        } else {
                            for (int row : selectedRows) {
                                String chapterUrl = (String) fetchedTableModel.getValueAt(row, 4);
                                String chapterContent = "Chapter not fetched yet.";
                                boolean ignoredFlag = false;
                                for (int i = 0; i < chapters.length(); i++) {
                                    JSONObject chapter = chapters.getJSONObject(i);
                                    if (chapter.getString("url").equals(chapterUrl)) {
                                        ignoredFlag = chapter.optBoolean("ignored", false);
                                        String html = chapter.optString("html", "");
                                        if (!html.isEmpty()) {
                                            chapterContent = html;
                                        }
                                        break;
                                    }
                                }
                                if (selectedRows.length > 1 && ignoredFlag) {
                                    continue;
                                }
                                combinedHtml.append(chapterContent).append("<hr>");
                            }
                        }
                        currentRawHtml = "<html><head><meta charset='UTF-8'></head><body>" 
                                + combinedHtml.toString() + "</body></html>";
                        updateChapterContentDisplay();
                    }
                }
            }
        });
        
        hideBannedCheckBox.addActionListener(e -> updateChapterContentDisplay());
        
        // --- Right Pane Setup ---
        JPanel rightTopPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        rightTopPanel.setPreferredSize(new Dimension(0, 28));
        JButton exportHtmlButton = new JButton("Export to HTML");
        exportHtmlButton.setOpaque(true);
        exportHtmlButton.addActionListener(e -> {
            int viewRow = leftTable.getSelectedRow();
            if (viewRow != -1) {
                int modelRow = leftTable.convertRowIndexToModel(viewRow);
                String bookUrl = (String) leftTableModel.getValueAt(modelRow, 5);
                String author = BookStorage.getBookAuthor(bookUrl);
                String bookName = BookStorage.getBookName(bookUrl);
                Export.exportSelectedChapters(RoyalRip.this, fetchedTable, bookUrl, author, bookName, hideBannedCheckBox.isSelected());
            } else {
                JOptionPane.showMessageDialog(RoyalRip.this, "No book selected.", "Export", JOptionPane.WARNING_MESSAGE);
            }
        });
        rightTopPanel.add(exportHtmlButton);
        rightTopPanel.add(hideBannedCheckBox);
        // Removed extra pagebreaks checkbox from here
        
        // New "Add banned phrase" button in the right pane
        JButton addBannedPhraseButton = new JButton("Add banned phrase");
        addBannedPhraseButton.addActionListener(e -> {
            String selectedText = chapterContentEditor.getSelectedText();
            if (selectedText == null || selectedText.trim().isEmpty()) {
                 JOptionPane.showMessageDialog(RoyalRip.this, "No text selected.", "Add banned phrase", JOptionPane.WARNING_MESSAGE);
                 return;
            }
            String bannedPhrase = selectedText.trim();
            try (FileWriter fw = new FileWriter("BannedPhrases.txt", true);
                 BufferedWriter bw = new BufferedWriter(fw);
                 PrintWriter out = new PrintWriter(bw)) {
                 out.println(bannedPhrase);
            } catch (IOException ex) {
                 JOptionPane.showMessageDialog(RoyalRip.this, "Error saving banned phrase: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                 return;
            }
            JOptionPane.showMessageDialog(RoyalRip.this, "Banned phrase saved.", "Success", JOptionPane.INFORMATION_MESSAGE);
        });
        rightTopPanel.add(addBannedPhraseButton);
        
        JScrollPane rightScrollPane = new JScrollPane(chapterContentEditor);
        JPanel rightPanel = new JPanel(new BorderLayout());
        rightPanel.add(rightTopPanel, BorderLayout.NORTH);
        rightPanel.add(rightScrollPane, BorderLayout.CENTER);
        rightPanel.setBackground(Color.DARK_GRAY);
        
        // --- Main Panel Setup ---
        JPanel mainLeftPanel = new JPanel(new BorderLayout());
        JPanel leftTopPanelContainer = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        leftTopPanelContainer.setPreferredSize(new Dimension(0, 28));
        JButton fetchBookButton = new JButton("Fetch book");
        JButton fetchAllButton = new JButton("Fetch all");
        leftTopPanelContainer.add(fetchBookButton);
        leftTopPanelContainer.add(fetchAllButton);
        JScrollPane leftScrollPane = new JScrollPane(leftTable);
        leftScrollPane.setPreferredSize(new Dimension(600, 400));
        mainLeftPanel.add(leftTopPanelContainer, BorderLayout.NORTH);
        mainLeftPanel.add(leftScrollPane, BorderLayout.CENTER);
        
        JPanel mainMiddlePanel = new JPanel(new BorderLayout());
        JPanel middleTopPanelContainer = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        middleTopPanelContainer.setPreferredSize(new Dimension(0, 28));
        JButton fetchChapterButton = new JButton("Fetch");
        JButton fetchAllChaptersButton = new JButton("Fetch all");
        JButton toggleIgnoreButton = new JButton("Toggle ignore");
        JButton toggleReadButton = new JButton("Toggle read");
        JButton setLabelButton = new JButton("Set label");
        middleTopPanelContainer.add(fetchChapterButton);
        middleTopPanelContainer.add(fetchAllChaptersButton);
        middleTopPanelContainer.add(toggleIgnoreButton);
        middleTopPanelContainer.add(toggleReadButton);
        middleTopPanelContainer.add(setLabelButton);
        JScrollPane middleScrollPane = new JScrollPane(fetchedTable);
        mainMiddlePanel.add(middleTopPanelContainer, BorderLayout.NORTH);
        mainMiddlePanel.add(middleScrollPane, BorderLayout.CENTER);
        mainMiddlePanel.setBackground(Color.DARK_GRAY);
        
        JPanel mainPanel = new JPanel(new GridLayout(1, 3));
        mainPanel.add(mainLeftPanel);
        mainPanel.add(mainMiddlePanel);
        mainPanel.add(rightPanel);
        add(mainPanel);
        
        // --- Button Action Listeners for Left Panel ---
        // Modified "Fetch book" action uses the new FetchBookAndChaptersWorker.
        fetchBookButton.addActionListener(e -> {
            int viewRow = leftTable.getSelectedRow();
            if (viewRow != -1) {
                int modelRow = leftTable.convertRowIndexToModel(viewRow);
                String bookUrl = (String) leftTableModel.getValueAt(modelRow, 5);
                new FetchBookAndChaptersWorker(bookUrl).start();
            } else {
                JOptionPane.showMessageDialog(RoyalRip.this, "No book selected to fetch.", "Fetch Book", JOptionPane.WARNING_MESSAGE);
            }
        });
        
        // Modified "Fetch All Books" action with dual progress bars and a cancel button.
        fetchAllButton.addActionListener(e -> {
            Set<String> books = BookStorage.getBookUrls();
            List<String> incompleteBooks = new ArrayList<>();
            for (String bookUrl : books) {
                if (!BookStorage.getBookComplete(bookUrl)) {
                    incompleteBooks.add(bookUrl);
                }
            }
            if (incompleteBooks.isEmpty()) {
                JOptionPane.showMessageDialog(RoyalRip.this, "No incomplete books to fetch.", "Fetch All Books", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            JDialog progressDialog = new JDialog(RoyalRip.this, "Fetching All Books", true);
            JPanel progressPanel = new JPanel(new GridLayout(2, 1, 5, 5));
            JProgressBar bookProgressBar = new JProgressBar(0, incompleteBooks.size());
            bookProgressBar.setStringPainted(true);
            JProgressBar chapterProgressBar = new JProgressBar(0, 100);
            chapterProgressBar.setStringPainted(true);
            progressPanel.add(bookProgressBar);
            progressPanel.add(chapterProgressBar);
            progressDialog.getContentPane().add(progressPanel, BorderLayout.CENTER);
            
            JButton cancelButton = new JButton("Cancel");
            SwingWorker<Void, int[]> worker = new SwingWorker<Void, int[]>() {
                @Override
                protected Void doInBackground() throws Exception {
                    int bookIndex = 0;
                    for (String bookUrl : incompleteBooks) {
                        if (isCancelled()) break;
                        String fetchedData = BookFetcher.fetchData(bookUrl);
                        if (fetchedData.startsWith("Error")) {
                            bookIndex++;
                            publish(new int[]{bookIndex, 0});
                            continue;
                        }
                        JSONArray chapters = BookStorage.getChapters(bookUrl);
                        if (fetchChaptersAuto) {
                            int totalChapters = chapters.length();
                            for (int i = 0; i < totalChapters; i++) {
                                if (isCancelled()) break;
                                JSONObject chapter = chapters.getJSONObject(i);
                                if (chapter.optString("html", "").trim().isEmpty() || "❌".equals(chapter.getString("status"))) {
                                    BookFetcher.fetchChapterContent(bookUrl, chapter.getString("url"));
                                }
                                publish(new int[]{bookIndex + 1, (int)(((double)(i + 1) / totalChapters) * 100)});
                            }
                        }
                        bookIndex++;
                        publish(new int[]{bookIndex, 0});
                        try {
                            int delay = Integer.parseInt(fetchDelay);
                            Thread.sleep(delay);
                        } catch (NumberFormatException ex) { }
                    }
                    return null;
                }
                
                @Override
                protected void process(List<int[]> chunks) {
                    int[] latest = chunks.get(chunks.size() - 1);
                    bookProgressBar.setValue(latest[0]);
                    chapterProgressBar.setValue(latest[1]);
                }
                
                @Override
                protected void done() {
                    progressDialog.dispose();
                    for (String bookUrl : incompleteBooks) {
                        updateLeftTableRow(bookUrl);
                    }
                }
            };
            cancelButton.addActionListener(ev -> {
                worker.cancel(true);
                progressDialog.dispose();
            });
            progressDialog.getContentPane().add(cancelButton, BorderLayout.SOUTH);
            worker.execute();
            progressDialog.setSize(400, 180);
            progressDialog.setLocationRelativeTo(RoyalRip.this);
            progressDialog.setVisible(true);
        });
        
        fetchAllChaptersButton.addActionListener(e -> {
            int viewRow = leftTable.getSelectedRow();
            if (viewRow != -1) {
                int modelRow = leftTable.convertRowIndexToModel(viewRow);
                String bookUrl = (String) leftTableModel.getValueAt(modelRow, 5);
                JSONArray chapters = BookStorage.getChapters(bookUrl);
                
                int countToFetch = 0;
                for (int i = 0; i < chapters.length(); i++) {
                    JSONObject chapter = chapters.getJSONObject(i);
                    boolean ignored = chapter.optBoolean("ignored", false);
                    String status = chapter.optString("status", "");
                    if ((!status.contains("✔") && !ignored) &&
                        (chapter.optString("html", "").trim().isEmpty() || "❌".equals(chapter.getString("status")))) {
                        countToFetch++;
                    }
                }
                final int toFetchCount = countToFetch;
                
                if (toFetchCount == 0) {
                    JOptionPane.showMessageDialog(RoyalRip.this, "All chapters are already fetched.", "Fetch All Chapters", JOptionPane.INFORMATION_MESSAGE);
                    return;
                }
                
                JDialog progressDialog = new JDialog(RoyalRip.this, "Fetching Chapters", true);
                progressDialog.setLayout(new BorderLayout());
                JLabel progressLabel = new JLabel("0 of " + toFetchCount + " fetched");
                JProgressBar progressBar = new JProgressBar(0, toFetchCount);
                progressBar.setValue(0);
                progressBar.setStringPainted(true);
                JButton cancelButton = new JButton("Cancel");
                cancelButton.addActionListener(event -> progressDialog.dispose());
                JPanel panel = new JPanel(new BorderLayout());
                panel.add(progressLabel, BorderLayout.NORTH);
                panel.add(progressBar, BorderLayout.CENTER);
                panel.add(cancelButton, BorderLayout.SOUTH);
                progressDialog.add(panel, BorderLayout.CENTER);
                progressDialog.setSize(300, 120);
                progressDialog.setLocationRelativeTo(RoyalRip.this);
                
                SwingWorker<Void, Integer> fetchWorker = new SwingWorker<Void, Integer>() {
                    @Override
                    protected Void doInBackground() throws Exception {
                        int progress = 0;
                        for (int i = 0; i < chapters.length(); i++) {
                            JSONObject chapter = chapters.getJSONObject(i);
                            boolean ignored = chapter.optBoolean("ignored", false);
                            String status = chapter.optString("status", "");
                            if ((!status.contains("✔") && !ignored) &&
                                (chapter.optString("html", "").trim().isEmpty() || "❌".equals(chapter.getString("status")))) {
                                BookFetcher.fetchChapterContent(bookUrl, chapter.getString("url"));
                                progress++;
                                publish(progress);
                                try {
                                    int delay = Integer.parseInt(fetchDelay);
                                    Thread.sleep(delay);
                                } catch (NumberFormatException ex) { }
                            }
                        }
                        return null;
                    }
                    
                    @Override
                    protected void process(List<Integer> chunks) {
                        int latest = chunks.get(chunks.size() - 1);
                        progressLabel.setText(latest + " of " + toFetchCount + " fetched");
                        progressBar.setValue(latest);
                    }
                    
                    @Override
                    protected void done() {
                        progressDialog.dispose();
                        leftTableSelectionChanged();
                        updateLeftTableRow(bookUrl);
                    }
                };
                fetchWorker.execute();
                progressDialog.setVisible(true);
            } else {
                JOptionPane.showMessageDialog(RoyalRip.this, "No book selected.", "Fetch all", JOptionPane.WARNING_MESSAGE);
            }
        });
        
        toggleIgnoreButton.addActionListener(e -> {
            int[] selectedRows = fetchedTable.getSelectedRows();
            int viewRow = leftTable.getSelectedRow();
            if (selectedRows.length > 0 && viewRow != -1) {
                int modelRow = leftTable.convertRowIndexToModel(viewRow);
                String bookUrl = (String) leftTableModel.getValueAt(modelRow, 5);
                JSONArray chapters = BookStorage.getChapters(bookUrl);
                for (int row : selectedRows) {
                    String chapterUrl = (String) fetchedTableModel.getValueAt(row, 4);
                    for (int i = 0; i < chapters.length(); i++) {
                        JSONObject chapter = chapters.getJSONObject(i);
                        if (chapter.getString("url").equals(chapterUrl)) {
                            boolean ignoredFlag = chapter.optBoolean("ignored", false);
                            BookStorage.setChapterIgnored(bookUrl, chapterUrl, !ignoredFlag);
                            
                            String baseStatus = chapter.getString("status").replace("👁", "").replace("📖", "");
                            if (chapter.optBoolean("read", false)) {
                                baseStatus += "📖";
                            }
                            if (!ignoredFlag) {
                                baseStatus += "👁";
                            }
                            fetchedTableModel.setValueAt(baseStatus, row, 3);
                            break;
                        }
                    }
                }
                updateLeftTableRow(bookUrl);
            } else {
                JOptionPane.showMessageDialog(RoyalRip.this, "No chapter or book selected.", "Toggle ignore", JOptionPane.WARNING_MESSAGE);
            }
        });
        
        toggleReadButton.addActionListener(e -> {
            int[] selectedRows = fetchedTable.getSelectedRows();
            int viewRow = leftTable.getSelectedRow();
            if (selectedRows.length > 0 && viewRow != -1) {
                int modelRow = leftTable.convertRowIndexToModel(viewRow);
                String bookUrl = (String) leftTableModel.getValueAt(modelRow, 5);
                JSONArray chapters = BookStorage.getChapters(bookUrl);
                for (int row : selectedRows) {
                    String chapterUrl = (String) fetchedTableModel.getValueAt(row, 4);
                    for (int i = 0; i < chapters.length(); i++) {
                        JSONObject chapter = chapters.getJSONObject(i);
                        if (chapter.getString("url").equals(chapterUrl)) {
                            boolean readFlag = chapter.optBoolean("read", false);
                            boolean newRead = !readFlag;
                            BookStorage.setChapterRead(bookUrl, chapterUrl, newRead);
                            
                            String status = chapter.getString("status").replace("📖", "");
                            if (chapter.optBoolean("ignored", false)) {
                                status += "👁";
                            }
                            if (newRead) {
                                status += "📖";
                            }
                            fetchedTableModel.setValueAt(status, row, 3);
                            break;
                        }
                    }
                }
                updateLeftTableRow(bookUrl);
            } else {
                JOptionPane.showMessageDialog(RoyalRip.this, "No chapter or book selected.", "Toggle read", JOptionPane.WARNING_MESSAGE);
            }
        });
        
        setLabelButton.addActionListener(e -> {
            int[] selectedRows = fetchedTable.getSelectedRows();
            int viewRow = leftTable.getSelectedRow();
            if (selectedRows.length > 0 && viewRow != -1) {
                int modelRow = leftTable.convertRowIndexToModel(viewRow);
                String label = JOptionPane.showInputDialog(RoyalRip.this, "Enter label:");
                if (label == null) return;
                String bookUrl = (String) leftTableModel.getValueAt(modelRow, 5);
                JSONArray chapters = BookStorage.getChapters(bookUrl);
                for (int row : selectedRows) {
                    String chapterUrl = (String) fetchedTableModel.getValueAt(row, 4);
                    for (int i = 0; i < chapters.length(); i++) {
                        JSONObject chapter = chapters.getJSONObject(i);
                        if (chapter.getString("url").equals(chapterUrl)) {
                            chapter.put("label", label);
                            fetchedTableModel.setValueAt(label, row, 0);
                            break;
                        }
                    }
                }
                BookStorage.saveBookData();
                updateLeftTableRow(bookUrl);
            } else {
                JOptionPane.showMessageDialog(RoyalRip.this, "No chapter or book selected.", "Set label", JOptionPane.WARNING_MESSAGE);
            }
        });
        
        // --- Auto-fetch on start if enabled ---
        if (fetchOnStart) {
            fetchAllButton.doClick();
        }
    }
    
    // Helper method to assign a rank to the status for sorting.
    private int getStatusRank(String status) {
        if ("Complete".equals(status)) return 3;
        else if ("Fetched".equals(status)) return 2;
        else if ("Unfetched".equals(status)) return 1;
        return 0;
    }
    
    private void loadBooksIntoLeftTable() {
        leftTableModel.setRowCount(0);
        Set<String> books = BookStorage.getBookUrls();
        for (String bookUrl : books) {
            updateLeftTableRow(bookUrl);
        }
    }
    
    // Update left table row. The "Fetched" column displays "fetchedCount/totalCount".
    private void updateLeftTableRow(String bookUrl) {
        int fetchedCount = 0;
        JSONArray chapters = BookStorage.getChapters(bookUrl);
        int totalCount = chapters.length();
        for (int i = 0; i < totalCount; i++) {
            JSONObject chapter = chapters.getJSONObject(i);
            if ("✔".equals(chapter.getString("status")) || chapter.optBoolean("ignored", false)) {
                fetchedCount++;
            }
        }
        String bookName = BookStorage.getBookName(bookUrl);
        String bookAuthor = BookStorage.getBookAuthor(bookUrl);
        boolean completeFlag = BookStorage.getBookComplete(bookUrl);
        String status;
        if (completeFlag) {
            status = "Complete";
        } else if (fetchedCount == totalCount && totalCount > 0) {
            status = "Fetched";
        } else {
            status = "Unfetched";
        }
        String fetchedStr = fetchedCount + "/" + totalCount;
        boolean found = false;
        for (int i = 0; i < leftTableModel.getRowCount(); i++) {
            String existingUrl = (String) leftTableModel.getValueAt(i, 5);
            if (existingUrl.equals(bookUrl)) {
                leftTableModel.setValueAt(bookAuthor, i, 0);
                leftTableModel.setValueAt(bookName, i, 1);
                leftTableModel.setValueAt(status, i, 2);
                leftTableModel.setValueAt("🔗", i, 3);
                leftTableModel.setValueAt(fetchedStr, i, 4);
                found = true;
                break;
            }
        }
        if (!found) {
            leftTableModel.addRow(new Object[]{bookAuthor, bookName, status, "🔗", fetchedStr, bookUrl});
        }
    }
    
    private void addBookToLeftTable(String bookUrl) {
        updateLeftTableRow(bookUrl);
    }
    
    private void leftTableSelectionChanged() {
        int viewRow = leftTable.getSelectedRow();
        if (viewRow != -1) {
            int modelRow = leftTable.convertRowIndexToModel(viewRow);
            String bookUrl = (String) leftTableModel.getValueAt(modelRow, 5);
            fetchedTableModel.setRowCount(0);
            JSONArray chapters = BookStorage.getChapters(bookUrl);
            
            // Load banned phrases from BannedPhrases.txt
            List<String> bannedPhrases = new ArrayList<>();
            File bannedFile = new File("BannedPhrases.txt");
            if (bannedFile.exists()) {
                try (BufferedReader br = new BufferedReader(new FileReader(bannedFile))) {
                    String line;
                    while ((line = br.readLine()) != null) {
                        String trimmedLine = line.trim();
                        if (!trimmedLine.isEmpty()) {
                            bannedPhrases.add(trimmedLine);
                        }
                    }
                } catch (IOException ex) {
                    ex.printStackTrace();
                }
            }
            
            for (int i = 0; i < chapters.length(); i++) {
                JSONObject chapter = chapters.getJSONObject(i);
                String label = chapter.optString("label", "");
                String chapterName = chapter.optString("title", "No Title");
                String status = chapter.getString("status");
                if (chapter.optBoolean("ignored", false)) {
                    status += "👁";
                }
                if (chapter.optBoolean("read", false)) {
                    status += "📖";
                }
                
                // Check for banned phrases in the chapter's HTML content
                String htmlContent = chapter.optString("html", "");
                boolean containsBanned = false;
                for (String phrase : bannedPhrases) {
                    String trimmedPhrase = phrase.trim();
                    if (!trimmedPhrase.isEmpty() && htmlContent.toLowerCase().contains(trimmedPhrase.toLowerCase())) {
                        containsBanned = true;
                        break;
                    }
                }
                if (containsBanned) {
                    status += "🚫";
                }
                
                String chapterUrl = chapter.getString("url");
                fetchedTableModel.addRow(new Object[]{label, chapterName, "🔗", status, chapterUrl});
            }
        }
    }
    
    // Utility method to refresh chapters for a given book.
    private void loadChaptersForBook(String bookUrl) {
        fetchedTableModel.setRowCount(0);
        JSONArray chapters = BookStorage.getChapters(bookUrl);
        
        // Load banned phrases from BannedPhrases.txt
        List<String> bannedPhrases = new ArrayList<>();
        File bannedFile = new File("BannedPhrases.txt");
        if (bannedFile.exists()) {
            try (BufferedReader br = new BufferedReader(new FileReader(bannedFile))) {
                String line;
                while ((line = br.readLine()) != null) {
                    String trimmedLine = line.trim();
                    if (!trimmedLine.isEmpty()) {
                        bannedPhrases.add(trimmedLine);
                    }
                }
            } catch (IOException ex) {
                ex.printStackTrace();
            }
        }
        
        for (int i = 0; i < chapters.length(); i++) {
            JSONObject chapter = chapters.getJSONObject(i);
            String label = chapter.optString("label", "");
            String chapterName = chapter.optString("title", "No Title");
            String status = chapter.getString("status");
            if (chapter.optBoolean("ignored", false)) {
                status += "👁";
            }
            if (chapter.optBoolean("read", false)) {
                status += "📖";
            }
            
            // Check if chapter's HTML contains banned phrases
            String htmlContent = chapter.optString("html", "");
            boolean containsBanned = false;
            for (String phrase : bannedPhrases) {
                String trimmedPhrase = phrase.trim();
                if (!trimmedPhrase.isEmpty() && htmlContent.toLowerCase().contains(trimmedPhrase.toLowerCase())) {
                    containsBanned = true;
                    break;
                }
            }
            if (containsBanned) {
                status += "🚫";
            }
            
            String chapterUrl = chapter.getString("url");
            fetchedTableModel.addRow(new Object[]{label, chapterName, "🔗", status, chapterUrl});
        }
    }
    
    private void loadWindowSettings() {
        File file = new File(SETTINGS_FILE);
        if (file.exists()) {
            Properties props = new Properties();
            try (FileReader reader = new FileReader(file)) {
                props.load(reader);
                String xStr = props.getProperty("x");
                String yStr = props.getProperty("y");
                fetchDelay = props.getProperty("fetchDelay", "0");
                textSize = props.getProperty("textSize", "16px");
                fetchOnStart = Boolean.parseBoolean(props.getProperty("fetchOnStart", "false"));
                fetchChaptersAuto = Boolean.parseBoolean(props.getProperty("fetchChaptersAuto", "false"));
                removeExtraPagebreaksSetting = Boolean.parseBoolean(props.getProperty("removeExtraPagebreaks", "false"));
                
                // Debug: confirm the value
                System.out.println("Loaded removeExtraPagebreaks: " + removeExtraPagebreaksSetting);
                
                if (xStr != null && yStr != null) {
                    try {
                        int x = Integer.parseInt(xStr);
                        int y = Integer.parseInt(yStr);
                        setLocation(x, y);
                    } catch (NumberFormatException nfe) {
                        setLocationRelativeTo(null);
                    }
                } else {
                    setLocationRelativeTo(null);
                }
            } catch (IOException e) {
                e.printStackTrace();
                setLocationRelativeTo(null);
            }
        } else {
            setLocationRelativeTo(null);
        }
    }


    private void saveWindowSettings() {
        Properties props = new Properties();
        Point p = getLocation();
        props.setProperty("x", Integer.toString(p.x));
        props.setProperty("y", Integer.toString(p.y));
        props.setProperty("fetchDelay", fetchDelay);
        props.setProperty("textSize", textSize);
        props.setProperty("fetchOnStart", Boolean.toString(fetchOnStart));
        props.setProperty("fetchChaptersAuto", Boolean.toString(fetchChaptersAuto));
        props.setProperty("removeExtraPagebreaks", Boolean.toString(removeExtraPagebreaksSetting));
        try (FileWriter writer = new FileWriter(SETTINGS_FILE)) {
            props.store(writer, "Window position settings, fetch delay, text size, fetch options, and extra pagebreak removal");
        } catch (IOException e) {
            // Optionally log error.
        }
    }
    
    // Update the text size in the HTML pane by modifying the HTMLEditorKit's stylesheet.
    private void updateTextSize() {
        HTMLEditorKit kit = new HTMLEditorKit();
        StyleSheet styleSheet = kit.getStyleSheet();
        styleSheet.addRule("body { font-size: " + textSize + "; }");
        chapterContentEditor.setEditorKit(kit);
        String currentText = chapterContentEditor.getText();
        chapterContentEditor.setText(currentText);
    }
    
    // New method: Show the Fetch Settings dialog.
    private void showFetchSettingsDialog() {
        JPanel panel = new JPanel(new GridLayout(2, 1, 5, 5));
        JCheckBox fetchOnStartBox = new JCheckBox("Fetch on start", fetchOnStart);
        JCheckBox fetchChaptersAutoBox = new JCheckBox("Fetch chapters automatically", fetchChaptersAuto);
        panel.add(fetchOnStartBox);
        panel.add(fetchChaptersAutoBox);
        
        int result = JOptionPane.showConfirmDialog(this, panel, "Fetch Settings", JOptionPane.OK_CANCEL_OPTION);
        if (result == JOptionPane.OK_OPTION) {
            fetchOnStart = fetchOnStartBox.isSelected();
            fetchChaptersAuto = fetchChaptersAutoBox.isSelected();
            saveWindowSettings();
        }
    }
    
    // New helper method: update the chapter content display based on current raw HTML, banned phrases, and extra pagebreak removal setting.
    private void updateChapterContentDisplay() {
        if (!currentRawHtml.isEmpty()) {
            String processedHtml = processBannedPhrases(currentRawHtml);
            if (removeExtraPagebreaksSetting) {
                // Remove paragraphs that are empty or contain only &nbsp; (with optional whitespace)
                processedHtml = processedHtml.replaceAll("(?i)<p[^>]*>\\s*(?:&nbsp;\\s*)*</p>", "");
                // Collapse multiple <br> tags into one.
                processedHtml = processedHtml.replaceAll("(?i)(<br\\s*/?>\\s*){2,}", "<br>");
            }
            chapterContentEditor.setText(processedHtml);
            chapterContentEditor.setCaretPosition(0);
        }
    }
    
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new RoyalRip().setVisible(true));
    }
}
