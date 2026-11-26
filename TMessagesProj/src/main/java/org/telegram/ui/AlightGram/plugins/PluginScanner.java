package org.telegram.ui.AlightGram.plugins;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.regex.Pattern;

/**
 * AlightGram: static safety scan of a .eaf plugin before it is installed.
 *
 * This is NOT a traditional antivirus — a plugin is sandboxed JavaScript that cannot touch
 * files, the system or Java classes (see {@link PluginRuntime}), so it cannot be a classic
 * virus. Instead the scanner reads the plugin's code and flags intent:
 *   - attempts to break out of the sandbox (reaching Java / Android / reflection);
 *   - hidden / obfuscated code and dynamic eval, which exist to hide what a plugin does;
 *   - risky data flows (reading your messages or profile and sending them somewhere).
 *
 * It returns a {@link Report} shown in the install dialog so the person decides with the
 * facts in front of them. Pure Java, no Android dependencies — kept unit-testable.
 */
public class PluginScanner {

    public enum Risk {
        SAFE, WARNING, DANGER;

        Risk max(Risk other) {
            return ordinal() >= other.ordinal() ? this : other;
        }
    }

    /** One kind of finding. {@code level} is its base severity. */
    public enum Kind {
        SANDBOX_ESCAPE(Risk.DANGER),
        DYNAMIC_CODE(Risk.WARNING),
        OBFUSCATION(Risk.WARNING),
        READS_MESSAGES(Risk.WARNING),
        SENDS_MESSAGES(Risk.WARNING),
        READS_PROFILE(Risk.WARNING),
        OPENS_LINKS(Risk.WARNING),
        INSECURE_URL(Risk.WARNING);

        public final Risk level;

        Kind(Risk level) {
            this.level = level;
        }
    }

    public static class Report {
        public Risk overall = Risk.SAFE;
        public final List<Kind> findings = new ArrayList<>();

        public boolean isSafe() {
            return overall == Risk.SAFE;
        }
    }

    // identifiers that only make sense when trying to reach Java / Android / reflection
    private static final Pattern SANDBOX_ESCAPE = Pattern.compile(
        "\\b(Packages|importClass|importPackage|JavaAdapter|JavaImporter|getClass|java|javax|android|androidx|dalvik|sun|org\\.telegram|Runtime|ProcessBuilder|loadClass|forName)\\b"
            + "|\\bconstructor\\s*(\\.\\s*constructor|\\[)"
            + "|__proto__|__parent__|__noSuchMethod__|\\[\\s*[\"']constructor[\"']\\s*\\]"
    );
    private static final Pattern DYNAMIC_CODE = Pattern.compile(
        "\\beval\\s*\\(|\\bnew\\s+Function\\s*\\(|(^|[^.\\w])Function\\s*\\(|\\bsetTimeout\\s*\\(\\s*[\"'`]"
    );
    private static final Pattern DECODERS = Pattern.compile("\\b(atob|unescape|decodeURIComponent|fromCharCode)\\b");
    private static final Pattern HEX_ESCAPE = Pattern.compile("\\\\(x[0-9A-Fa-f]{2}|u[0-9A-Fa-f]{4})");

