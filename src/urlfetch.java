import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

public class urlfetch {

    // Fetches the title and author from the given URL.
    public static String[] fetchTitleAndAuthor(String urlString) {
        try {
            URL url = new URL(urlString);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            // Set a User-Agent to mimic a regular browser
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) "
                    + "AppleWebKit/537.36 (KHTML, like Gecko) Chrome/96.0.4664.45 Safari/537.36");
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
                String title = titleElement != null ? titleElement.text() : "Title not found";
                Element authorElement = doc.select("h4 a.font-white").first();
                String author = authorElement != null ? authorElement.text() : "Author not found";
                return new String[]{title, author};
            } else {
                return new String[]{"Error", "GET request failed with code " + responseCode};
            }
        } catch (Exception e) {
            return new String[]{"Error", e.getMessage()};
        }
    }

    // Main method for standalone testing.
    public static void main(String[] args) {
        String url = "https://www.royalroad.com/fiction/110297/the-reaper-book-one-of-the-element-weaver-saga";
        String[] data = fetchTitleAndAuthor(url);
        System.out.println("Title: " + data[0]);
        System.out.println("Author: " + data[1]);
    }
}
