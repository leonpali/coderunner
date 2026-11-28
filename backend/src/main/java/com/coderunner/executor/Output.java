package com.coderunner.executor;

final class Output {

    private Output() {
    }

    static String truncate(String s, int max) {
        if (s == null) {
            return "";
        }
        return s.length() <= max ? s : s.substring(0, max) + "\n... [output truncated]";
    }
}
