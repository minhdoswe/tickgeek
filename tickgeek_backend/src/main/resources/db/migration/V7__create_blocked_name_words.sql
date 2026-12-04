-- Words that may not appear as a whole word in a first or last name
-- (specs/004-complete-registration/data-model.md). Ships empty: the owner adds the words.
-- Only a new table: safe while the previous backend still serves during a deploy.
CREATE TABLE blocked_name_words (
    word TEXT PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),

    -- Lower-case, not empty, and a single word: no space, hyphen, apostrophe (' or ’) or period,
    -- because names are split into words on exactly those characters.
    CONSTRAINT blocked_name_words_word_check
        CHECK (word = lower(word) AND word <> '' AND word !~ '[ .''’-]')
);
