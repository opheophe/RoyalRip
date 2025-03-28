import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.io.IOException;
import java.util.List;
import java.util.ArrayList;

public class Library {

    public static class Book {
        public long id;
        public String url;
        public String author;
        public String name;
        public boolean complete;
        public JSONArray chaptersData; // Full chapters array from JSON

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
        try {
            Path path = Paths.get(LIBRARY_FILE);
            if (Files.exists(path)) {
                String content = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
                jsonArray = new JSONArray(content);
            } else {
                jsonArray = new JSONArray();
            }
        } catch (IOException | JSONException ex) {
            System.err.println("Error loading library.json: " + ex.getMessage());
            jsonArray = new JSONArray();
        }
        return jsonArray;
    }

    public static void saveBookData(JSONArray jsonArray) {
        try {
            Path path = Paths.get(LIBRARY_FILE);
            Files.write(path, jsonArray.toString(4).getBytes(StandardCharsets.UTF_8));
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
            JSONArray chapters = bookObject.optJSONArray("chapters");
            if (chapters == null) {
                chapters = new JSONArray();
            }
            books.add(new Book(id, url, author, name, complete, chapters));
        }
        return books;
    }

    public static Object[][] getBooksTableData() {
        List<Book> books = loadBooks();
        Object[][] data = new Object[books.size()][5];
        for (int i = 0; i < books.size(); i++) {
            Book book = books.get(i);
            data[i][0] = book.author;
            data[i][1] = book.name;
            data[i][2] = book.getStatus();
            data[i][3] = "🔗";
            data[i][4] = book.getChapterCount();
        }
        return data;
    }

    public static void addBook(String title, String url, String author, boolean complete) {
        JSONArray jsonArray = loadBookDataArray();
        JSONObject newBook = new JSONObject();
        long newId = System.currentTimeMillis(); // Simple unique id generator
        newBook.put("id", newId);
        newBook.put("url", url);
        newBook.put("author", author);
        newBook.put("name", title);
        newBook.put("complete", complete);
        newBook.put("chapters", new JSONArray());
        jsonArray.put(newBook);
        saveBookData(jsonArray);
    }

    public static void editBook(long id, String title, String newUrl, String author, boolean complete) {
        JSONArray jsonArray = loadBookDataArray();
        boolean found = false;
        for (int i = 0; i < jsonArray.length(); i++) {
            JSONObject bookObject = jsonArray.getJSONObject(i);
            if (bookObject.optLong("id", 0) == id) {
                JSONArray chapters = bookObject.optJSONArray("chapters");
                if (chapters == null) {
                    chapters = new JSONArray();
                }
                bookObject.put("author", author);
                bookObject.put("name", title);
                bookObject.put("complete", complete);
                bookObject.put("url", newUrl);
                bookObject.put("chapters", chapters);
                found = true;
                break;
            }
        }
        if (!found) {
            System.err.println("Book not found with id: " + id);
            return;
        }
        saveBookData(jsonArray);
    }

    public static void removeBook(long id) {
        JSONArray jsonArray = loadBookDataArray();
        for (int i = 0; i < jsonArray.length(); i++) {
            JSONObject bookObject = jsonArray.getJSONObject(i);
            if (bookObject.optLong("id", 0) == id) {
                jsonArray.remove(i);
                saveBookData(jsonArray);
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
                return bookObject;
            }
        }
        return null;
    }

    public static void addChapter(long bookId, String chapterUrl, String htmlContent, String chapterTitle) {
        JSONArray jsonArray = loadBookDataArray();
        JSONObject targetBook = null;
        int bookIndex = -1;
        for (int i = 0; i < jsonArray.length(); i++) {
            JSONObject bookObject = jsonArray.getJSONObject(i);
            if (bookObject.optLong("id", 0) == bookId) {
                targetBook = bookObject;
                bookIndex = i;
                break;
            }
        }
        if (targetBook == null) {
            // Create a minimal entry if not found.
            targetBook = new JSONObject();
            targetBook.put("id", bookId);
            targetBook.put("url", "");
            targetBook.put("author", "");
            targetBook.put("name", "");
            targetBook.put("complete", false);
            targetBook.put("chapters", new JSONArray());
            jsonArray.put(targetBook);
            bookIndex = jsonArray.length() - 1;
        }
        JSONArray chapters = targetBook.optJSONArray("chapters");
        if (chapters == null) {
            chapters = new JSONArray();
            targetBook.put("chapters", chapters);
        }
        JSONObject foundChapter = null;
        for (int i = 0; i < chapters.length(); i++) {
            JSONObject chapter = chapters.getJSONObject(i);
            if (chapter.getString("url").equals(chapterUrl)) {
                foundChapter = chapter;
                break;
            }
        }
        if (foundChapter == null) {
            int chapterId = chapters.length() + 1;
            JSONObject newChapter = new JSONObject();
            newChapter.put("id", chapterId);
            newChapter.put("url", chapterUrl);
            newChapter.put("html", htmlContent);
            newChapter.put("title", chapterTitle);
            newChapter.put("label", "");
            newChapter.put("ignored", false);
            newChapter.put("read", false);
            chapters.put(newChapter);
        } else {
            if (htmlContent != null && !htmlContent.isEmpty()) {
                foundChapter.put("html", htmlContent);
                foundChapter.put("title", chapterTitle);
            }
        }
        jsonArray.put(bookIndex, targetBook); // update the book in the array
        saveBookData(jsonArray);
    }
}
