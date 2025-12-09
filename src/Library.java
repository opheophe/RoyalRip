import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import java.nio.file.StandardCopyOption;

public class Library {

    public static class Book {
        public long id;
        public String url;
        public String author;
        public String name;
        public boolean complete;
        // New fields
        public boolean read;
        public boolean fetched;
        public int chapterCount;
        
        public JSONArray chaptersData; // Detailed chapters loaded from the separate file

        public Book(long id, String url, String author, String name, boolean complete,
                    boolean read, boolean fetched, int chapterCount,
                    JSONArray chaptersData) {
            this.id = id;
            this.url = url;
            this.author = author;
            this.name = name;
            this.complete = complete;
            this.read = read;
            this.fetched = fetched;
            this.chapterCount = chapterCount;
            this.chaptersData = chaptersData;
        }

        public int getChapterCount() {
            return chapterCount;
        }

        public String getStatus() {
            StringBuilder status = new StringBuilder("<html>");
            if (complete) {
                status.append("<span style='color: #ff9900;'>🏆</span>");
            }
            if (fetched) {
                status.append("<span style='color: green;'>✔</span>");
            }
            if (read) {
                status.append("<span style='color: blue;'>📖</span>");
            }
            status.append("</html>");
            return status.toString();
        }

    }

    public static void updateStatus(long id) {
        // Load the chapters from the separate file.
        JSONArray chapters = loadBookChapters(id);
        int count = chapters.length();
        
        boolean foundNonIgnored = false;
        boolean allNonIgnoredRead = true;

        boolean allFetched = true;
        
        // Iterate over each chapter.
        for (int i = 0; i < count; i++) {
            JSONObject chapter = chapters.getJSONObject(i);
            boolean ignored = chapter.optBoolean("ignored", false);
            boolean read = chapter.optBoolean("read", false);
            String html = chapter.optString("html", "").trim();
            
            if (!ignored) {
                foundNonIgnored = true;
                if (!read) {
                    allNonIgnoredRead = false;
                }
            }
            
            // Check if the chapter has been fetched.
            if (html.isEmpty()) {
                allFetched = false;
            }
        }
        
        boolean newRead = foundNonIgnored && allNonIgnoredRead;

        
        // Load the library index from library.json.
        JSONArray indexArray = loadBookDataArray();
        boolean found = false;
        for (int i = 0; i < indexArray.length(); i++) {
            JSONObject bookIndexObj = indexArray.getJSONObject(i);
            if (bookIndexObj.optLong("id", 0) == id) {
                bookIndexObj.put("read", newRead);
                bookIndexObj.put("chapterCount", count);
                bookIndexObj.put("fetched", allFetched);
                found = true;
                break;
            }
        }
        if (found) {
            // Write the updated data to library.json.
            saveBookData(indexArray);
        }
    }


    
    private static final String LIBRARY_FILE = "library.json";

    public static JSONArray loadBookDataArray() {
        JSONArray jsonArray;
        File file = new File(LIBRARY_FILE);
        if (file.exists()) {
            try {
                byte[] bytes = Files.readAllBytes(file.toPath());
                String content = new String(bytes, StandardCharsets.UTF_8);
                jsonArray = new JSONArray(content);
            } catch (Exception ex) {
                System.err.println("Error loading library.json: " + ex.getMessage());
                jsonArray = new JSONArray();
            }
        } else {
            jsonArray = new JSONArray();
        }
        return jsonArray;
    }

    // Updated function to save library.json using UTF‑8 encoding.
    public static void saveBookData(JSONArray jsonArray) {
        for (int i = 0; i < jsonArray.length(); i++) {
            JSONObject bookObject = jsonArray.getJSONObject(i);
            bookObject.remove("chapters");
        }
        try (OutputStreamWriter writer = new OutputStreamWriter(
                 new FileOutputStream(LIBRARY_FILE), StandardCharsets.UTF_8)) {
            writer.write(jsonArray.toString(4));
        } catch (IOException ex) {
            System.err.println("Error saving library.json: " + ex.getMessage());
        }
    }