    public static Report scan(String source) {
        final Report report = new Report();
        if (source == null || source.isEmpty()) {
            return report;
        }

        final StringBuilder codeBuilder = new StringBuilder(source.length());
        final List<String> strings = new ArrayList<>();
        stripCommentsAndStrings(source, codeBuilder, strings);
        final String code = codeBuilder.toString();

        final EnumSet<Kind> found = EnumSet.noneOf(Kind.class);

        if (SANDBOX_ESCAPE.matcher(code).find()) {
            found.add(Kind.SANDBOX_ESCAPE);
        }
        final boolean dynamicCode = DYNAMIC_CODE.matcher(code).find();
        if (dynamicCode) {
            found.add(Kind.DYNAMIC_CODE);
        }

        // obfuscation: long base64-ish blobs, many hex escapes, or decoders feeding dynamic code
        boolean obfuscated = false;
        for (String s : strings) {
            if (s.length() >= 120 && base64Ratio(s) > 0.92f) {
                obfuscated = true;
                break;
            }
        }
        int hexEscapes = 0;
        final java.util.regex.Matcher hm = HEX_ESCAPE.matcher(source);
        while (hm.find() && hexEscapes <= 24) {
            hexEscapes++;
        }
        if (hexEscapes > 24) {
            obfuscated = true;
        }
        final boolean decoders = DECODERS.matcher(code).find();
        if (obfuscated || (decoders && dynamicCode)) {
            found.add(Kind.OBFUSCATION);
        }

        // capability / data-flow analysis
        final boolean readsMessages = code.contains("onMessageReceived");
        final boolean sends = code.contains("sendMessage");
        final boolean readsProfile = Pattern.compile("\\.me\\s*\\(").matcher(code).find();
        final boolean opensLinks = code.contains("openUrl");
        if (readsMessages) {
            found.add(Kind.READS_MESSAGES);
        }
        if (readsMessages && sends) {
            found.add(Kind.SENDS_MESSAGES);
        }
        if (readsProfile) {
            found.add(Kind.READS_PROFILE);
        }
        if (opensLinks && (readsMessages || readsProfile)) {
            found.add(Kind.OPENS_LINKS);
        }
        for (String s : strings) {
            if (s.contains("http://")) {
                found.add(Kind.INSECURE_URL);
                break;
            }
        }

        for (Kind kind : found) {
            report.findings.add(kind);
            report.overall = report.overall.max(kind.level);
        }
        // code that is both hidden and self-modifying, or hidden and escaping, is treated as dangerous
        if (found.contains(Kind.OBFUSCATION) && (dynamicCode || found.contains(Kind.SANDBOX_ESCAPE))) {
            report.overall = Risk.DANGER;
        }
        // reads your data and sends it to a plaintext external endpoint — the classic exfiltration pattern
        if (opensLinks && (readsMessages || readsProfile) && found.contains(Kind.INSECURE_URL)) {
            report.overall = Risk.DANGER;
        }
        // stable order: dangerous first
        java.util.Collections.sort(report.findings, (a, b) -> b.level.ordinal() - a.level.ordinal());
        return report;
    }

    private static float base64Ratio(String s) {
        int ok = 0;
        for (int i = 0; i < s.length(); i++) {
            final char c = s.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '+' || c == '/' || c == '=') {
                ok++;
            }
        }
        return ok / (float) s.length();
    }

    /**
     * Light JS lexer: blanks out line/block comments and string/template literals in {@code outCode}
     * (so identifier checks don't trip on text), and collects the literal contents into {@code outStrings}.
     */
    private static void stripCommentsAndStrings(String src, StringBuilder outCode, List<String> outStrings) {
        final int n = src.length();
        int i = 0;
        while (i < n) {
            final char c = src.charAt(i);
            final char next = i + 1 < n ? src.charAt(i + 1) : '\0';
            if (c == '/' && next == '/') {
                i += 2;
                while (i < n && src.charAt(i) != '\n') i++;
            } else if (c == '/' && next == '*') {
                i += 2;
                while (i < n && !(src.charAt(i) == '*' && i + 1 < n && src.charAt(i + 1) == '/')) i++;
                i += 2;
            } else if (c == '"' || c == '\'' || c == '`') {
                final char quote = c;
                i++;
                final StringBuilder content = new StringBuilder();
                while (i < n) {
                    final char d = src.charAt(i);
                    if (d == '\\' && i + 1 < n) {
                        content.append(src.charAt(i + 1));
                        i += 2;
                        continue;
                    }
                    if (d == quote) {
                        i++;
                        break;
                    }
                    content.append(d);
                    i++;
                }
                outStrings.add(content.toString());
                outCode.append(' '); // keep tokens separated
            } else {
                outCode.append(c);
                i++;
            }
        }
    }
}
