import javax.swing.*;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;

public class BannedPhrases extends JFrame {
    private static final long serialVersionUID = 1L;
    
    // File names
    private static final String BANNED_FILE = "BannedPhrases.txt";
    private static final String IGNORED_FILE = "IgnoredPhrases.txt";
    private static final String RULES_FILE = "rules.ini";
    private static final String BOOKS_FILE = "books.json";
    
    // Left pane: two tables for banned and ignored phrases.
    private DefaultTableModel bannedTableModel;
    private JTable bannedTable;
    private DefaultTableModel ignoredTableModel;
    private JTable ignoredTable;
    
    // Right pane: chapter text table (with Score and Text columns).
    private DefaultTableModel rightTableModel;
    private JTable rightTable;
    private TableRowSorter<DefaultTableModel> rightRowSorter;
    
    // Middle pane components.
    private JTextField minLengthField;
    private JTextField maxLengthField;
    private JTextArea regexTextArea;
    private JButton saveRulesButton;
    private JButton applyRulesButton;
    
    // Right pane buttons.
    private JButton fetchChaptersButton;
    private JButton addToBanButton;
    private JButton addToIgnoreButton;
    
    // Left pane "Sort" button.
    private JButton sortButton;
    
    public BannedPhrases() {
        setTitle("Set Banned Phrases");
        setSize(1600, 600);
        setLocationRelativeTo(null);
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        
        // ----- LEFT PANE -----
        bannedTableModel = new DefaultTableModel(new Object[]{"Banned phrases"}, 0) {
            /**
			 * 
			 */
			private static final long serialVersionUID = 1L;

			@Override
            public boolean isCellEditable(int row, int column) { 
                return true; 
            }
        };
        loadBannedPhrases();
        bannedTable = new JTable(bannedTableModel);
        JScrollPane bannedScrollPane = new JScrollPane(bannedTable);
        
        ignoredTableModel = new DefaultTableModel(new Object[]{"Ignored Phrases"}, 0) {
            /**
			 * 
			 */
			private static final long serialVersionUID = 1L;

			@Override
            public boolean isCellEditable(int row, int column) { 
                return true; 
            }
        };
        loadIgnoredPhrases();
        ignoredTable = new JTable(ignoredTableModel);
        JScrollPane ignoredScrollPane = new JScrollPane(ignoredTable);
        
        JSplitPane leftSplitPane = new JSplitPane(JSplitPane.VERTICAL_SPLIT, bannedScrollPane, ignoredScrollPane);
        leftSplitPane.setResizeWeight(0.5);
        
        final JButton purgeDuplicatesButton = new JButton("Purge duplicates");
        final JButton saveLeftButton = new JButton("Save");
        sortButton = new JButton("Sort");
        JPanel leftButtonPanel = new JPanel();
        leftButtonPanel.add(purgeDuplicatesButton);
        leftButtonPanel.add(saveLeftButton);
        leftButtonPanel.add(sortButton);
        
        JPanel leftPanel = new JPanel(new BorderLayout());
        leftPanel.add(leftSplitPane, BorderLayout.CENTER);
        leftPanel.add(leftButtonPanel, BorderLayout.SOUTH);
        
        // ----- RIGHT PANE -----
        rightTableModel = new DefaultTableModel(new Object[]{"Score", "Text"}, 0) {
            /**
			 * 
			 */
			private static final long serialVersionUID = 1L;

			@Override
            public boolean isCellEditable(int row, int column) { 
                return column == 1; 
            }
        };
        rightTable = new JTable(rightTableModel);
        rightTable.getColumnModel().getColumn(0).setPreferredWidth(80);
        rightTable.getColumnModel().getColumn(0).setMaxWidth(80);
        DefaultTableCellRenderer scoreRenderer = new DefaultTableCellRenderer();
        scoreRenderer.setBackground(Color.LIGHT_GRAY);
        scoreRenderer.setFont(scoreRenderer.getFont().deriveFont(Font.BOLD));
        rightTable.getColumnModel().getColumn(0).setCellRenderer(scoreRenderer);
        rightTable.getColumnModel().getColumn(1).setCellRenderer(new WrappingRenderer());
        
        rightRowSorter = new TableRowSorter<>(rightTableModel);
        rightRowSorter.setComparator(0, (o1, o2) -> {
            int n1 = 0, n2 = 0;
            try { n1 = Integer.parseInt(o1.toString()); } catch(NumberFormatException e) {}
            try { n2 = Integer.parseInt(o2.toString()); } catch(NumberFormatException e) {}
            return Integer.compare(n1, n2);
        });
        rightTable.setRowSorter(rightRowSorter);
        ArrayList<RowSorter.SortKey> rightSortKeys = new ArrayList<>();
        rightSortKeys.add(new RowSorter.SortKey(0, SortOrder.DESCENDING));
        rightRowSorter.setSortKeys(rightSortKeys);
        rightRowSorter.sort();
        
        JScrollPane rightScrollPane = new JScrollPane(rightTable);
        rightTable.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        
        fetchChaptersButton = new JButton("Fetch chapters");
        fetchChaptersButton.addActionListener(e -> fetchAllChapters());
        addToBanButton = new JButton("Add to ban");
        addToBanButton.addActionListener(e -> addSelectedToBanned());
        addToIgnoreButton = new JButton("Add to ignore");
        addToIgnoreButton.addActionListener(e -> addSelectedToIgnored());
        JPanel rightButtonPanel = new JPanel();
        rightButtonPanel.add(fetchChaptersButton);
        rightButtonPanel.add(addToBanButton);
        rightButtonPanel.add(addToIgnoreButton);
        
        JPanel rightPanel = new JPanel(new BorderLayout());
        rightPanel.add(rightScrollPane, BorderLayout.CENTER);
        rightPanel.add(rightButtonPanel, BorderLayout.SOUTH);
        
        // ----- MIDDLE PANE -----
        JPanel variablePanel = new JPanel(new GridLayout(2, 2, 10, 10));
        variablePanel.add(new JLabel("Min length:"));
        minLengthField = new JTextField();
        variablePanel.add(minLengthField);
        variablePanel.add(new JLabel("Max length:"));
        maxLengthField = new JTextField();
        variablePanel.add(maxLengthField);
        
        regexTextArea = new JTextArea();
        regexTextArea.setLineWrap(true);
        regexTextArea.setWrapStyleWord(true);
        JScrollPane regexScrollPane = new JScrollPane(regexTextArea);
        JPanel regexPanel = new JPanel(new BorderLayout());
        regexPanel.add(new JLabel("Regex expressions:"), BorderLayout.NORTH);
        regexPanel.add(regexScrollPane, BorderLayout.CENTER);
        saveRulesButton = new JButton("Save rules");
        applyRulesButton = new JButton("Apply rules");
        JPanel rulesButtonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        rulesButtonPanel.add(saveRulesButton);
        rulesButtonPanel.add(applyRulesButton);
        regexPanel.add(rulesButtonPanel, BorderLayout.SOUTH);
        
        JPanel middlePanel = new JPanel(new BorderLayout());
        middlePanel.add(variablePanel, BorderLayout.NORTH);
        middlePanel.add(regexPanel, BorderLayout.CENTER);
        
        // ----- MAIN PANEL -----
        JPanel mainPanel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.BOTH;
        gbc.gridy = 0;
        gbc.weighty = 1.0;
        
        gbc.gridx = 0;
        gbc.weightx = 0.35;
        mainPanel.add(leftPanel, gbc);
        
        gbc.gridx = 1;
        gbc.weightx = 0.30;
        mainPanel.add(middlePanel, gbc);
        
        gbc.gridx = 2;
        gbc.weightx = 0.35;
        mainPanel.add(rightPanel, gbc);
        
        setContentPane(mainPanel);
        
        loadRules();
        
        // ----- BUTTON ACTIONS -----
        purgeDuplicatesButton.addActionListener(e -> {
            purgeDuplicates();
            purgeDuplicatesIgnored();
        });
        saveLeftButton.addActionListener(e -> saveAll());
        sortButton.addActionListener(e -> sortAndSaveLeftLists());
        
        saveRulesButton.addActionListener(e -> {
            Properties rules = new Properties();
            rules.setProperty("minLength", minLengthField.getText().trim());
            rules.setProperty("maxLength", maxLengthField.getText().trim());
            rules.setProperty("regexRules", regexTextArea.getText());
            try (FileWriter writer = new FileWriter(RULES_FILE)) {
                rules.store(writer, "Regex Rules and Length Constraints");
            } catch (IOException ex) {
                ex.printStackTrace();
                JOptionPane.showMessageDialog(BannedPhrases.this, "Error saving rules: " + ex.getMessage());
            }
        });
        
        // "Apply rules": Process right table rows.
        applyRulesButton.addActionListener(e -> {
            int min, max;
            try {
                min = Integer.parseInt(minLengthField.getText().trim());
                max = Integer.parseInt(maxLengthField.getText().trim());
            } catch (NumberFormatException ex) {
                JOptionPane.showMessageDialog(BannedPhrases.this,
                        "Please enter valid integer values for Min and Max length.",
                        "Invalid Input", JOptionPane.WARNING_MESSAGE);
                return;
            }
            String regexText = regexTextArea.getText();
            String[] regexRules = regexText.split("\\n");
            // Iterate backward for safe removal.
            for (int i = rightTableModel.getRowCount() - 1; i >= 0; i--) {
                String cellText = (String) rightTableModel.getValueAt(i, 1);
                String plain = cellText.replaceAll("<[^>]*>", "").trim();
                int score = 0;
                for (String rule : regexRules) {
                    rule = rule.trim();
                    if (!rule.isEmpty()) {
                        try {
                            Pattern pattern = Pattern.compile(rule, Pattern.CASE_INSENSITIVE);
                            Matcher matcher = pattern.matcher(plain);
                            if (matcher.find()) {
                                score++;
                            }
                        } catch (Exception ex) {
                            // Ignore invalid regex.
                        }
                    }
                }
                // Remove rows that fully match any banned phrase.
                boolean isBanned = false;
                for (int j = 0; j < bannedTableModel.getRowCount(); j++) {
                    String bannedPhrase = ((String) bannedTableModel.getValueAt(j, 0)).trim();
                    if (!bannedPhrase.isEmpty() && plain.equalsIgnoreCase(bannedPhrase)) {
                        isBanned = true;
                        break;
                    }
                }
                if (isBanned) {
                    rightTableModel.removeRow(i);
                    continue;
                }
                // Remove rows that fully match any ignored phrase.
                boolean isIgnored = false;
                for (int j = 0; j < ignoredTableModel.getRowCount(); j++) {
                    String ignoredPhrase = ((String) ignoredTableModel.getValueAt(j, 0)).trim();
                    if (!ignoredPhrase.isEmpty() && plain.equalsIgnoreCase(ignoredPhrase)) {
                        isIgnored = true;
                        break;
                    }
                }
                if (isIgnored) {
                    rightTableModel.removeRow(i);
                    continue;
                }
                rightTableModel.setValueAt(plain, i, 1);
                rightTableModel.setValueAt(score, i, 0);
            }
            rightRowSorter.sort();
        });
        
        // ----- Right Pane Button Actions -----
        addToBanButton.addActionListener(e -> addSelectedToBanned());
        addToIgnoreButton.addActionListener(e -> addSelectedToIgnored());
    }
    
