package ai.linuxcare;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

@Component
class TrustedGuides {
    record Guide(String name, String text, Set<String> keywords) {}
    private static final Set<String> COMMON = Set.of("the", "and", "for", "with", "how", "can", "my",
            "what", "why", "when", "about", "should", "this", "that", "use", "using", "does", "on");
    private final List<Guide> guides;

    TrustedGuides() throws IOException {
        var resolver = new PathMatchingResourcePatternResolver();
        var loaded = new java.util.ArrayList<Guide>();
        for (var resource : resolver.getResources("classpath:/trusted/*.md")) {
            String contents = resource.getContentAsString(StandardCharsets.UTF_8).strip();
            var lines = contents.split("\\R", 3);
            if (lines.length != 3 || !lines[0].startsWith("# ") || !lines[1].startsWith("Keywords: ")) {
                throw new IOException("Invalid trusted guide format: " + resource.getFilename());
            }
            loaded.add(new Guide(resource.getFilename(), lines[2].strip(), terms(lines[1].substring(10))));
        }
        guides = List.copyOf(loaded);
    }

    List<Guide> retrieve(String question) {
        Set<String> wanted = terms(question);
        var ranked = guides.stream().filter(guide -> score(guide, wanted) > 0)
                .sorted(Comparator.<Guide>comparingInt(guide -> score(guide, wanted)).reversed()
                        .thenComparing(Guide::name))
                .limit(2).toList();
        return ranked.isEmpty()
                ? guides.stream().filter(guide -> guide.name().equals("First checks.md")).toList()
                : ranked;
    }

    private int score(Guide guide, Set<String> wanted) {
        var matches = new HashSet<>(guide.keywords());
        matches.retainAll(wanted);
        return matches.size();
    }

    private static Set<String> terms(String text) {
        return java.util.Arrays.stream(text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+"))
                .filter(word -> word.length() > 1 && !COMMON.contains(word)).collect(Collectors.toSet());
    }
}
