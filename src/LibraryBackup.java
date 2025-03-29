import java.io.*;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Comparator;

public class LibraryBackup {

    // Directory where backups are stored
    private static final String BACKUP_DIR = "backups";
    // Retention policy: keep last 7 backups
    private static final int MAX_BACKUPS = 5;
    // DateTime format for backup file names, e.g., "2025-03-29_14-30-15"
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");

    public static void backupLibrary(String libraryJson) {
        try {
            // Ensure backup directory exists
            Files.createDirectories(Paths.get(BACKUP_DIR));
            // Generate backup file name using current date and time
            String fileName = "library_backup_" + LocalDateTime.now().format(DATE_TIME_FORMAT) + ".json";
            Path backupPath = Paths.get(BACKUP_DIR, fileName);

            // Write the library JSON data to the backup file
            Files.write(backupPath, libraryJson.getBytes());
            System.out.println("Backup created: " + backupPath.toString());

            // Rotate backups: list all backup files and delete the oldest if over limit
            File dir = new File(BACKUP_DIR);
            File[] backups = dir.listFiles((d, name) -> name.startsWith("library_backup_") && name.endsWith(".json"));
            if (backups != null && backups.length > MAX_BACKUPS) {
                Arrays.sort(backups, Comparator.comparing(File::getName));
                // Delete the oldest backups exceeding the maximum allowed
                for (int i = 0; i < backups.length - MAX_BACKUPS; i++) {
                    if (backups[i].delete()) {
                        System.out.println("Deleted old backup: " + backups[i].getName());
                    }
                }
            }
        } catch (IOException ex) {
            System.err.println("Error during backup: " + ex.getMessage());
        }
    }

    public static void runBackupProcess() {
        try {
            // Build a command to run the backup process.
            String classpath = System.getProperty("java.class.path");
            ProcessBuilder pb = new ProcessBuilder("java", "-cp", classpath, "LibraryBackup");
            pb.inheritIO();  // optionally inherit IO so that backup messages show in the console
            Process process = pb.start();
        } catch (IOException ex) {
            ex.printStackTrace();
        }
    }

    public static void main(String[] args) {
        // Example library JSON data. Replace with actual data retrieval.
        String libraryJson = Library.loadBookDataArray().toString();
        backupLibrary(libraryJson);
    }
}