    public static List<Book> loadBooks() {
        List<Book> books = new ArrayList<>();
        JSONArray jsonArray = loadBookDataArray();
        for (int i = 0; i < jsonArray.length(); i++) {
            JSONObject bookObject = jsonArray.getJSONObject(i);
            long id = bookObject.optLong("id", 0);
            String url = bookObject.optString("url", "");
            String author = bookObject.optString("author", "Unknown");
            String name = bookObject.optString("name", "Untitled");
            boolean complete = bookObject.optBoolean("complete", false);
            // New fields:
            boolean read = bookObject.optBoolean("read", false);
            boolean fetched = bookObject.optBoolean("fetched", false);
            int chapterCount = bookObject.optInt("chapterCount", 0);
            JSONArray chapters = loadBookChapters(id);
            books.add(new Book(id, url, author, name, complete, read, fetched, chapterCount, chapters));
        }
        return books;
    }

    // When adding a new book, add the new fields with default values.
    public static void addBook(String title, String url, String author, boolean complete) {
        JSONArray jsonArray = loadBookDataArray();
        JSONObject newBook = new JSONObject();
        long newId = System.currentTimeMillis(); // Simple unique id generator.
        newBook.put("id", newId);
        newBook.put("url", url);
        newBook.put("author", author);
        newBook.put("name", title);
        newBook.put("complete", complete);
        // New fields:
        newBook.put("read", false);
        newBook.put("fetched", false);
        newBook.put("chapterCount", 0);
        jsonArray.put(newBook);
        saveBookData(jsonArray);
        // Create the separate book file with an empty chapters array.
        saveBookChapters(newId, new JSONArray());
    }

    // Edit book: preserve new fields if they exist; if missing, add them with default values.
    public static void editBook(long id, String title, String newUrl, String author, boolean complete) {
        JSONArray jsonArray = loadBookDataArray();
        boolean found = false;
        for (int i = 0; i < jsonArray.length(); i++) {
            JSONObject bookObject = jsonArray.getJSONObject(i);
            if (bookObject.optLong("id", 0) == id) {
                bookObject.put("author", author);
                bookObject.put("name", title);
                bookObject.put("complete", complete);
                bookObject.put("url", newUrl);
                if (!bookObject.has("read")) {
                    bookObject.put("read", false);
                }
                if (!bookObject.has("fetched")) {
                    bookObject.put("fetched", false);
                }
                if (!bookObject.has("chapterCount")) {
                    bookObject.put("chapterCount", 0);
                }
                bookObject.remove("chapters");
                found = true;
                break;
            }
        }
        if (!found) {
            System.err.println("Book not found with id: " + id);
            return;
        }
        saveBookData(jsonArray);
        // The separate file (books/id.json) remains unchanged.
    }

    public static void removeBook(long id) {
        JSONArray jsonArray = loadBookDataArray();
        for (int i = 0; i < jsonArray.length(); i++) {
            JSONObject bookObject = jsonArray.getJSONObject(i);
            if (bookObject.optLong("id", 0) == id) {
                jsonArray.remove(i);
                saveBookData(jsonArray);
                String fileName = "books/" + id + ".json";
                File f = new File(fileName);
                if (f.exists()) {
                    f.delete();
                }
                return;
            }
        }
        System.err.println("Book not found with id: " + id);
    }

    public static JSONObject getBookData(long id) {
        JSONArray jsonArray = loadBookDataArray();
        for (int i = 0; i < jsonArray.length(); i++) {
            JSONObject bookObject = jsonArray.getJSONObject(i);
            if (bookObject.optLong("id", 0) == id) {
                JSONArray chapters = loadBookChapters(id);
                bookObject.put("chapters", chapters);
                return bookObject;
            }
        }
        return null;
    }

