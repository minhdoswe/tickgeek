package minhdoswe.tickgeek.module.auth.registration.name;

import java.text.BreakIterator;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A name as it is checked and stored: NFC-normalized, each run of whitespace shrunk to one space,
 * no spaces at the ends (specs/004-complete-registration/research.md R9).
 */
public record CleanName(String value) {

    private static final Pattern WHITESPACE_RUN = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
    /** Spaces, periods, both apostrophes (' and ’) and hyphens separate words (spec FR-005). */
    private static final Pattern WORD_SEPARATORS = Pattern.compile("[ .'’-]+");

    public static CleanName of(String raw) {
        if (raw == null) {
            return new CleanName("");
        }
        String normalized = Normalizer.normalize(raw, Normalizer.Form.NFC);
        return new CleanName(WHITESPACE_RUN.matcher(normalized).replaceAll(" ").strip());
    }

    public boolean isEmpty() {
        return value.isEmpty();
    }

    /** Characters as people see them (grapheme clusters), so an accent never counts twice. */
    public int length() {
        BreakIterator characters = BreakIterator.getCharacterInstance(Locale.ROOT);
        characters.setText(value);
        int count = 0;
        while (characters.next() != BreakIterator.DONE) {
            count++;
        }
        return count;
    }

    /** The lower-case words compared with the blocked list. */
    public List<String> words() {
        return Arrays.stream(WORD_SEPARATORS.split(value))
                .filter(word -> !word.isEmpty())
                .map(word -> word.toLowerCase(Locale.ROOT))
                .toList();
    }
}
