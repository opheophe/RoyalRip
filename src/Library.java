import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.io.IOException;

public class Library {

    // Inner class representing a Book.
    public static class Book {
        public String url;
        public String author;
        public String name;
        public boolean complete;
        public JSONArray chaptersData; // Full chapters array from JSON

        public Book(String url, String author, String name, boolean complete, JSONArray chaptersData) {
            this.url = url;
            this.author = author;
            this.name = name;
            this.complete = complete;
            this.chaptersData = chaptersData;
        }

        // Returns the number of chapters.
        public int getChapterCount() {
            return (chaptersData != null) ? chaptersData.length() : 0;
        }

        // Computes a composite status string based on:
        // - 🏆 if the book is marked complete.
        // - ✔ if every chapter has non-empty HTML content.
        // - 📖 if every non-ignored chapter is marked as read.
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

    // Loads the library.json file and returns a list of Book objects.
    public static java.util.List<Book> loadBooks() {
        java.util.List<Book> books = new java.util.ArrayList<>();
        try {
            String content = new String(Files.readAllBytes(Paths.get("library.json")), StandardCharsets.UTF_8);
            JSONObject json = new JSONObject(content);
            java.util.Iterator<String> keys = json.keys();
            while (keys.hasNext()) {
                String bookUrl = keys.next();
                JSONObject bookObject = json.getJSONObject(bookUrl);
                String author = bookObject.optString("author", "Unknown");
                String name = bookObject.optString("name", "Untitled");
                boolean complete = bookObject.optBoolean("complete", false);
                JSONArray chapters = bookObject.optJSONArray("chapters");
                if (chapters == null) {
                    chapters = new JSONArray();
                }
                books.add(new Book(bookUrl, author, name, complete, chapters));
            }
        } catch (IOException | JSONException ex) {
            System.err.println("Error loading library.json: " + ex.getMessage());
        }
        return books;
    }

    // Converts the loaded books into a 2D Object array for table display.
    public static Object[][] getBooksTableData() {
        java.util.List<Book> books = loadBooks();
        Object[][] data = new Object[books.size()][5];
        for (int i = 0; i < books.size(); i++) {
            Book book = books.get(i);
            data[i][0] = book.author;
            data[i][1] = book.name;
            data[i][2] = book.getStatus();
            data[i][3] = "🔗"; // hyperlink icon
            data[i][4] = book.getChapterCount();
        }
        return data;
    }

    // Adds a new book entry to library.json.
    public static void addBook(String title, String url, String author, boolean complete) {
        try {
            JSONObject json;
            Path path = Paths.get("library.json");
            if (Files.exists(path)) {
                String content = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
                json = new JSONObject(content);
            } else {
                json = new JSONObject();
            }
            JSONObject newBook = new JSONObject();
            newBook.put("author", author);
            newBook.put("name", title);
            newBook.put("complete", complete);
            newBook.put("chapters", new JSONArray());
            json.put(url, newBook);
            Files.write(path, json.toString(4).getBytes(StandardCharsets.UTF_8));
        } catch(IOException | JSONException ex) {
            System.err.println("Error adding book: " + ex.getMessage());
        }
    }

    // Edits an existing book entry, preserving its chapters array.
    public static void editBook(String oldUrl, String title, String newUrl, String author, boolean complete) {
        try {
            JSONObject json;
            Path path = Paths.get("library.json");
            if (Files.exists(path)) {
                String content = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
                json = new JSONObject(content);
            } else {
                System.err.println("library.json does not exist.");
                return;
            }
            if (!json.has(oldUrl)) {
                System.err.println("Book not found: " + oldUrl);
                return;
            }
            JSONObject bookObject = json.getJSONObject(oldUrl);
            JSONArray chapters = bookObject.optJSONArray("chapters");
            if (chapters == null) {
                chapters = new JSONArray();
            }
            JSONObject newBook = new JSONObject();
            newBook.put("author", author);
            newBook.put("name", title);
            newBook.put("complete", complete);
            newBook.put("chapters", chapters);
            if (!oldUrl.equals(newUrl)) {
                json.remove(oldUrl);
                json.put(newUrl, newBook);
            } else {
                json.put(oldUrl, newBook);
            }
            Files.write(path, json.toString(4).getBytes(StandardCharsets.UTF_8));
        } catch(IOException | JSONException ex) {
            System.err.println("Error editing book: " + ex.getMessage());
        }
    }

    // Removes a book entry identified by its URL.
    public static void removeBook(String url) {
        try {
            JSONObject json;
            Path path = Paths.get("library.json");
            if (Files.exists(path)) {
                String content = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
                json = new JSONObject(content);
            } else {
                System.err.println("library.json does not exist.");
                return;
            }
            if (json.has(url)) {
                json.remove(url);
                Files.write(path, json.toString(4).getBytes(StandardCharsets.UTF_8));
            } else {
                System.err.println("Book not found: " + url);
            }
        } catch(IOException | JSONException ex) {
            System.err.println("Error removing book: " + ex.getMessage());
        }
    }

    /**
     * Adds or updates a chapter entry for the given book.
     * If the book doesn't exist, a new minimal entry is created.
     * If the chapter doesn't exist, it is added with the provided htmlContent and chapterTitle.
     * If it already exists and htmlContent is provided, the chapter is updated.
     */
    public static void addChapter(String bookUrl, String chapterUrl, String htmlContent, String chapterTitle) {
        try {
            JSONObject bookData = loadBookData();
            if (!bookData.has(bookUrl)) {
                JSONObject newBook = new JSONObject();
                newBook.put("author", "");
                newBook.put("name", "");
                newBook.put("complete", false);
                newBook.put("chapters", new JSONArray());
                bookData.put(bookUrl, newBook);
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
            if (foundChapter == null) {
                int chapterId = chapters.length() + 1;
                JSONObject newChapter = new JSONObject();
                newChapter.put("id", chapterId);
                newChapter.put("url", chapterUrl);
                newChapter.put("html", htmlContent);
                newChapter.put("title", chapterTitle);
                newChapter.put("label", ""); // Label starts empty.
                newChapter.put("ignored", false);
                newChapter.put("read", false);
                chapters.put(newChapter);
            } else {
                if (htmlContent != null && !htmlContent.isEmpty()) {
                    foundChapter.put("html", htmlContent);
                    foundChapter.put("title", chapterTitle);
                }
            }
            saveBookData(bookData);
        } catch (Exception e) {
            System.err.println("Error in addChapter: " + e.getMessage());
        }
    }

    // Returns the book data for the given bookUrl, or null if not found.
    public static JSONObject getBookData(String bookUrl) {
        JSONObject json = loadBookData();
        if (json.has(bookUrl)) {
            return json.getJSONObject(bookUrl);
        }
        return null;
    }

    // Loads the entire library.json as a JSONObject.
    public static JSONObject loadBookData() {
        JSONObject json;
        try {
            Path path = Paths.get("library.json");
            if (Files.exists(path)) {
                String content = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
                json = new JSONObject(content);
            } else {
                json = new JSONObject();
            }
        } catch (IOException | JSONException e) {
            System.err.println("Error loading library.json: " + e.getMessage());
            json = new JSONObject();
        }
        return json;
    }

    // Saves the provided JSONObject to library.json with pretty-print indentation.
    public static void saveBookData(JSONObject json) {
        try {
            Path path = Paths.get("library.json");
            Files.write(path, json.toString(4).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            System.err.println("Error saving library.json: " + e.getMessage());
        }
    }
}
