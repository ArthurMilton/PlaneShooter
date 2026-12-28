package com.planeshooter.game;

import org.junit.Test;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

import static org.junit.Assert.*;

/** 语言匹配规则,以及各语言文字文件是否完整、占位符是否一致。 */
public class LangTest {
    private static final Pattern PLACEHOLDER = Pattern.compile("%(\\d\\$s|%)");

    private static String match(String... tags) {
        List<Locale> list = new ArrayList<>();
        for (String t : tags) list.add(Locale.forLanguageTag(t));
        return Lang.match(list);
    }

    @Test public void systemLanguageMapsToSupportedOne() {
        assertEquals("zh-CN", match("zh-CN"));
        assertEquals("zh-CN", match("zh-Hans-HK"));
        assertEquals("zh-TW", match("zh-HK"));
        assertEquals("zh-TW", match("zh-Hant-MO"));
        assertEquals("pt", match("pt-BR"));
        assertEquals("ar", match("ar-EG"));
        assertEquals("id", match("id-ID"));
        assertEquals("ms", match("ms-MY"));
    }

    @Test public void unsupportedLanguageUsesNextPreferenceThenEnglish() {
        assertEquals("fr", match("sw-KE", "fr-FR"));
        assertEquals("en", match("sw-KE"));
        assertEquals("en", match());
    }

    @Test public void everyLanguageHasNameAndCompleteTexts() throws Exception {
        assertEquals(Lang.TAGS.length, Lang.NAMES.length);
        Map<String, String> base = read("values");
        assertTrue(base.size() > 200);
        for (String tag : Lang.TAGS) {
            Map<String, String> texts = read(folder(tag));
            assertEquals(tag + " keys", base.keySet(), texts.keySet());
            for (String key : base.keySet()) {
                assertFalse(tag + " empty " + key, texts.get(key).trim().isEmpty());
                assertEquals(tag + " placeholders " + key, placeholders(base.get(key)), placeholders(texts.get(key)));
            }
        }
    }

    @Test public void everyTextWithValuesCanBeFormatted() throws Exception {
        for (String tag : Lang.TAGS) {
            for (Map.Entry<String, String> e : read(folder(tag)).entrySet()) {
                if (!e.getValue().contains("$s")) continue;
                String shown = String.format(Locale.US, e.getValue(), 11, 22, 33);
                assertFalse(tag + " " + e.getKey(), shown.contains("$s"));
            }
        }
    }

    private static String folder(String tag) {
        if (tag.equals("en")) return "values";
        if (tag.equals("zh-CN")) return "values-zh";
        if (tag.equals("zh-TW")) return "values-zh-rTW";
        if (tag.equals("id")) return "values-in";   // 安卓资源目录沿用旧代码
        return "values-" + tag;
    }

    private static List<String> placeholders(String s) {
        List<String> found = new ArrayList<>();
        if (!s.contains("$s")) return found;   // 不带数值的文字原样显示,% 就是百分号
        Matcher m = PLACEHOLDER.matcher(s);
        while (m.find()) found.add(m.group());
        String[] sorted = found.toArray(new String[0]);
        Arrays.sort(sorted);
        return Arrays.asList(sorted);
    }

    private static Map<String, String> read(String folder) throws Exception {
        File file = new File("../res/" + folder + "/strings.xml");
        assertTrue("missing " + file, file.exists());
        NodeList nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
                .getElementsByTagName("string");
        Map<String, String> map = new TreeMap<>();
        for (int i = 0; i < nodes.getLength(); i++) {
            Element e = (Element) nodes.item(i);
            assertNull("duplicate " + e.getAttribute("name"), map.put(e.getAttribute("name"), e.getTextContent()));
        }
        return map;
    }
}
