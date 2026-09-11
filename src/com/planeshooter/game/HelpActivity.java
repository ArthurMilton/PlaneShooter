package com.planeshooter.game;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 帮助:操作说明、道具、货币、连击、敌机图鉴、进度规则。 */
public class HelpActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        UiUtil.applyImmersive(this);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(UiUtil.C_BG);
        scroll.setFillViewport(true);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = UiUtil.dp(this, 24);
        col.setPadding(pad, UiUtil.dp(this, 48), pad, pad);
        scroll.addView(col);

        TextView title = UiUtil.makeText(this, "帮 助", 30, UiUtil.C_PRIMARY, true);
        col.addView(title, vlp(0));

        section(col, "🕹 基本操作",
                "手指在屏幕任意位置拖动即可操控战机,战机自动开火。\n\n" +
                        "两种操作方式(设置或暂停菜单中可随时切换):\n" +
                        "· 相对拖动 —— 战机跟随手指的移动方向,灵敏度可调;\n" +
                        "· 跟随手指 —— 战机直接吸附在手指上方,指哪打哪。\n\n" +
                        "左下角炸弹按钮:清空全屏弹幕、重创全场敌机,并对 Boss 造成其最大生命 " +
                        "60%~75% 的巨额伤害!使用后冷却 5 秒(按钮上显示倒计时);Boss 入场与二阶段变身期间不可用(按钮变灰)。" +
                        "炸弹威力会随波数略微衰减,可在补给站「增强炸弹威力」无限提升;炸弹可无限囤积。");

        section(col, "🎁 道具",
                "击坠敌机有概率掉落,进入吸附范围后必定追上你:\n" +
                        "· P(蓝)—— 火力升级,最高 5 级;3 级解锁跟踪导弹,5 级双发;\n" +
                        "  火力满级后再捡 P:进入 6 秒「暴走」,射速暴增!\n" +
                        "· B(橙)—— 炸弹 +1;\n" +
                        "· W(青)—— 僚机 +2;\n" +
                        "· H(绿)—— 紧急维修,恢复 40% 生命上限(每 4~7 波保底掉落);\n" +
                        "· D(蓝)—— 护盾,碰到立即开启 6 秒能量罩护住整个编队(主机+僚机);护盾期间敌方弹幕碰到罩子即被吸收消失,不再穿身(每 2~3 波保底掉落);\n" +
                        "· S(紫)—— 技能(详见下方);\n" +
                        "· 钻石(青色宝石)—— 高级货币(每 3~6 波保底掉 10~20 颗,用于战前准备和复活)。\n\n" +
                        "P/W/B/S/D 等道具碰到屏幕边缘会反弹、永不消失;金币掉出屏幕会消失。\n" +
                        "每次受到伤害:扣生命值、火力降 1 级,并清除附近弹幕(2 秒无敌)。");

        section(col, "✈️ 僚机系统",
                "击坠敌机有概率掉落 W 道具,每个 +2 架僚机(库存显示在右上角)。\n" +
                        "僚机自动填满战机的僚机位(普通战机 2 个,堡垒轰炸机 4 个:" +
                        "左右各一 + 左上右上各一)。\n\n" +
                        "僚机各有固定血量(按种类不同,越高级越耐打),各自独立计算(无血条),打光即爆炸并扣库存," +
                        "稍后由库存自动补位。主机被击坠时,场上僚机全部殉爆并扣除!\n\n" +
                        "僚机类型在「机库」购买切换:机炮(直射)/ 散射(三向)/ " +
                        "导弹(自动锁敌)/ 光束(每隔约 4 秒喷射 1 秒,可挡敌方子弹)/ " +
                        "电弧(链式闪电,跳劈最多 3 个敌人)/ 穿甲(重弹完全贯穿所有敌机)。\n" +
                        "僚机子弹始终是僚机自身的颜色,不随主战机改变。");

        section(col, "🛩 机库",
                "可购买 7 种战机(前 4 架用金币,后 3 架用钻石),越贵越强(生命上限不同),且每架拥有专属弹幕:\n" +
                        "· 苍隼(初始)—— 均衡直射 + 高级斜射;\n" +
                        "· 赤焰 —— 窄距多联机炮,射速极快;\n" +
                        "· 雷霆 —— 重型磁轨炮,少而痛(单发伤害 x2,不贯穿);\n" +
                        "· 幽灵 —— 广角扇形散射,清杂王;\n" +
                        "· 星河旗舰 —— 宽幅弹幕墙 + 侧翼斜射;\n" +
                        "· 堡垒轰炸机 —— 重型弹幕横排(伤害 x2)+ 多发跟踪导弹(满火力 4 颗),4 僚机位;\n" +
                        "· 湮灭者 —— 贯穿波动炮,完全贯穿所有敌机(伤害 x2)。\n" +
                        "战机与僚机切换在新游戏或补给站中生效;" +
                        "继续游戏会继承上次退出时的生命值。");

        section(col, "❤️ 生命与复活",
                "战机拥有生命值(基础随战机,可用「强化装甲」提升上限):\n" +
                        "· 普通敌机弹幕:造成上限 10%~25% 伤害;\n" +
                        "· Boss 弹幕:造成上限 20%~50% 伤害;\n" +
                        "· Boss 贯穿激光(必杀技):碰到直接清空生命!\n" +
                        "· 敌机撞击:约 20%~30%(Boss 机体 50%)。\n\n" +
                        "战机被击落时先播放约 1.5 秒爆炸(伴随升腾烟雾散去),再弹出复活界面:可花钻石复活," +
                        "每局最多 4 次,费用递增 20 → 40 → 80 → 160 钻石。复活满血并获 3 秒无敌;" +
                        "也可放弃,直接进入结算界面。");

        section(col, "💰 金币 / 钻石与强化",
                "敌机击坠掉落三种钱币:铜币=1(必掉)/ 银币=10(50%)/ 金币=100(30%);" +
                        "Boss 必掉大量金币。钱币进入磁吸范围后必定入账。\n\n" +
                        "【钻石】高级货币(每 3~6 波保底掉 10~20 颗),用于:\n" +
                        "· 点「新游戏」后的「战前准备」—— 用钻石买永久强化:" +
                        "初始火力 / 强化装甲 / 炸弹挂载 / 金币磁铁(30 钻石起,递增,每局重置);\n" +
                        "· 战机复活。\n\n" +
                        "【金币】局内消耗,只在补给站使用(详见下方);难度影响金币收益:简单 -20%,困难 +30%。");

        section(col, "🔥 连击",
                "连续击坠敌机积累连击数,提升得分倍率:\n" +
                        "· 8 连击 → x1.5\n" +
                        "· 20 连击 → x2\n" +
                        "· 40 连击 → x3\n" +
                        "3 秒未击坠或被击中,连击清零。");

        section(col, "👾 敌机图鉴",
                "· 红色小型机 —— 快速俯冲,高波次会瞄准射击;\n" +
                        "· 青色编队机 —— 成队从侧翼曲线突袭;\n" +
                        "· 黄色神风机 —— 先锁定(红线警示)再全速冲撞,赶紧躲开!\n" +
                        "· 橙色中型机 —— 朝你瞄准射击;\n" +
                        "· 紫色大型机 —— 三向扇形弹幕,血厚;\n" +
                        "· 橄榄色布雷机(第 8 波起)—— 横穿屏幕布设漂浮地雷,地雷超时会炸成弹片;\n" +
                        "· 青绿护盾机(第 12 波起)—— 先打破能量护盾才能伤及本体;\n" +
                        "· 小 BOSS(第 5/15/25… 波)—— 一管血;每个 Boss 形态、名号、弹幕都不同,登场顺序每局打乱;\n" +
                        "· 大 BOSS(第 10/20/30… 波)—— 血条蓝色覆盖红色:先打蓝条(一阶段)," +
                        "蓝条打空露出红条 → 回到中央变身二阶段(长出尖刺、提速、必杀更频繁、追加双螺旋)。\n\n" +
                        "BOSS 共通:登场时有两声警告,入场期间 Boss 无敌、我方也无敌(残留弹幕会直接穿过)," +
                        "稍后才正式开打;居中游弋攻击,定期蓄力(红色警示线)后发射贯穿激光 —— " +
                        "碰到必死,务必横向躲避!击败后会有一段爆炸,稍候才会进入补给站。");

        section(col, "⚡ S 技能",
                "每架战机有专属 S 技能(右下角按钮),激活后弹幕替换为强力技能(伤害约为普通弹幕的 5 倍," +
                        "幽灵分身为 2 倍;并随补给站「武器伤害」升级一同加强),释放期间战机与僚机全程无敌。\n" +
                        "持续时间初始 6 秒,可在补给站升级:6→8→10→12→14→16→20 秒(逐级越来越贵)。\n" +
                        "技能每 3~6 波保底掉落(场上最多囤 2 个掉落),也可在补给站购买,上限 5 个。\n\n" +
                        "· 苍隼·锁定猎杀 —— 持续射出大量自动追踪的羽刃,屏上每个敌人都被追着打;\n" +
                        "· 赤焰·熔火喷流 —— 机头喷出半屏火焰锥,持续灼烧;\n" +
                        "· 雷霆·雷暴过载 —— 不发子弹,在全场敌人之间反复跳劈的连锁闪电;\n" +
                        "· 幽灵·幻影分身 —— 召唤两个镜像分身贴在两侧(僚机让位到更外侧),三机同步齐射;\n" +
                        "· 星河旗舰·星海弹幕 —— 一整面全宽弹幕墙;\n" +
                        "· 湮灭者·湮灭射线 —— 机头发射贯穿一切的巨型激光柱;\n" +
                        "· 堡垒·饱和轰炸 —— 每秒以 8×3 阵列齐射 24 枚跟踪导弹,落点范围爆炸。\n\n" +
                        "另外:火力满级后再捡 P 进入 6 秒「暴走」,主炮与僚机伤害翻倍(2 倍)、射速加快" +
                        "(暴走期间光束僚机连续直射、电弧提频)。");

        section(col, "🚢 补给站(航母)",
                "第 80 波前每 10 波、之后每 5 波,友方航母抵达。" +
                        "驾驶战机飞入航母光圈即可补给;8 秒内未进入或点「返回」,航母会离场。\n\n" +
                        "补给站用【局内金币】购买(立即生效):\n" +
                        "· 增强炸弹威力(第 20 波后解锁,无限)\n" +
                        "· 购买僚机 +2(价格随僚机数上涨、战损回落)\n" +
                        "· 购买 S(数量满 5 显示 FULL,用掉后回落)\n" +
                        "· 升级 S 持续时间(6→20 秒)\n" +
                        "· 武器伤害(无限,+10%/级)\n" +
                        "· 维修回血(按缺失血量计价,血越少越贵,满血不可用)\n" +
                        "· 机库 / 钻石兑换 / 基础补给(钻石现场补强)");

        section(col, "📈 难度递增",
                "每过一波,敌机与 Boss 的血量都会渐渐提高,弹幕速度也会越来越快" +
                        "(有上限)。合理利用强化、僚机和炸弹走得更远。");

        section(col, "💾 进度与存档",
                "每波开始自动存档;暂停菜单「保存并退出」或切到后台也会保存。\n" +
                        "有存档时主菜单会出现「继续游戏」按钮,从所存波次继续。\n" +
                        "游戏结束后存档清除,成绩自动记入最高分榜(前十)。");

        Button back = UiUtil.makeButton(this, "返 回", UiUtil.C_PRIMARY);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                UiUtil.dp(this, 220), LinearLayout.LayoutParams.WRAP_CONTENT);
        blp.topMargin = UiUtil.dp(this, 28);
        blp.gravity = Gravity.CENTER_HORIZONTAL;
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                SoundManager.get(HelpActivity.this).play(SoundManager.CLICK);
                finish();
            }
        });
        col.addView(back, blp);

        setContentView(scroll);
    }

    private LinearLayout.LayoutParams vlp(int topDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.topMargin = UiUtil.dp(this, topDp);
        return p;
    }

    private void section(LinearLayout parent, String head, String body) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = UiUtil.dp(this, 16);
        box.setPadding(p, p, p, p);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x14FFFFFF);
        bg.setCornerRadius(UiUtil.dp(this, 12));
        bg.setStroke(UiUtil.dp(this, 1), 0x33FFFFFF);
        box.setBackground(bg);

        TextView h = new TextView(this);
        h.setText(head);
        h.setTextSize(17);
        h.setTextColor(Color.WHITE);
        h.setTypeface(Typeface.DEFAULT_BOLD);
        box.addView(h);

        TextView b = new TextView(this);
        b.setText(body);
        b.setTextSize(14);
        b.setTextColor(0xFFB0BEC5);
        b.setLineSpacing(UiUtil.dp(this, 3), 1f);
        b.setPadding(0, UiUtil.dp(this, 8), 0, 0);
        box.addView(b);

        parent.addView(box, vlp(14));
    }

    @Override
    protected void onResume() {
        super.onResume();
        UiUtil.applyImmersive(this);
    }
}
