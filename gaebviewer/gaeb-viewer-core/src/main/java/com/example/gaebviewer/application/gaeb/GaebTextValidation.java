package com.example.gaebviewer.application.gaeb;

public final class GaebTextValidation {
    private GaebTextValidation() {
    }

    public static void requireXmlText(String text, String field) {
        if (text == null) {
            throw new IllegalArgumentException(field + " darf nicht fehlen.");
        }
        for (int i = 0; i < text.length();) {
            int codePoint = text.codePointAt(i);
            if (!(codePoint == 0x9 || codePoint == 0xA || codePoint == 0xD
                    || codePoint >= 0x20 && codePoint <= 0xD7FF
                    || codePoint >= 0xE000 && codePoint <= 0xFFFD
                    || codePoint >= 0x10000 && codePoint <= 0x10FFFF)) {
                throw new IllegalArgumentException(field + " enthält ein ungültiges XML-Zeichen.");
            }
            i += Character.charCount(codePoint);
        }
    }

    public static void requireAreaLabel(String text) {
        requireXmlText(text, "Die Bereichsbezeichnung");
        if (text.isBlank() || text.length() > 100000 || text.indexOf('\t') >= 0) {
            throw new IllegalArgumentException(
                    "Die Bereichsbezeichnung muss 1 bis 100000 Zeichen ohne Tabulatoren enthalten.");
        }
    }

    public static void requireHierarchyLabelCharacters(String text) {
        requireXmlText(text, "Die Stufenbezeichnung");
        if (text.indexOf('\n') >= 0 || text.indexOf('\r') >= 0 || text.indexOf('\t') >= 0) {
            throw new IllegalArgumentException("Die Stufenbezeichnung darf keine Zeilenumbrüche oder Tabulatoren enthalten.");
        }
    }
}
