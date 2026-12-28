// SPDX-License-Identifier: LGPL-2.1-or-later
// Copyright (C) 2026 Moondisc contributors
package io.github.moondisc;

import java.io.File;
import java.util.*;
import java.util.regex.*;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.*;

/** Reads the app's strings.xml files on a PC and checks that every language is complete. */
final class Words {
    static final String[] LANGUAGES = {"", "-zh-rTW", "-zh-rCN", "-ja", "-ko", "-es", "-fr", "-de"};

    static Map<String, String> read(File res, String language) throws Exception {
        Map<String, String> m = new LinkedHashMap<>();
        NodeList l = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(new File(res, "values" + language + "/strings.xml")).getElementsByTagName("string");
        for (int i = 0; i < l.getLength(); i++) {
            Element e = (Element) l.item(i);
            String s = e.getTextContent();
            if (s.startsWith("\"") && s.endsWith("\"") && !s.endsWith("\\\"")) s = s.substring(1, s.length() - 1);
            m.put(e.getAttribute("name"), s.replace("\\\"", "\"").replace("\\'", "'"));
        }
        return m;
    }

    static void use(File res, String language) throws Exception {
        final Map<String, String> m = read(res, language);
        L.use(new L.Words() { public String find(String key) { return m.get(key); } });
        Locale.setDefault(language.isEmpty() ? Locale.ENGLISH : Locale.forLanguageTag(language.substring(1).replace("-r", "-")));
    }

    private static List<String> slots(String s) {
        List<String> l = new ArrayList<>();
        Matcher m = Pattern.compile("%(\\d\\$)?[.\\d]*[a-z]|%%").matcher(s);
        while (m.find()) l.add(m.group());
        Collections.sort(l);
        return l;
    }

    static void check(File res) throws Exception {
        Map<String, String> base = read(res, "");
        base.remove("app_name");
        for (String x : LANGUAGES) {
            Map<String, String> m = read(res, x);
            m.remove("app_name");
            boolean same = m.keySet().equals(base.keySet());
            for (String k : base.keySet()) if (m.containsKey(k) && !slots(base.get(k)).equals(slots(m.get(k)))) { same = false; System.out.println("     " + k + ": " + m.get(k)); }
            UiTest.check("texts complete, values" + x + " (" + m.size() + ")", same);
        }
    }
}
