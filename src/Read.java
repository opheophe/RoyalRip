import javax.swing.*;
import java.awt.*;
import java.awt.event.*;

public class Read extends JPanel {

    private JEditorPane htmlPane;
    private JButton exportButton;
    private JButton addBannedButton;
    private JButton nextPageButton;

    public Read() {
        setLayout(new BorderLayout());
        
        // Button panel with same FlowLayout as other panes.
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 2));
        exportButton = new JButton("Export to HTML");
        addBannedButton = new JButton("Add banned phrase");
        nextPageButton = new JButton("Next page");
        
        // Placeholder actions.
        exportButton.addActionListener(e -> {
            // TODO: Export functionality.
        });
        addBannedButton.addActionListener(e -> {
            // TODO: Add banned phrase functionality.
        });
        nextPageButton.addActionListener(e -> {
            // TODO: Next page functionality.
        });
        
        buttonPanel.add(exportButton);
        buttonPanel.add(addBannedButton);
        buttonPanel.add(nextPageButton);
        add(buttonPanel, BorderLayout.NORTH);
        
        htmlPane = new JEditorPane();
        htmlPane.setContentType("text/html");
        htmlPane.setEditable(false);
        int textSize = Settings.textSize;
        String initialHtml = "<html><head><style>body { font-size: " + textSize + "px; }</style></head><body></body></html>";
        htmlPane.setText(initialHtml);
        
        JScrollPane scrollPane = new JScrollPane(htmlPane);
        add(scrollPane, BorderLayout.CENTER);
    }
    
    public void setContent(String html) {
        htmlPane.setText(html);
    }
}