    public static JSONArray loadBookChapters(long id) {
        String fileName = "books/" + id + ".json";
        File file = new File(fileName);
        if (file.exists()) {
            try {
                byte[] bytes = Files.readAllBytes(file.toPath());
                String content = new String(bytes, StandardCharsets.UTF_8);
                return new JSONArray(content);
            } catch (Exception ex) {
                System.err.println("Error loading book chapters for id " + id + ": " + ex.getMessage());
            }
        }
        return new JSONArray();
    }

    // Updated function to save each book's chapters using UTF‑8 encoding.
    public static void saveBookChapters(long bookId, JSONArray chapters) {
        String fileName = "books/" + bookId + ".json";
        try (OutputStreamWriter writer = new OutputStreamWriter(
                 new FileOutputStream(fileName), StandardCharsets.UTF_8)) {
            writer.write(chapters.toString(4));
        } catch (IOException ex) {
            System.err.println("Error saving chapters for book " + bookId + ": " + ex.getMessage());
        }
    }

    /**
     * Updates the detailed data for a book by saving its chapters file
     * and then updating the metadata in library.json:
     * - Sets chapterCount to the number of chapters.
     * - Sets fetched to true if all chapters have non-empty HTML content; false otherwise.
     */
    public static void updateBookData(long id) {
        JSONObject bookObj = getBookData(id);
        if (bookObj == null)
            return;
        JSONArray chapters = bookObj.optJSONArray("chapters");
        if (chapters == null) {
            chapters = new JSONArray();
            bookObj.put("chapters", chapters);
        }
        saveBookChapters(id, chapters);
        
        // Determine chapter count and fetched status.
        int chapterCount = chapters.length();
        boolean allFetched = true;
        for (int i = 0; i < chapterCount; i++) {
            JSONObject chapter = chapters.getJSONObject(i);
            if (chapter.optString("html", "").trim().isEmpty()) {
                allFetched = false;
                break;
            }
        }
        
        // Update the library index for this book.
        JSONArray indexArray = loadBookDataArray();
        boolean found = false;
        for (int i = 0; i < indexArray.length(); i++) {
            JSONObject bookIndexObj = indexArray.getJSONObject(i);
            if (bookIndexObj.optLong("id", 0) == id) {
                bookIndexObj.put("chapterCount", chapterCount);
                bookIndexObj.put("fetched", allFetched);
                found = true;
                break;
            }
        }
        if (found) {
            saveBookData(indexArray);
        }
    }
    
    public static void updateBookMetadata(long id, String newName, String newAuthor, String newUrl, boolean newComplete) {
        JSONArray indexArray = loadBookDataArray();
        boolean found = false;
        for (int i = 0; i < indexArray.length(); i++) {
            JSONObject bookIndexObj = indexArray.getJSONObject(i);
            if (bookIndexObj.optLong("id", 0) == id) {
                bookIndexObj.put("name", newName);
                bookIndexObj.put("author", newAuthor);
                bookIndexObj.put("url", newUrl);
                bookIndexObj.put("complete", newComplete);
                found = true;
                break;
            }
        }
        if (found) {
            saveBookData(indexArray);
        }
    }
    // New: Adds a chapter to the book with the given id.
    public static void addChapter(long bookId, String chapterUrl, String chapterContent, String chapterTitle) {
        // Load current chapters from the separate file.
        JSONArray chapters = loadBookChapters(bookId);
        // Check for duplicates.
        for (int i = 0; i < chapters.length(); i++) {
            JSONObject chapter = chapters.getJSONObject(i);
            if (chapterUrl.equals(chapter.optString("url", ""))) {
                // If content is available now and was empty, update the chapter.
                if (chapterContent != null && !chapterContent.isEmpty() && chapter.optString("html", "").trim().isEmpty()) {
                    chapter.put("html", chapterContent);
                    chapter.put("title", chapterTitle);
                    saveBookChapters(bookId, chapters);
                }
                return;
            }
        }
        // Create a new chapter object.
        JSONObject newChapter = new JSONObject();
        newChapter.put("url", chapterUrl);
        newChapter.put("html", chapterContent);
        newChapter.put("title", chapterTitle);
        // Default flags.
        newChapter.put("read", false);
        newChapter.put("ignored", false);
        // Append the new chapter.
        chapters.put(newChapter);
        // Save the updated chapters.
        saveBookChapters(bookId, chapters);
    }
    
