package dev.rclient.solar;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Solar Client changelog (Rclient/CHANGELOG.md, bundled into the mod as assets/rclient/changelog.md). Markdown subset:
 * "## 1.0.15 (date)" starts a release, "### New" a section, "- text" an entry; anything else is ignored.
 */
public final class Changelog {
    public record Section(String title, List<String> entries) {}
    public record Release(String title, List<Section> sections) {
        /** Version number from the heading ("1.0.15 (2026-11-26)" -> "1.0.15"). */
        public String version() {
            int sp = title.indexOf(' ');
            return sp < 0 ? title : title.substring(0, sp);
        }

        public List<String> allEntries() {
            List<String> out = new ArrayList<>();
            for (Section s : sections) out.addAll(s.entries());
            return out;
        }
    }

    private static final String RESOURCE = "/assets/rclient/changelog.md";
    private static List<Release> cached;

    private Changelog() {}

    public static List<Release> parse(String markdown) {
        List<Release> releases = new ArrayList<>();
        Release release = null;
        Section section = null;
        for (String raw : markdown.split("\\R")) {
            String line = raw.strip();
            if (line.startsWith("### ")) {
                if (release == null) continue;
                section = new Section(line.substring(4).strip(), new ArrayList<>());
                release.sections().add(section);
            } else if (line.startsWith("## ")) {
                release = new Release(line.substring(3).strip(), new ArrayList<>());
                releases.add(release);
                section = null;
            } else if ((line.startsWith("- ") || line.startsWith("* ")) && release != null) {
                if (section == null) {
                    section = new Section("", new ArrayList<>());
                    release.sections().add(section);
                }
                section.entries().add(line.substring(2).strip());
            }
        }
        return releases;
    }

    /** The changelog bundled with this mod build, newest release first; empty if it is missing. */
    public static synchronized List<Release> bundled() {
        if (cached == null) {
            try (InputStream in = Changelog.class.getResourceAsStream(RESOURCE)) {
                cached = in == null ? List.of() : parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException | RuntimeException e) {
                cached = List.of();
            }
        }
        return cached;
    }
}
