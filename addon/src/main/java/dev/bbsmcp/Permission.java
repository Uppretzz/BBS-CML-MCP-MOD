package dev.bbsmcp;

public enum Permission {
    READ_ONLY("read-only"), MODIFY("modify"), FULL("full");

    public final String id;
    Permission(String id) { this.id = id; }

    public static Permission parse(String s) {
        for (Permission p : values()) if (p.id.equals(s)) return p;
        return MODIFY;
    }
    public Permission next() { return values()[(ordinal() + 1) % values().length]; }
}
