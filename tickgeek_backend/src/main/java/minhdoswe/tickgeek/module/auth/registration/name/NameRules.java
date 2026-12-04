package minhdoswe.tickgeek.module.auth.registration.name;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import minhdoswe.tickgeek.config.RegistrationProperties;

/**
 * The single source of the name rules: clean both names, then check each one; the first failing
 * check gives that box's message (specs/004-complete-registration/research.md R9, R10).
 */
@Component
public class NameRules {

    public static final String CHARACTERS_MESSAGE = "Use letters, spaces, hyphens, apostrophes and periods only.";
    /** Letters (with combining accents), spaces, periods, both apostrophes and hyphens. */
    private static final Pattern ALLOWED = Pattern.compile("[\\p{L}\\p{M} .'’-]+");
    private static final Pattern LETTER = Pattern.compile("\\p{L}");

    private final BlockedWordRepository blockedWords;
    private final RegistrationProperties properties;

    public NameRules(BlockedWordRepository blockedWords, RegistrationProperties properties) {
        this.blockedWords = blockedWords;
        this.properties = properties;
    }

    /** Both names, cleaned; throws NameRejectedException with a message per refused box. */
    public CheckedNames check(String firstName, String lastName) {
        CleanName first = CleanName.of(firstName);
        CleanName last = CleanName.of(lastName);
        Map<String, List<String>> problems = new LinkedHashMap<>();
        problem(first, NameBox.FIRST).ifPresent(message -> problems.put(NameBox.FIRST.field(), List.of(message)));
        problem(last, NameBox.LAST).ifPresent(message -> problems.put(NameBox.LAST.field(), List.of(message)));
        if (!problems.isEmpty()) {
            throw new NameRejectedException(problems);
        }
        return new CheckedNames(first.value(), last.value());
    }

    private Optional<String> problem(CleanName name, NameBox box) {
        if (name.isEmpty()) {
            return Optional.of(box.missingMessage());
        }
        if (name.length() > properties.nameMaxLength()) {
            return Optional.of(tooLongMessage());
        }
        if (!ALLOWED.matcher(name.value()).matches() || !LETTER.matcher(name.value()).find()) {
            return Optional.of(CHARACTERS_MESSAGE);
        }
        if (blockedWords.anyBlocked(name.words())) {
            return Optional.of(box.blockedMessage());
        }
        return Optional.empty();
    }

    private String tooLongMessage() {
        return "Use " + properties.nameMaxLength() + " characters or fewer.";
    }
}
