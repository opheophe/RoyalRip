import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.Transferable;
import java.util.Random;

public class Test {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new Test().createAndShowGUI());
    }

    private void createAndShowGUI() {
        JFrame frame = new JFrame("Draggable Row Table");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

        // Define column names
        String[] columnNames = {"Column 1", "Column 2", "Column 3", "Column 4", "Column 5"};

        // Create data array for 10 rows and 5 columns with random data
        Object[][] data = new Object[10][5];
        Random random = new Random();
        for (int i = 0; i < data.length; i++) {
            for (int j = 0; j < data[i].length; j++) {
                data[i][j] = random.nextInt(100);
            }
        }

        // Create the table with the model
        DefaultTableModel model = new DefaultTableModel(data, columnNames);
        JTable table = new JTable(model);

        // Enable drag and drop for rows
        table.setDragEnabled(true);
        table.setDropMode(DropMode.INSERT_ROWS);
        table.setTransferHandler(new TableRowTransferHandler());

        // Add the table to a scroll pane and set up the frame
        JScrollPane scrollPane = new JScrollPane(table);
        frame.add(scrollPane, BorderLayout.CENTER);
        frame.setSize(500, 300);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }
}

/**
 * A TransferHandler that supports dragging and dropping rows within a JTable.
 */
class TableRowTransferHandler extends TransferHandler {
    // Use DataFlavor from java.awt.datatransfer to represent an Integer
    private final DataFlavor localObjectFlavor = new DataFlavor(Integer.class, "Integer Row Index");

    @Override
    protected Transferable createTransferable(JComponent c) {
        JTable table = (JTable) c;
        int row = table.getSelectedRow();
        return new TableRowTransferable(row);
    }

    @Override
    public int getSourceActions(JComponent c) {
        return MOVE;
    }

    @Override
    public boolean canImport(TransferSupport info) {
        return info.isDrop() && info.isDataFlavorSupported(localObjectFlavor);
    }

    @Override
    public boolean importData(TransferSupport info) {
        if (!info.isDrop()) {
            return false;
        }

        JTable target = (JTable) info.getComponent();
        JTable.DropLocation dl = (JTable.DropLocation) info.getDropLocation();
        int dropRow = dl.getRow();
        DefaultTableModel model = (DefaultTableModel) target.getModel();
        int max = model.getRowCount();
        if (dropRow < 0 || dropRow > max) {
            dropRow = max;
        }

        try {
            Integer rowFrom = (Integer) info.getTransferable().getTransferData(localObjectFlavor);
            if (rowFrom != -1 && rowFrom != dropRow) {
                // Get row data from the source row
                Object[] rowData = new Object[target.getColumnCount()];
                for (int col = 0; col < target.getColumnCount(); col++) {
                    rowData[col] = model.getValueAt(rowFrom, col);
                }
                // Remove the row from its original position
                model.removeRow(rowFrom);
                // Adjust dropRow index if needed
                if (dropRow > rowFrom) {
                    dropRow--;
                }
                // Insert the row data at the drop location
                model.insertRow(dropRow, rowData);
                // Reselect the moved row
                target.getSelectionModel().setSelectionInterval(dropRow, dropRow);
                return true;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return false;
    }
}

/**
 * A simple Transferable implementation for transferring a row index.
 */
class TableRowTransferable implements Transferable {
    private final Integer rowIndex;
    private final DataFlavor[] flavors = { new DataFlavor(Integer.class, "Integer Row Index") };

    public TableRowTransferable(Integer rowIndex) {
        this.rowIndex = rowIndex;
    }

    @Override
    public DataFlavor[] getTransferDataFlavors() {
        return flavors;
    }

    @Override
    public boolean isDataFlavorSupported(DataFlavor flavor) {
        return flavor.equals(flavors[0]);
    }

    @Override
    public Object getTransferData(DataFlavor flavor) {
        if (!isDataFlavorSupported(flavor)) {
            return null;
        }
        return rowIndex;
    }
}
