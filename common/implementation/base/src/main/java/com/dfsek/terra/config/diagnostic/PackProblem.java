package com.dfsek.terra.config.diagnostic;

import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.util.List;


/**
 * One thing wrong with a pack, ready to be read: what, where, why and how to fix it.
 *
 * @param file    path inside the pack, or null when no file is to blame
 * @param line    1 = first line, 0 = unknown
 * @param snippet the lines around it
 * @param route   files the pack.yml goes through to get there, when it is not the pack.yml itself
 * @param others  other places with the same mistake ({@code file:line})
 * @param cause   the original exception, for the full log
 */
public record PackProblem(String pack, boolean warning, String title, String file, int line, int column, List<Line> snippet,
                          List<String> why, List<String> fix, List<String> route, List<String> others, Throwable cause) {
    public record Line(int number, String text, boolean wrong) {}
    
    /** {@code file:line}, as editors understand it. */
    public String place() {
        return file == null ? null : line > 0 ? file + ":" + line : file;
    }
    
    /** For the console. */
    public List<String> plain() {
        List<String> out = new ObjectArrayList<>();
        out.add((warning ? "WARNING  " : "ERROR  ") + title);
        if (file != null) out.add("  Where    " + place() + (column > 0 ? " (column " + column + ")" : ""));
        if (!snippet.isEmpty()) {
            out.add("");
            int width = String.valueOf(snippet.getLast().number()).length();
            for (Line shown : snippet) out.add(("  " + (shown.wrong() ? ">" : " ") + " %" + width + "d | %s").formatted(shown.number(), shown.text()));
            out.add("");
        }
        section(out, "Why", why);
        section(out, "Fix", fix);
        section(out, "Also at", others);
        if (!route.isEmpty()) out.add("  Route    " + String.join(" -> ", route));
        return out;
    }
    
    private static void section(List<String> out, String name, List<String> lines) {
        for (int i = 0; i < lines.size(); i++) out.add("  %-8s %s".formatted(i == 0 ? name : "", lines.get(i)));
    }
}
