package com.planeshooter.game;

import android.content.Context;

/** 本机扩展的挂接点。仓库里没有扩展,这里全部原样返回;本机构建带有 LocalExtras 类时由它接管。 */
public class Extras {

    private static Extras current;

    public static synchronized Extras get() {
        if (current == null) {
            try {
                current = (Extras) Class.forName("com.planeshooter.game.LocalExtras").getDeclaredConstructor().newInstance();
            } catch (ReflectiveOperationException none) {
                current = new Extras();
            }
        }
        return current;
    }

    public GameWorld newWorld(Context c, Prefs.SaveData save, boolean startPaused, int level) {
        return new GameWorld(c, save, startPaused, level);
    }

    long coins(Context c, long saved) {
        return saved;
    }

    long diamonds(Context c, long saved) {
        return saved;
    }

    /** 战机、僚机和关卡是否开放。 */
    boolean open(Context c, boolean earned) {
        return earned;
    }
}
