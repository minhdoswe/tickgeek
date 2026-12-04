package minhdoswe.tickgeek.module.auth.registration.name;

/** The two name boxes: their JSON field and the messages that name the box. */
enum NameBox {
    FIRST("firstName", "Enter your first name.", "Choose a different first name."),
    LAST("lastName", "Enter your last name.", "Choose a different last name.");

    private final String field;
    private final String missingMessage;
    private final String blockedMessage;

    NameBox(String field, String missingMessage, String blockedMessage) {
        this.field = field;
        this.missingMessage = missingMessage;
        this.blockedMessage = blockedMessage;
    }

    String field() {
        return field;
    }

    String missingMessage() {
        return missingMessage;
    }

    String blockedMessage() {
        return blockedMessage;
    }
}
