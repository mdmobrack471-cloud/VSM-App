package com.vsmapp;

import java.util.List;

public final class VoterImportParserCheck {
    public static void main(String[] args) {
        List<VoterImportParser.Row> rows = VoterImportParser.parse(
                "১২৩|রহিম উদ্দিন|করিম উদ্দিন|আয়েশা বেগম|ঢাকা, বাংলাদেশ\n"
                        + "٤٥٦\tNadia Akter\tJamal Uddin\tMina Begum\tWard 4\n"
                        + "\n");
        check(rows.size() == 2, "blank lines are ignored");
        check("123".equals(rows.get(0).serialNo), "Bangla digits are normalized");
        check("রহিম উদ্দিন".equals(rows.get(0).name), "Bangla names are preserved");
        check("ঢাকা, বাংলাদেশ".equals(rows.get(0).address), "address column is retained");
        check("456".equals(rows.get(1).serialNo), "Arabic digits are normalized");
        check("Nadia Akter".equals(rows.get(1).name), "English names are preserved");
        check("12".equals(VoterImportParser.normalizeDigits("১২")), "search digits are normalized");
        System.out.println("VoterImportParser checks passed.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
