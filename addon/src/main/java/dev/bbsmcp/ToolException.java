package dev.bbsmcp;

public class ToolException extends Exception {
    public final String code;
    public ToolException(String code, String message) { super(message); this.code = code; }
}
