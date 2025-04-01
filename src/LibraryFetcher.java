import org.json.JSONObject;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class LibraryFetcher {

    public static String fetchData(long bookId) {
        JSONObject bookObj = Library.getBookData(bookId);
        if (bookObj == null) {
            return "Book not found.";
        }
        String urlString = bookObj.optString("url", "");
        if (urlString.isEmpty()) {
            return "Book URL is empty.";
        }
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
        
        // Parse the HTML to extract chapter URLs.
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
                // Add the chapter to the book's detailed data.
                Library.addChapter(bookId, fullUrl, "", "");
            }
        }
        
        // Update the detailed book file after adding chapters.
        Library.updateBookData(bookId);
        
        if (extractedUrls.length() == 0) {
            return "No matching URLs found in the Table of Contents.";
        }
        return extractedUrls.toString();
    }

    public static String fetchChapterContent(long bookId, String chapterUrl) {
        try {
            Document doc = Jsoup.connect(chapterUrl)
                                .userAgent("Mozilla/5.0")
                                .get();
            Element titleElement = doc.selectFirst("h1.font-white.break-word");
            String chapterTitle = (titleElement != null) ? titleElement.text() : "Unknown Title";
            Element contentElement = doc.selectFirst("div.chapter-inner.chapter-content");
            String chapterContent = (contentElement != null) ? contentElement.html() : "Chapter content not found.";
            // Remove unwanted CSS classes
            chapterContent = chapterContent.replaceAll("\\s*class=\"[^\"]*\"", "");
            String fullContent = "<h2>" + chapterTitle + "</h2>\n" + chapterContent;
            // Add the chapter content to the detailed data.
            Library.addChapter(bookId, chapterUrl, fullContent, chapterTitle);
            // Update the book's detailed file after adding the chapter.
            Library.updateBookData(bookId);
            return fullContent;
        } catch (IOException e) {
            return "Error fetching chapter content: " + e.getMessage();
        }
    }

    // New method: moved from urlfetch.java
    public static String[] fetchTitleAndAuthor(String urlString) {
        try {
            URL url = new URL(urlString);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            // Set a User-Agent to mimic a regular browser.
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
                    "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/96.0.4664.45 Safari/537.36");
            int responseCode = connection.getResponseCode();
            if (responseCode == HttpURLConnection.HTTP_OK) {
                BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream()));
                String inputLine;
                StringBuilder response = new StringBuilder();
                while ((inputLine = in.readLine()) != null) {
                    response.append(inputLine).append("\n");
                }
                in.close();
                
                String html = response.toString();
                Document doc = Jsoup.parse(html);
                Element titleElement = doc.select("h1.font-white").first();
                String title = (titleElement != null) ? titleElement.text() : "Title not found";
                Element authorElement = doc.select("h4 a.font-white").first();
                String author = (authorElement != null) ? authorElement.text() : "Author not found";
                return new String[]{title, author};
            } else {
                return new String[]{"Error", "GET request failed with code " + responseCode};
            }
        } catch (Exception e) {
            return new String[]{"Error", e.getMessage()};
        }
    }
}
