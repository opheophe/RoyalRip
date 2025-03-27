import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.Path;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public class Library {

    // Inner class to represent a Book.
    public static class Book {
        public String url;
        public String author;
        public String name;
        public boolean complete;
        public int chapterCount;
        
        public Book(String url, String author, String name, boolean complete, int chapterCount) {
            this.url = url;
            this.author = author;
            this.name = name;
            this.complete = complete;
            this.chapterCount = chapterCount;
        }
    }

    // Reads library.json and returns a list of Book objects.
    public static List<Book> loadBooks() {
        List<Book> books = new ArrayList<>();
        try {
            String content = new String(Files.readAllBytes(Paths.get("library.json")));
            JSONObject json = new JSONObject(content);
            Iterator<String> keys = json.keys();
            while (keys.hasNext()) {
                String bookUrl = keys.next();
                JSONObject bookObject = json.getJSONObject(bookUrl);
                String author = bookObject.optString("author", "Unknown");
                String name = bookObject.optString("name", "Untitled");
                boolean complete = bookObject.optBoolean("complete", false);
                JSONArray chapters = bookObject.optJSONArray("chapters");
                int chapterCount = (chapters != null) ? chapters.length() : 0;
                books.add(new Book(bookUrl, author, name, complete, chapterCount));
            }
        } catch (IOException | JSONException ex) {
            System.err.println("Error loading library.json: " + ex.getMessage());
        }
        return books;
    }
    
    // Returns a 2D Object array representing the table data.
    // Columns: Author, Book, Status, Link, Chapters.
    // The Link column displays the "🔗" icon.
    public static Object[][] getBooksTableData() {
        List<Book> books = loadBooks();
        Object[][] data = new Object[books.size()][5];
        for (int i = 0; i < books.size(); i++) {
            Book book = books.get(i);
            String status = book.complete ? "Complete" : "Incomplete";
            data[i][0] = book.author;
            data[i][1] = book.name;
            data[i][2] = status;
            data[i][3] = "🔗"; // Hyperlink icon
            data[i][4] = book.chapterCount;
        }
        return data;
    }
    
    // Adds a new book to library.json.
    // The new book has an empty chapters array.
    public static void addBook(String title, String url, String author, boolean complete) {
        try {
            JSONObject json;
            Path path = Paths.get("library.json");
            if (Files.exists(path)) {
                String content = new String(Files.readAllBytes(path));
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
            
            // Save updated JSON with pretty-print indentation.
            Files.write(path, json.toString(4).getBytes());
        } catch(IOException | JSONException ex) {
            System.err.println("Error adding book: " + ex.getMessage());
        }
    }
    
    // Edits an existing book identified by its old URL.
    // Preserves the existing chapters array.
    public static void editBook(String oldUrl, String title, String newUrl, String author, boolean complete) {
        try {
            JSONObject json;
            Path path = Paths.get("library.json");
            if(Files.exists(path)) {
                String content = new String(Files.readAllBytes(path));
                json = new JSONObject(content);
            } else {
                System.err.println("library.json does not exist.");
                return;
            }
            if(!json.has(oldUrl)) {
                System.err.println("Book not found: " + oldUrl);
                return;
            }
            JSONObject bookObject = json.getJSONObject(oldUrl);
            // Preserve the existing chapters array.
            JSONArray chapters = bookObject.optJSONArray("chapters");
            JSONObject newBook = new JSONObject();
            newBook.put("author", author);
            newBook.put("name", title);
            newBook.put("complete", complete);
            newBook.put("chapters", chapters != null ? chapters : new JSONArray());
            // If the URL has changed, remove the old key and add the new one.
            if(!oldUrl.equals(newUrl)) {
                json.remove(oldUrl);
                json.put(newUrl, newBook);
            } else {
                json.put(oldUrl, newBook);
            }
            Files.write(path, json.toString(4).getBytes());
        } catch(IOException | JSONException ex) {
            System.err.println("Error editing book: " + ex.getMessage());
        }
    }

    // Removes a book identified by its URL.
    public static void removeBook(String url) {
        try {
            JSONObject json;
            Path path = Paths.get("library.json");
            if(Files.exists(path)) {
                String content = new String(Files.readAllBytes(path));
                json = new JSONObject(content);
            } else {
                System.err.println("library.json does not exist.");
                return;
            }
            if(json.has(url)) {
                json.remove(url);
                Files.write(path, json.toString(4).getBytes());
            } else {
                System.err.println("Book not found: " + url);
            }
        } catch(IOException | JSONException ex) {
            System.err.println("Error removing book: " + ex.getMessage());
        }
    }
}
