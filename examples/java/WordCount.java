import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.Map;
import java.util.TreeMap;

public class WordCount {
    public static void main(String[] args) throws IOException {
        String input = new String(System.in.readAllBytes(), StandardCharsets.UTF_8);

        Map<String, Integer> counts = new TreeMap<>();
        for (String word : input.split("\\s+")) {
            word = word.replaceAll("^[^\\p{Alnum}]+|[^\\p{Alnum}]+$", "").toLowerCase();
            if (!word.isEmpty()) {
                counts.merge(word, 1, Integer::sum);
            }
        }

        System.out.println("lines: " + input.lines().count());
        System.out.println("words: " + counts.values().stream().mapToInt(Integer::intValue).sum());
        System.out.println("unique words: " + counts.size());
        System.out.println("most common:");
        counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue(Comparator.reverseOrder()))
                .limit(5)
                .forEach(e -> System.out.printf("  %3d  %s%n", e.getValue(), e.getKey()));
    }
}
