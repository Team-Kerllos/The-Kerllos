// SPDX-License-Identifier: MIT
package io.github.andrewnovkerllos.thekerllos.mana;

/** The four mana variables. Identifiers are the stable command/NBT keys. */
public enum ManaAttribute {
    MANA1("mana1", "本源之力"),
    MANA2("mana2", "虚无之力"),
    MANA3("mana3", "衍构之力"),
    MANA4("mana4", "第四态之力");

    private final String id;
    private final String displayName;

    ManaAttribute(final String id, final String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    /** Accepts the id, the Chinese name, or a short numeric alias (mana1..manifest4 both work). */
    public static ManaAttribute byName(final String raw) {
        final String name = raw.toLowerCase(java.util.Locale.ROOT);
        for (final ManaAttribute attribute : values()) {
            if (attribute.id.equals(name) || attribute.displayName.equals(raw)) {
                return attribute;
            }
        }
        if (name.length() == 1 && name.charAt(0) >= '1' && name.charAt(0) <= '4') {
            return values()[name.charAt(0) - '1'];
        }
        return null;
    }

    public static java.util.List<String> ids() {
        final java.util.List<String> list = new java.util.ArrayList<>(values().length);
        for (final ManaAttribute attribute : values()) {
            list.add(attribute.id);
        }
        return list;
    }
}
