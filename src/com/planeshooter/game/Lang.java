package com.planeshooter.game;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.text.TextUtils;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** 多语言:跟随系统或手动选择、取词、数字格式。各语言的文字在 res 的 values 目录里。 */
public final class Lang {

    /** 支持的语言,设置页按此顺序显示。新增语言:这里加一项,再建对应的 values 目录。 */
    static final String[] TAGS = {
            "zh-CN", "zh-TW", "en", "es", "pt", "fr", "de", "it", "ru", "tr",
            "id", "ms", "vi", "th", "ja", "ko", "hi", "bn", "ur", "ar"};

    /** 每种语言对自己的叫法,不随界面语言变化。 */
    static final String[] NAMES = {
            "简体中文", "繁體中文", "English", "Español", "Português", "Français", "Deutsch", "Italiano",
            "Русский", "Türkçe", "Bahasa Indonesia", "Bahasa Melayu", "Tiếng Việt", "ไทย", "日本語",
            "한국어", "हिन्दी", "বাংলা", "اردو", "العربية"};

    private Lang() {
    }

    // ---------------- 选择语言 ----------------

    /** 当前应显示的语言:玩家选过就用所选,否则跟随系统。 */
    static String current(Context c) {
        String chosen = Prefs.getLanguage(c);
        return indexOf(chosen) >= 0 ? chosen : match(systemLocales());
    }

    static int indexOf(String tag) {
        for (int i = 0; i < TAGS.length; i++) {
            if (TAGS[i].equals(tag)) return i;
        }
        return -1;
    }

    /** 按系统语言的优先顺序取第一个支持的;都不支持则用英语。 */
    static String match(List<Locale> wanted) {
        for (Locale l : wanted) {
            String lang = l.getLanguage();
            if (lang.equals("zh")) return isTraditional(l) ? "zh-TW" : "zh-CN";
            if (lang.equals("in")) lang = "id";   // 旧系统对印尼语的代码
            if (indexOf(lang) >= 0) return lang;
        }
        return "en";
    }

    private static boolean isTraditional(Locale l) {
        if (l.getScript().length() > 0) return l.getScript().equals("Hant");
        String region = l.getCountry();
        return region.equals("TW") || region.equals("HK") || region.equals("MO");
    }

    private static List<Locale> systemLocales() {
        // 用系统级配置:页面自身的配置已经被 wrap() 换成所选语言
        Configuration cfg = Resources.getSystem().getConfiguration();
        List<Locale> list = new ArrayList<Locale>();
        if (Build.VERSION.SDK_INT >= 24) {
            for (int i = 0; i < cfg.getLocales().size(); i++) list.add(cfg.getLocales().get(i));
        } else {
            list.add(cfg.locale);
        }
        return list;
    }

    // ---------------- 应用到页面 ----------------

    /** 在 attachBaseContext 中调用,使该页面加载所选语言的文字。 */
    static Context wrap(Context base) {
        Configuration cfg = new Configuration();
        cfg.fontScale = 0;   // 0 表示不覆盖,沿用玩家的系统字号
        cfg.setLocale(useAsDefault(base));
        return base.createConfigurationContext(cfg);
    }

    /** 汉字字形(中/日)和数字格式都取自默认语言;系统配置变化会把它改回去,所以每次回到页面都重设。 */
    static Locale useAsDefault(Context c) {
        Locale locale = Locale.forLanguageTag(current(c));
        Locale.setDefault(locale);
        return locale;
    }

    /** 阿拉伯语、乌尔都语从右往左排。 */
    static boolean isRtl() {
        return TextUtils.getLayoutDirectionFromLocale(Locale.getDefault()) == View.LAYOUT_DIRECTION_RTL;
    }

    static void applyDirection(Activity a) {
        View decor = a.getWindow().getDecorView();
        decor.setLayoutDirection(isRtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        // 以拉丁字母或数字开头的行默认会靠左,这里统一成靠右
        if (isRtl()) decor.setTextDirection(View.TEXT_DIRECTION_RTL);
    }

    // ---------------- 取词与数字 ----------------

    static String text(Context c, int id, Object... args) {
        String s = c.getString(id);
        if (s == null) return "";   // JVM 单元测试中没有安卓资源
        return args.length == 0 ? s : String.format(Locale.US, s, args);
    }

    /** 带千位分隔的整数,分隔符随语言。 */
    static String number(long n) {
        return String.format(numberLocale(), "%,d", n);
    }

    static String decimal(float v) {
        return String.format(numberLocale(), "%.1f", v);
    }

    /** 这几种语言在部分手机上会输出本地数字,统一用 0-9,与画面上其他数字一致。 */
    private static Locale numberLocale() {
        Locale l = Locale.getDefault();
        String lang = l.getLanguage();
        boolean localDigits = lang.equals("ar") || lang.equals("ur") || lang.equals("bn") || lang.equals("hi");
        return localDigits ? Locale.US : l;
    }
}