    // ----- Method to sort and save the left lists.
    private void sortAndSaveLeftLists() {
        purgeDuplicates();
        purgeDuplicatesIgnored();
        saveBannedPhrases();
        saveIgnoredPhrases();
    }
    
    // ----- Methods to add selected rows from right table to banned phrases -----
    private void addSelectedToBanned() {
        int[] viewRows = rightTable.getSelectedRows();
        if (viewRows.length == 0) return;
        for (int viewRow : viewRows) {
            int modelRow = rightTable.convertRowIndexToModel(viewRow);
            String cellText = (String) rightTableModel.getValueAt(modelRow, 1);
            String plain = cellText.replaceAll("<[^>]*>", "").trim();
            if (plain.isEmpty()) continue;
            boolean duplicate = false;
            for (int i = 0; i < bannedTableModel.getRowCount(); i++) {
                String existing = (String) bannedTableModel.getValueAt(i, 0);
                if (existing != null && !existing.trim().isEmpty() && plain.equalsIgnoreCase(existing.trim())) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                bannedTableModel.addRow(new Object[]{plain});
            }
        }
        purgeDuplicates();
        saveBannedPhrases();
        applyRulesButton.doClick();
        if (rightTableModel.getRowCount() > 0) {
            rightTable.setRowSelectionInterval(0, 0);
        }
    }
    