    /**
     * Helper to get the file path for a book's chapter data.
     * Assumes the chapter data is stored in the 'books' directory 
     * with the filename being the book ID and a .json extension.
     */
    private static File getBookChaptersFile(long bookId) {
        File booksDir = new File("books");
        // Ensure the 'books' directory exists
        if (!booksDir.exists()) {
            booksDir.mkdirs();
        }
        return new File(booksDir, bookId + ".json");
    }

    /**
     * Creates an identical clone of a book, including its metadata and all chapter data file.
     * The new book's name will have " - Clone" appended.
     *
     * @param originalBookId The ID of the book to clone.
     * @return The ID of the newly created clone, or -1 on failure.
     */
    public static synchronized long cloneBook(long originalBookId) {
        // 1. Load all books and find the original book's metadata.
        List<Book> books = loadBooks();
        Book originalBook = null;
        long maxId = 0;

        for (Book book : books) {
            if (book.id == originalBookId) {
                originalBook = book;
            }
            if (book.id > maxId) {
                maxId = book.id;
            }
        }

        if (originalBook == null) {
            System.err.println("Book with ID " + originalBookId + " not found for cloning.");
            return -1;
        }

        long newBookId = maxId + 1;
        
        // 2. Create the new Book object (metadata for library.json).
        String newName = originalBook.name + " - Clone";
        // Create an identical copy, updating only the ID and name.
        Book newBook = new Book(
            newBookId,
            originalBook.url,
            originalBook.author,
            newName,
            originalBook.complete,
            originalBook.read,
            originalBook.fetched,
            originalBook.chapterCount,
            null // chaptersData is transient
        );

        // Add the new book to the list and save the main library metadata file.
        books.add(newBook);
        saveBooks(books); // Assumes saveBooks handles writing to library.json
        
        // 3. Clone the book's chapter detail file (books/[id].json).
        File originalChaptersFile = getBookChaptersFile(originalBookId);
        File newChaptersFile = getBookChaptersFile(newBookId);
        
        if (originalChaptersFile.exists()) {
            try {
                // Copy the chapter data file to the new ID file.
                Files.copy(originalChaptersFile.toPath(), newChaptersFile.toPath(), 
                           StandardCopyOption.REPLACE_EXISTING);
                System.out.println("Cloned chapters file from " + originalChaptersFile.getName() + 
                                   " to " + newChaptersFile.getName());
            } catch (IOException e) {
                System.err.println("Failed to copy chapters file for clone (ID: " + newBookId + "): " + e.getMessage());
                return -1;
            }
        } else {
            System.out.println("Original book chapter file (ID: " + originalBookId + ") not found. Creating metadata-only clone.");
        }
        
        return newBookId;
    }
    /**
     * Helper method to convert a List<Book> to a JSONArray and save the library index.
     * This method resolves the "saveBooks is undefined" error.
     */
    public static void saveBooks(List<Book> books) {
        JSONArray jsonArray = new JSONArray();
        for (Book book : books) {
            JSONObject bookObject = new JSONObject();
            // Match the fields used when saving book data to library.json.
            bookObject.put("id", book.id);
            bookObject.put("url", book.url);
            bookObject.put("author", book.author);
            bookObject.put("name", book.name);
            bookObject.put("complete", book.complete);
            bookObject.put("read", book.read);
            bookObject.put("fetched", book.fetched);
            bookObject.put("chapterCount", book.chapterCount);
            // ChaptersData is transient and should not be saved in the main index.
            jsonArray.put(bookObject);
        }
        // Use the existing saving function
        saveBookData(jsonArray); 
    }
}
