import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

public class Library {

    public static class Book {
        public long id;
        public String url;
        public String author;
        public String name;
        public boolean complete;
        public JSONArray chaptersData; // Detailed chapters loaded from the separate file

        public Book(long id, String url, String author, String name, boolean complete, JSONArray chaptersData) {
            this.id = id;
            this.url = url;
            this.author = author;
            this.name = name;
            this.complete = complete;
            this.chaptersData = chaptersData;
        }

        public int getChapterCount() {
            return (chaptersData != null) ? chaptersData.length() : 0;
        }

        public String getStatus() {
            StringBuilder status = new StringBuilder();
            if (complete) {
                status.append("🏆");
            }
            if (chaptersData != null && chaptersData.length() > 0) {
                boolean allHaveHtml = true;
                boolean allNonIgnoredRead = true;
                for (int i = 0; i < chaptersData.length(); i++) {
                    JSONObject chapter = chaptersData.getJSONObject(i);
                    String html = chapter.optString("html", "").trim();
                    boolean ignored = chapter.optBoolean("ignored", false);
                    boolean read = chapter.optBoolean("read", false);
                    if (html.isEmpty()) {
                        allHaveHtml = false;
                    }
                    if (!ignored && !read) {
                        allNonIgnoredRead = false;
                    }
                }
                if (allHaveHtml) {
                    status.append("✔");
                }
                if (allNonIgnoredRead) {
                    status.append("📖");
                }
            }
            return status.toString();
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

    // Save library.json without storing the chapters array.
    public static void saveBookData(JSONArray jsonArray) {
        for (int i = 0; i < jsonArray.length(); i++) {
            JSONObject bookObject = jsonArray.getJSONObject(i);
            bookObject.remove("chapters");
        }
        try (FileWriter fw = new FileWriter(LIBRARY_FILE)) {
            fw.write(jsonArray.toString(4));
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
            JSONArray chapters = loadBookChapters(id);
            books.add(new Book(id, url, author, name, complete, chapters));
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
        newBook.put("bannedPhrases", false);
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
                if (!bookObject.has("bannedPhrases")) {
                    bookObject.put("bannedPhrases", false);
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

    public static void saveBookChapters(long id, JSONArray chapters) {
        String dirName = "books";
        File dir = new File(dirName);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        String fileName = dirName + "/" + id + ".json";
        try (FileWriter fw = new FileWriter(fileName)) {
            fw.write(chapters.toString(4));
        } catch (IOException ex) {
            System.err.println("Error saving book chapters for id " + id + ": " + ex.getMessage());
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
}