    // ----- Methods to add selected rows from right table to ignored phrases -----
    private void addSelectedToIgnored() {
        int[] viewRows = rightTable.getSelectedRows();
        if (viewRows.length == 0) return;
        for (int viewRow : viewRows) {
            int modelRow = rightTable.convertRowIndexToModel(viewRow);
            String cellText = (String) rightTableModel.getValueAt(modelRow, 1);
            String plain = cellText.replaceAll("<[^>]*>", "").trim();
            if (plain.isEmpty()) continue;
            boolean duplicate = false;
            for (int i = 0; i < ignoredTableModel.getRowCount(); i++) {
                String existing = (String) ignoredTableModel.getValueAt(i, 0);
                if (existing != null && !existing.trim().isEmpty() && plain.equalsIgnoreCase(existing.trim())) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                ignoredTableModel.addRow(new Object[]{plain});
            }
        }
        purgeDuplicatesIgnored();
        saveIgnoredPhrases();
        applyRulesButton.doClick();
        if (rightTableModel.getRowCount() > 0) {
            rightTable.setRowSelectionInterval(0, 0);
        }
    }
    
    // ----- Custom cell renderer for wrapping text in the right table -----
    class WrappingRenderer extends JTextArea implements TableCellRenderer {
        /**
		 * 
		 */
		private static final long serialVersionUID = 1L;
		public WrappingRenderer() {
            setLineWrap(true);
            setWrapStyleWord(true);
            setOpaque(true);
        }
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value,
                                                       boolean isSelected, boolean hasFocus,
                                                       int row, int column) {
            setText(value != null ? value.toString() : "");
            setFont(table.getFont());
            if (isSelected) {
                setBackground(table.getSelectionBackground());
                setForeground(table.getSelectionForeground());
            } else {
                setBackground(table.getBackground());
                setForeground(table.getForeground());
            }
            setSize(table.getColumnModel().getColumn(column).getWidth(), Integer.MAX_VALUE);
            int preferredHeight = getPreferredSize().height;
            if (table.getRowHeight(row) != preferredHeight) {
                table.setRowHeight(row, preferredHeight);
            }
            return this;
        }
    }
    
    // ----- Data Loading and Saving Methods -----
    private void loadBannedPhrases() {
        bannedTableModel.setRowCount(0);
        File file = new File(BANNED_FILE);
        if (file.exists()) {
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String trimmedLine = line.trim();  // Trim the line first
                    if (!trimmedLine.isEmpty()) {
                        bannedTableModel.addRow(new Object[]{trimmedLine});
                    }
                }
            } catch (IOException ex) {
                ex.printStackTrace();
                JOptionPane.showMessageDialog(this, "Error loading banned phrases: " + ex.getMessage());
            }
        }
        bannedTableModel.addRow(new Object[]{""});
    }


    
    private void loadIgnoredPhrases() {
        ignoredTableModel.setRowCount(0);
        File file = new File(IGNORED_FILE);
        if (file.exists()) {
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    ignoredTableModel.addRow(new Object[]{line});
                }
            } catch (IOException ex) {
                ex.printStackTrace();
                JOptionPane.showMessageDialog(this, "Error loading ignored phrases: " + ex.getMessage());
            }
        }
        ignoredTableModel.addRow(new Object[]{""});
    }
    
    private void saveBannedPhrases() {
        try (PrintWriter writer = new PrintWriter(new FileWriter(BANNED_FILE))) {
            for (int i = 0; i < bannedTableModel.getRowCount(); i++) {
                String cell = (String) bannedTableModel.getValueAt(i, 0);
                String plain = cell.replaceAll("<[^>]*>", "").trim();
                if (!plain.isEmpty()) {
                    writer.println(plain);
                }
            }
        } catch (IOException ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(this, "Error saving banned phrases: " + ex.getMessage());
        }
    }
    
    private void saveIgnoredPhrases() {
        try (PrintWriter writer = new PrintWriter(new FileWriter(IGNORED_FILE))) {
            for (int i = 0; i < ignoredTableModel.getRowCount(); i++) {
                String cell = (String) ignoredTableModel.getValueAt(i, 0);
                String plain = cell.replaceAll("<[^>]*>", "").trim();
                if (!plain.isEmpty()) {
                    writer.println(plain);
                }
            }
        } catch (IOException ex) {
            ex.printStackTrace();
            JOptionPane.showMessageDialog(this, "Error saving ignored phrases: " + ex.getMessage());
        }
    }
    
    private void saveAll() {
        saveBannedPhrases();
        saveIgnoredPhrases();
    }
    
    private void purgeDuplicates() {
        Set<String> unique = new LinkedHashSet<>();
        for (int i = 0; i < bannedTableModel.getRowCount(); i++) {
            String cell = (String) bannedTableModel.getValueAt(i, 0);
            String plain = cell.replaceAll("<[^>]*>", "").trim();
            if (!plain.isEmpty()) {
                unique.add(plain);
            }
        }
        bannedTableModel.setRowCount(0);
        ArrayList<String> sorted = new ArrayList<>(unique);
        Collections.sort(sorted, String.CASE_INSENSITIVE_ORDER);
        for (String line : sorted) {
            bannedTableModel.addRow(new Object[]{line});
        }
        bannedTableModel.addRow(new Object[]{""});
    }
    
    private void purgeDuplicatesIgnored() {
        Set<String> unique = new LinkedHashSet<>();
        for (int i = 0; i < ignoredTableModel.getRowCount(); i++) {
            String cell = (String) ignoredTableModel.getValueAt(i, 0);
            String plain = cell.replaceAll("<[^>]*>", "").trim();
            if (!plain.isEmpty()) {
                unique.add(plain);
            }
        }
        ignoredTableModel.setRowCount(0);
        ArrayList<String> sorted = new ArrayList<>(unique);
        Collections.sort(sorted, String.CASE_INSENSITIVE_ORDER);
        for (String line : sorted) {
            ignoredTableModel.addRow(new Object[]{line});
        }
        ignoredTableModel.addRow(new Object[]{""});
    }
    
    private void loadRules() {
        File file = new File(RULES_FILE);
        if (file.exists()) {
            Properties rules = new Properties();
            try (FileReader reader = new FileReader(file)) {
                rules.load(reader);
                String minLength = rules.getProperty("minLength");
                String maxLength = rules.getProperty("maxLength");
                String regexRules = rules.getProperty("regexRules");
                if (minLength != null) {
                    minLengthField.setText(minLength);
                }
                if (maxLength != null) {
                    maxLengthField.setText(maxLength);
                }
                if (regexRules != null) {
                    regexTextArea.setText(regexRules);
                }
            } catch (IOException ex) {
                ex.printStackTrace();
            }
        }
    }
    
    // ----- Fetch All Chapters -----
    private void fetchAllChapters() {
        JDialog progressDialog = new JDialog(this, "Fetching Chapters", true);
        progressDialog.setLayout(new GridBagLayout());
        GridBagConstraints pgbc = new GridBagConstraints();
        pgbc.fill = GridBagConstraints.HORIZONTAL;
        pgbc.insets = new Insets(5, 5, 5, 5);
        
        JLabel bookLabel = new JLabel("Book: 0 of 0");
        JProgressBar bookProgressBar = new JProgressBar(0, 0);
        JLabel chapterLabel = new JLabel("Chapter: 0 of 0");
        JProgressBar chapterProgressBar = new JProgressBar(0, 0);
        
        pgbc.gridx = 0;
        pgbc.gridy = 0;
        progressDialog.add(bookLabel, pgbc);
        pgbc.gridx = 1;
        progressDialog.add(bookProgressBar, pgbc);
        pgbc.gridx = 0;
        pgbc.gridy = 1;
        progressDialog.add(chapterLabel, pgbc);
        pgbc.gridx = 1;
        progressDialog.add(chapterProgressBar, pgbc);
        
        progressDialog.setSize(400, 150);
        progressDialog.setLocationRelativeTo(this);
        
        SwingWorker<Void, Void> worker = new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                ArrayList<String> eligibleParagraphs = new ArrayList<>();
                
                File file = new File(BOOKS_FILE);
                if (!file.exists()) {
                    JOptionPane.showMessageDialog(BannedPhrases.this, "books.json not found.");
                    return null;
                }
                String content = new String(Files.readAllBytes(Paths.get(BOOKS_FILE)), StandardCharsets.UTF_8);
                JSONObject booksData = new JSONObject(content);
                
                ArrayList<String> bookKeys = new ArrayList<>();
                Iterator<String> it = booksData.keys();
                while (it.hasNext()){
                    bookKeys.add(it.next());
                }
                int totalBooks = bookKeys.size();
                bookProgressBar.setMaximum(totalBooks);
                
                for (int b = 0; b < totalBooks; b++) {
                    String key = bookKeys.get(b);
                    bookLabel.setText("Book: " + (b+1) + " of " + totalBooks);
                    bookProgressBar.setValue(b+1);
                    
                    JSONObject book = booksData.getJSONObject(key);
                    JSONArray chapters = book.getJSONArray("chapters");
                    int totalChapters = chapters.length();
                    chapterProgressBar.setMaximum(totalChapters);
                    
                    for (int c = 0; c < totalChapters; c++) {
                        chapterLabel.setText("Chapter: " + (c+1) + " of " + totalChapters);
                        chapterProgressBar.setValue(c+1);
                        JSONObject chapter = chapters.getJSONObject(c);
                        if (chapter.optBoolean("ignored", false)) continue;
                        
                        String htmlContent = chapter.optString("html", "");
                        String[] paragraphs = htmlContent.split("(?i)</p>");
                        
                        int min, max;
                        try {
                            min = Integer.parseInt(minLengthField.getText().trim());
                            max = Integer.parseInt(maxLengthField.getText().trim());
                        } catch (NumberFormatException ex) {
                            continue;
                        }
                        String regexText = regexTextArea.getText();
                        String[] regexRules = regexText.split("\\n");
                        
                        for (String para : paragraphs) {
                            String[] lines = para.split("\\n");
                            for (String line : lines) {
                                String plain = line.replaceAll("<[^>]*>", "").trim();
                                if (plain.isEmpty()) continue;
                                if (plain.length() < min || plain.length() > max) continue;
                                boolean regexMatch = false;
                                for (String rule : regexRules) {
                                    rule = rule.trim();
                                    if (!rule.isEmpty()){
                                        try {
                                            Pattern pattern = Pattern.compile(rule, Pattern.CASE_INSENSITIVE);
                                            Matcher matcher = pattern.matcher(plain);
                                            if (matcher.find()){
                                                regexMatch = true;
                                                break;
                                            }
                                        } catch(Exception ex) {}
                                    }
                                }
                                if (!regexMatch) continue;
                                
                                // Exclude if the plain text fully matches any banned phrase.
                                boolean isBanned = false;
                                for (int i = 0; i < bannedTableModel.getRowCount(); i++) {
                                    String bannedPhrase = ((String) bannedTableModel.getValueAt(i, 0)).trim();
                                    if (!bannedPhrase.isEmpty() && plain.equalsIgnoreCase(bannedPhrase)) {
                                        isBanned = true;
                                        break;
                                    }
                                }
                                if (isBanned) continue;
                                
                                // Exclude if the plain text fully matches any ignored phrase.
                                boolean isIgnored = false;
                                for (int i = 0; i < ignoredTableModel.getRowCount(); i++) {
                                    String ignoredPhrase = ((String) ignoredTableModel.getValueAt(i, 0)).trim();
                                    if (!ignoredPhrase.isEmpty() && plain.equalsIgnoreCase(ignoredPhrase)) {
                                        isIgnored = true;
                                        break;
                                    }
                                }
                                if (isIgnored) continue;
                                
                                eligibleParagraphs.add(plain);
                            }
                        }
                    }
                }
                SwingUtilities.invokeLater(() -> {
                    rightTableModel.setRowCount(0);
                    for (String para : eligibleParagraphs) {
                        rightTableModel.addRow(new Object[]{"", para});
                    }
                    rightRowSorter.sort();
                });
                return null;
            }
            
            @Override
            protected void done() {
                progressDialog.dispose();
            }
        };
        worker.execute();
        progressDialog.setVisible(true);
    }
    
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new BannedPhrases().setVisible(true));
    }
}
