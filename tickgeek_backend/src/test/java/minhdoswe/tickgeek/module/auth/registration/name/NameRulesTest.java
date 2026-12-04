package minhdoswe.tickgeek.module.auth.registration.name;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import minhdoswe.tickgeek.support.TestProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NameRulesTest {

    private final BlockedWordRepository blockedWords = mock(BlockedWordRepository.class);
    private final NameRules rules = new NameRules(blockedWords, TestProperties.registration());

    /**
     * Proves names are stored in one clean form, so the same name typed two ways is the same.
     * <p>
     * Cases: "e" + combining acute → "é" (NFC); "  Mary \t  Ann  " → "Mary Ann"
     * (specs/004-complete-registration/research.md R9; spec FR-004).
     */
    @Test
    void cleansBothNames() {
        // When / Then: decomposed accents are composed and whitespace runs shrink to one space
        assertThat(rules.check("José", "  Mary \t  Ann  "))
                .isEqualTo(new CheckedNames("José", "Mary Ann"));
    }

    /**
     * Proves each box gets its own "enter" message when it is empty.
     * <p>
     * Cases: "" and "   " / null → firstName "Enter your first name.", lastName "Enter your last name."
     */
    @Test
    void refusesEmptyNames() {
        // When / Then: both boxes get their message
        assertThatThrownBy(() -> rules.check("   ", null))
                .isInstanceOfSatisfying(NameRejectedException.class, refused -> assertThat(refused.fields())
                        .containsEntry("firstName", List.of("Enter your first name."))
                        .containsEntry("lastName", List.of("Enter your last name.")));
    }

    /**
     * Proves the length limit counts characters as people see them.
     * <p>
     * Cases: 50 letters → accepted; 51 → "Use 50 characters or fewer."; 50 letters each with a
     * combining accent that has no precomposed form → accepted (spec FR-004).
     */
    @Test
    void limitsTheLengthInVisibleCharacters() {
        // When / Then: 50 letters are accepted and 51 refused
        assertThat(rules.check("a".repeat(50), "Nguyen").firstName()).hasSize(50);
        assertThat(firstNameMessage("a".repeat(51))).isEqualTo("Use 50 characters or fewer.");
        // When / Then: a letter plus a combining mark counts once
        assertThat(rules.check("q̃".repeat(50), "Nguyen")).isNotNull();
    }

    /**
     * Proves only letters, spaces, hyphens, apostrophes and periods are allowed, with at least one letter.
     * <p>
     * Cases: "B0b", "Bo!", "...", "-" → "Use letters, spaces, hyphens, apostrophes and periods only."
     * (spec FR-004; plan OQ3).
     */
    @ParameterizedTest
    @ValueSource(strings = {"B0b", "Bo!", "...", "-"})
    void refusesOtherCharacters(String name) {
        // When / Then: the name is refused with the characters message
        assertThat(firstNameMessage(name)).isEqualTo(NameRules.CHARACTERS_MESSAGE);
    }

    /**
     * Proves real names from many languages pass, with either kind of apostrophe.
     * <p>
     * Cases: O'Brien, O’Brien, Jean-Luc, J. R., Đặng, José, 李 → accepted (spec FR-004; plan OQ2).
     */
    @ParameterizedTest
    @ValueSource(strings = {"O'Brien", "O’Brien", "Jean-Luc", "J. R.", "Đặng", "José", "李"})
    void acceptsRealNames(String name) {
        // When / Then: the name is accepted as typed
        assertThat(rules.check(name, "Nguyen").firstName()).isEqualTo(name);
    }

    /**
     * Proves a blocked word is refused with the box's own message, without naming the word.
     * <p>
     * Cases: blocked first name → "Choose a different first name."; blocked last name →
     * "Choose a different last name." (spec FR-005, FR-007).
     */
    @Test
    void refusesBlockedWords() {
        // Given: every word is blocked
        when(blockedWords.anyBlocked(anyList())).thenReturn(true);

        // When / Then: each box gets its own message
        assertThatThrownBy(() -> rules.check("Admin", "Root"))
                .isInstanceOfSatisfying(NameRejectedException.class, refused -> assertThat(refused.fields())
                        .containsEntry("firstName", List.of("Choose a different first name."))
                        .containsEntry("lastName", List.of("Choose a different last name.")));
    }

    /**
     * Proves names are split into lower-case words on every separator before the blocked-list check.
     * <p>
     * Cases: "Bo-Admin" → [bo, admin]; "O’Admin" → [o, admin] (spec FR-005).
     */
    @Test
    void comparesLowerCaseWholeWords() {
        // When: names with separators are checked
        rules.check("Bo-Admin", "O’Admin");

        // Then: the blocked list was asked about their lower-case words
        verify(blockedWords).anyBlocked(List.of("bo", "admin"));
        verify(blockedWords).anyBlocked(List.of("o", "admin"));
    }

    /**
     * Proves the first failing check wins, so a box shows one message.
     * <p>
     * Cases: empty name is never sent to the blocked list; "B0b" (bad character) is not looked up.
     */
    @Test
    void stopsAtTheFirstProblem() {
        // When: an empty and a badly typed name are checked
        assertThatThrownBy(() -> rules.check("", "B0b")).isInstanceOf(NameRejectedException.class);

        // Then: neither reached the blocked list
        verify(blockedWords, never()).anyBlocked(anyList());
    }

    private String firstNameMessage(String firstName) {
        try {
            rules.check(firstName, "Nguyen");
            return null;
        } catch (NameRejectedException refused) {
            return refused.fields().get("firstName").getFirst();
        }
    }
}
