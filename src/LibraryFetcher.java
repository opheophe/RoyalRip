import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LibraryFetcher {

    // Fetches the HTML content from the given URL, extracts chapter URLs,
    // and adds each chapter (with empty HTML content) to the corresponding book entry.
    public static String fetchData(String urlString) {
        StringBuilder htmlContent = new StringBuilder();
        BufferedReader reader = null;
        try {
            URL url = URI.create(urlString).toURL();
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "Mozilla/5.0");
            reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8));
            String line;
            while ((line = reader.readLine()) != null) {
                htmlContent.append(line).append("\n");
            }
        } catch (Exception e) {
            return "Error fetching data: " + e.getMessage();
        } finally {
            if (reader != null) {
                try { 
                    reader.close(); 
                } catch (IOException e) { /* ignore */ }
            }
        }
        
        // Use regex to extract chapter URLs from table rows.
        Pattern rowPattern = Pattern.compile("<tr[^>]*>(.*?)</tr>", Pattern.DOTALL);
        Matcher rowMatcher = rowPattern.matcher(htmlContent.toString());
        StringBuilder extractedUrls = new StringBuilder();
        Pattern hrefPattern = Pattern.compile("href=\"(/fiction/[^\"]+)\"");
        while (rowMatcher.find()) {
            String rowHtml = rowMatcher.group(1);
            Matcher hrefMatcher = hrefPattern.matcher(rowHtml);
            if (hrefMatcher.find()) {
                String fullUrl = "https://www.royalroad.com" + hrefMatcher.group(1);
                extractedUrls.append(fullUrl).append("\n");
                // Add the chapter to the book in library.json (with empty HTML content).
                addChapter(urlString, fullUrl, "", "");
            }
        }
        
        if (extractedUrls.length() == 0) {
            return "No matching URLs found in the Table of Contents.";
        }
        return extractedUrls.toString();
    }

    // Fetches the full content of a chapter from the given chapterUrl.
    // Uses Jsoup to parse the page, extracts the chapter title and content,
    // then removes unwanted class attributes from the content.
    // Finally, it calls addChapter() to update the book's chapter entry.
    public static String fetchChapterContent(String bookUrl, String chapterUrl) {
        try {
            Document doc = Jsoup.connect(chapterUrl)
                                .userAgent("Mozilla/5.0")
                                .get();
            Element titleElement = doc.selectFirst("h1.font-white.break-word");
            String chapterTitle = (titleElement != null) ? titleElement.text() : "Unknown Title";
            Element contentElement = doc.selectFirst("div.chapter-inner.chapter-content");
            String chapterContent = (contentElement != null) ? contentElement.html() : "Chapter content not found.";
            // Remove unwanted class attributes from the content.
            chapterContent = chapterContent.replaceAll("\\s*class=\"[^\"]*\"", "");
            String fullContent = "<h2>" + chapterTitle + "</h2>\n" + chapterContent;
            // Update the chapter entry with the full content and title.
            addChapter(bookUrl, chapterUrl, fullContent, chapterTitle);
            return fullContent;
        } catch (IOException e) {
            return "Error fetching chapter content: " + e.getMessage();
        }
    }
    
    /**
     * Adds or updates a chapter in the book entry within library.json.
     * If the book does not exist, a new book entry is created.
     * If the chapter does not exist, it is added with the given details.
     * If it already exists and htmlContent is provided, the chapter is updated.
     */
    public static void addChapter(String bookUrl, String chapterUrl, String htmlContent, String chapterTitle) {
        try {
            JSONObject bookData = loadBookData();
            // If the book doesn't exist, add a minimal book entry.
            if (!bookData.has(bookUrl)) {
                JSONObject newBook = new JSONObject();
                newBook.put("author", ""); // Could be updated later.
                newBook.put("name", "");   // Could be updated later.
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
                // Update existing chapter while preserving the label.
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
    
    // Loads the entire library.json as a JSONObject.
    private static JSONObject loadBookData() {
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
    private static void saveBookData(JSONObject json) {
        try {
            Path path = Paths.get("library.json");
            Files.write(path, json.toString(4).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            System.err.println("Error saving library.json: " + e.getMessage());
        }
    }
}
