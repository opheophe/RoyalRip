import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;

public class Banned {

    public static void showEditor(Component parent) {
        // Create a modal dialog.
        JDialog dialog = new JDialog(SwingUtilities.getWindowAncestor(parent), "Edit Banned Phrases", Dialog.ModalityType.APPLICATION_MODAL);
        dialog.setLayout(new BorderLayout(10, 10));

        // Create a text area with a scroll pane.
        JTextArea textArea = new JTextArea();
        JScrollPane scrollPane = new JScrollPane(textArea);
        // Set a default preferred size.
        scrollPane.setPreferredSize(new Dimension(500, 400));
        dialog.add(scrollPane, BorderLayout.CENTER);

        // Load the banned phrases file.
        File file = new File("BannedPhrases.txt");
        if (file.exists()) {
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                textArea.read(reader, null);
            } catch (IOException e) {
                JOptionPane.showMessageDialog(dialog, "Error loading banned phrases: " + e.getMessage(),
                        "Error", JOptionPane.ERROR_MESSAGE);
            }
        } else {
            textArea.setText("");
        }

        // Button panel for Save and Cancel.
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        JButton saveButton = new JButton("Save");
        JButton cancelButton = new JButton("Cancel");
        buttonPanel.add(saveButton);
        buttonPanel.add(cancelButton);
        dialog.add(buttonPanel, BorderLayout.SOUTH);

        // Save action: write file, save dialog size to INI, then close.
        saveButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
                    textArea.write(writer);
                } catch (IOException ex) {
                    JOptionPane.showMessageDialog(dialog, "Error saving banned phrases: " + ex.getMessage(),
                            "Error", JOptionPane.ERROR_MESSAGE);
                }
                Dimension d = dialog.getSize();
                Settings.saveBannedSize(d.width, d.height);
                dialog.dispose();
            }
        });

        // Cancel action: save dialog size to INI and close.
        cancelButton.addActionListener(new ActionListener() {
            public void actionPerformed(ActionEvent e) {
                Dimension d = dialog.getSize();
                Settings.saveBannedSize(d.width, d.height);
                dialog.dispose();
            }
        });

        // Restore the dialog's previous size if available.
        Dimension storedSize = Settings.getBannedSize();
        if (storedSize != null) {
            dialog.setSize(storedSize);
        } else {
            dialog.setPreferredSize(new Dimension(500, 400));
            dialog.pack();
        }
        dialog.setLocationRelativeTo(parent);
        dialog.setVisible(true);
    }
}
