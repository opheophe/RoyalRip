import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.Set;

public class BookStorage {
    private static final String FILE_NAME = "books.json";
    private static JSONObject bookData;
    
    static {
        loadBookData();
    }
    
    private static void loadBookData() {
        File file = new File(FILE_NAME);
        if (file.exists()) {
            try {
                String json = new String(Files.readAllBytes(Paths.get(FILE_NAME)), StandardCharsets.UTF_8).trim();
                if (json.isEmpty()) {
                    bookData = new JSONObject();
                } else {
                    bookData = new JSONObject(json);
                }
            } catch (IOException e) {
                e.printStackTrace();
                bookData = new JSONObject();
            }
        } else {
            bookData = new JSONObject();
        }
    }

    
    public static void saveBookData() {
        try {
            String json = bookData.toString(4);
            Files.write(Paths.get(FILE_NAME), json.getBytes(StandardCharsets.UTF_8),
                        StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
    
    // Adds a new book with URL, name, and author.
    public static void addBook(String url, String name, String author) {
        if (!bookData.has(url)) {
            JSONObject book = new JSONObject();
            book.put("name", name);
            book.put("author", author);
            book.put("chapters", new JSONArray());
            book.put("complete", false);
            bookData.put(url, book);
            saveBookData();
        }
    }
    
    public static String getBookName(String url) {
        if (bookData.has(url)) {
            return bookData.getJSONObject(url).optString("name", "");
        }
        return "";
    }
    
    public static String getBookAuthor(String url) {
        if (bookData.has(url)) {
            return bookData.getJSONObject(url).optString("author", "");
        }
        return "";
    }
    
    // New method: returns the "complete" flag for the given book URL.
    public static boolean getBookComplete(String url) {
        if (bookData.has(url)) {
            return bookData.getJSONObject(url).optBoolean("complete", false);
        }
        return false;
    }
    
    // Updates a book's details.
    public static void editBook(String oldUrl, String newUrl, String newName, String newAuthor, boolean complete) {
        if (bookData.has(oldUrl)) {
            JSONObject book = bookData.getJSONObject(oldUrl);
            book.put("name", newName);
            book.put("author", newAuthor);
            book.put("complete", complete);
            bookData.remove(oldUrl);
            bookData.put(newUrl, book);
            saveBookData();
        }
    }
    
    /**
     * Adds or updates a chapter for the given book.
     * @param bookUrl The URL of the book.
     * @param chapterUrl The chapter's URL.
     * @param htmlContent The chapter's HTML content.
     * @param chapterTitle The chapter's title.
     */
    public static void addChapter(String bookUrl, String chapterUrl, String htmlContent, String chapterTitle) {
        if (!bookData.has(bookUrl)) {
            addBook(bookUrl, "", "");
        }
        
        JSONObject book = bookData.getJSONObject(bookUrl);
        JSONArray chapters = book.getJSONArray("chapters");
        JSONObject foundChapter = null;
        for (int i = 0; i < chapters.length(); i++) {
            JSONObject chapter = chapters.getJSONObject(i);
            if (chapter.getString("url").equals(chapterUrl)) {
                foundChapter = chapter;
                break;
            }
        }
        
        String status = (htmlContent != null && !htmlContent.isEmpty()) ? "✔" : "❌";
        
        if (foundChapter == null) {
            int chapterId = chapters.length() + 1;
            JSONObject newChapter = new JSONObject();
            newChapter.put("id", chapterId);
            newChapter.put("url", chapterUrl);
            newChapter.put("html", htmlContent);
            newChapter.put("title", chapterTitle);
            newChapter.put("label", ""); // For new chapters, the label starts as an empty string.
            newChapter.put("status", status);
            newChapter.put("ignored", false);
            newChapter.put("read", false);
            chapters.put(newChapter);
        } else {
            // Update existing chapter while preserving the label.
            if (htmlContent != null && !htmlContent.isEmpty()) {
                foundChapter.put("html", htmlContent);
                foundChapter.put("title", chapterTitle);
                foundChapter.put("status", "✔");
            }
        }
        
        saveBookData();
    }

    // Returns the chapters array for a given book URL.
    public static JSONArray getChapters(String bookUrl) {
        if (bookData.has(bookUrl)) {
            return bookData.getJSONObject(bookUrl).getJSONArray("chapters");
        }
        return new JSONArray();
    }
    
    // Removes a book.
    public static void removeBook(String url) {
        if (bookData.has(url)) {
            bookData.remove(url);
            saveBookData();
        }
    }
    
    // Returns all book URLs.
    public static Set<String> getBookUrls() {
        return bookData.keySet();
    }
    
    // New method: sets the "ignored" flag for a chapter.
    public static void setChapterIgnored(String bookUrl, String chapterUrl, boolean ignore) {
        if (bookData.has(bookUrl)) {
            JSONObject book = bookData.getJSONObject(bookUrl);
            JSONArray chapters = book.getJSONArray("chapters");
            for (int i = 0; i < chapters.length(); i++) {
                JSONObject chapter = chapters.getJSONObject(i);
                if (chapter.getString("url").equals(chapterUrl)) {
                    chapter.put("ignored", ignore);
                    break;
                }
            }
            saveBookData();
        }
    }
 // New method: sets the "read" flag for a chapter.
    public static void setChapterRead(String bookUrl, String chapterUrl, boolean read) {
        if (bookData.has(bookUrl)) {
            JSONObject book = bookData.getJSONObject(bookUrl);
            JSONArray chapters = book.getJSONArray("chapters");
            for (int i = 0; i < chapters.length(); i++) {
                JSONObject chapter = chapters.getJSONObject(i);
                if (chapter.getString("url").equals(chapterUrl)) {
                    chapter.put("read", read);
                    break;
                }
            }
            saveBookData();
        }
    }

    
}
