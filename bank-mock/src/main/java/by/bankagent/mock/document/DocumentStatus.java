package by.bankagent.mock.document;

import java.util.Arrays;

/**
 * Document lifecycle. The specification gives codes only for READY_TO_SIGN, ACCEPTED and EXECUTED;
 * the codes and colours of DRAFT and REJECTED are assumptions of the mock.
 */
public enum DocumentStatus {
    DRAFT(17001, "Черновик", "Warning", "#8A8F98"),
    READY_TO_SIGN(17010, "Готов к подписанию", "InProgress", "#F5A623"),
    ACCEPTED(17020, "Принят банком", "InProgress", "#2B7DE9"),
    EXECUTED(17041, "Исполнен", "Success", "#21A19A"),
    REJECTED(17050, "Отклонен", "Error", "#E5484D");

    private final int id;
    private final String title;
    private final String iconName;
    private final String color;

    DocumentStatus(int id, String title, String iconName, String color) {
        this.id = id;
        this.title = title;
        this.iconName = iconName;
        this.color = color;
    }

    public static DocumentStatus ofId(int id) {
        return Arrays.stream(values())
                .filter(status -> status.id == id)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown document status id " + id));
    }

    public int id() {
        return id;
    }

    public String title() {
        return title;
    }

    public String iconName() {
        return iconName;
    }

    public String color() {
        return color;
    }
}
