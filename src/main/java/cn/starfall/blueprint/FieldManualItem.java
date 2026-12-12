package cn.starfall.blueprint;

import java.util.List;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.WrittenBookItem;
import net.minecraft.world.item.component.WrittenBookContent;

public final class FieldManualItem extends WrittenBookItem {
    @Override public net.minecraft.world.InteractionResultHolder<net.minecraft.world.item.ItemStack> use(
            net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player,
            net.minecraft.world.InteractionHand hand) {
        if (!level.isClientSide) Progression.open(player);
        return net.minecraft.world.InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide);
    }
    public record Chapter(String type, String title, String recipe, String body) {
        private Filterable<Component> page() {
            return Filterable.passThrough(Component.literal("§l" + title + "§r\n\n" + body));
        }
    }

    public static final List<Chapter> CHAPTERS = List.of(
        new Chapter("guide", "第一台整备台", "preparation_bench",
                "准备 3 个铁锭、1 个铜锭和 4 块圆石。在工作台上摆好材料，最下面一排的中间留空。\n\n先试试灰硼原矿：放入原矿和煤或木炭，不用加水。等 10 秒，就能取出 10 份硼盐。"),
        new Chapter("guide", "去哪里找矿", "",
                "带上铁镐。灰硼矿分布在主世界 Y=-32 到 80，陨相矿在 Y=-64 到 32。想一次找齐两种，可以先在 Y=0 附近探索。\n\n想找陨相矿，用铜锭、红石、玻璃和硼盐制作近距寻矿指示片。右键探测周围 8 格，等 2 秒再换个位置试。它只提示附近有没有矿。"),
        new Chapter("guide", "原矿该怎么处理", "",
                "急用钛粉或硼盐时，把赤钛或灰硼原矿放进普通熔炉，每块能烧出 2 份。\n\n想多拿些材料，就用整备台。每块赤钛原矿能得到 10 份钛粉，需要四分之一桶水。灰硼原矿能得到 10 份硼盐，不用水。"),
        new Chapter("industry", "提取陨相晶料", "",
                "拿水桶右键整备台，再放入陨相原矿和煤。每批需要 10 秒，消耗 250 mB 水和 40 kXH 能量。一桶水够用 4 批，一块煤够用 8 批。\n\n看原矿提示里的品位：6% 出 5 份晶料，12% 出 10 份，24% 出 20 份。别忘了取走尾砂。\n\n想省煤？用晶料和铜锭合成省能接头，拿着它右键整备台，每批能耗降到 36 kXH。"),
        new Chapter("utilities", "储水和集雨", "water_tank",
                "用玻璃和铁锭做一个常压罐，最多能装 4 桶水。\n\n把罐做成集雨器，放在整备台正上方，顶部不要遮挡。下雨时每秒能收集 100 mB 水，自动补给下方的整备台。"),
        new Chapter("industry", "整备台自动进出料", "",
                "顶部：用漏斗送入原矿。\n\n侧面：用漏斗补充煤或木炭。水可以另接水管。\n\n底部：用漏斗把晶料和尾砂送进箱子。\n\n如果机器停了，先检查水和燃料，再看看尾砂槽是否已满。拆下整备台搬家时，库存、水和加工进度都会保留。"),
        new Chapter("industry", "炼出第一批钢", "alloy_furnace",
                "先做合金混料炉。中间放普通熔炉，旁边和下面用圆石。\n\n1. 上方两个原料格分别放 3 个铁锭和 1 份煤或木炭。下方燃料格还要另外放燃料。\n\n2. 等 10 秒取出 3 个钢坯，再放进普通熔炉烧成普通钢。"),
        new Chapter("industry", "板材和基础机架", "",
                "两个铁锭竖着放，得到两块铁板。三个铁锭横着放，得到三组铁制固定件。一个铜锭可以做一块铜板。\n\n做基础机架需要 4 个铁锭、2 个铜锭、2 块圆石和 1 组铁制固定件。每格放一件，位置不限。"),
        new Chapter("industry", "制作控制板", "",
                "先用纸和硼盐做出 2 份绝缘基材。\n\n留出一份绝缘基材，配上铜、红石、玻璃和 Q0 晶料，制作控制板。另一份可以搭配铁、铜和红石，做成断路保护器。\n\n控制板可以用来做自动合成台、抽取器等设备。"),
        new Chapter("utilities", "用燃料发电", "",
                "余烬机组能用普通熔炉接受的燃料。一块煤或木炭能提供 320 kXH，机组最多每刻输出 500 XH。\n\n用岩浆桶时，每桶能提供 4000 kXH。记得从底部取走空桶，否则成品槽满了，机组就不会继续烧下一桶。"),
        new Chapter("utilities", "岩浆和地热发电", "",
                "熔流发电机要贴着流动的岩浆。只挨着岩浆源不会发电，同一源头的机组共享每刻 200 XH 的输出。\n\n地热机正好相反：把热源放在机器正下方。每刻发电量分别是：点燃的篝火 40 XH、灵魂篝火 60 XH、岩浆块 80 XH、岩浆源 160 XH。流动的岩浆无效。"),
        new Chapter("industry", "电动辊压机", "",
                "从顶部送入铁锭或铜锭，侧面接电，底部收板材。机器会根据来料自动选择配方。\n\n每 2 秒压出一块板，消耗 1000 XH。需要暂停时，给机器一个红石信号。"),
        new Chapter("industry", "自动合成台", "",
                "1. 把想制作的成品放进右上角的样品槽。样品不会消耗。\n\n2. 看右侧预览。一个物品有多种做法时，用箭头切换。\n\n3. 把材料放进原料库存，不用照着九宫格摆。接通电源后，每批用时 2 秒，消耗 4000 XH。\n\n顶部和侧面都能进料，底部出货。配方用到桶时，记得给空桶留位置。"),
        new Chapter("industry", "破碎机能做什么", "",
                "建材：圆石破碎一次变成沙砾，再破碎一次变成沙子。砂岩和红砂岩各能得到 4 份对应的沙子。\n\n其他材料：一根骨头出 6 份骨粉，一根烈焰棒出 3 份烈焰粉，一个萤石块出 4 份萤石粉。\n\n机器占地 2×2，每批消耗 2000 XH，用时 2 秒。"),
        new Chapter("industry", "批量做混凝土", "",
                "让自动合成台用 4 份沙子、4 份沙砾和 1 份染料制作 8 份混凝土粉末。\n\n在自动合成台下放一个朝下的漏斗，接到整备台顶部。整备台每次用 1 桶水和 8 份同色粉末，做出 8 块混凝土。\n\n从整备台底部接漏斗和成品箱。机器停了，先检查粉末颜色是否一致，再查水和电。"),
        new Chapter("industry", "地脉共振仪", "",
                "想生产圆石、粗铜或粗铁，就在机器下面铺满 2×2 的同种共振基底，正面留出两格空间。每 10 秒从背面出料一次。\n\n制作基底时，把陨相原矿放在工作台中央，周围放 8 块对应的来源方块。基底能反复使用。\n\n停机后装入广谱共振组件，还能生产钻石等原版矿物。要生产陨相、赤钛或灰硼，请改用相核凝矿阵。"),
        new Chapter("industry", "相核凝矿阵", "",
                "先做凝矿框架，再用目标原矿制作对应的凝矿基座。把 4 块同种基座铺成 2×2 的正方形，在上方放置凝矿阵。机器本身高两格。\n\n接通水和电。每 20 秒消耗半桶水和 80000 XH，产出 1 份原矿，基座不会消耗。产出的陨相原矿品位为 12%，还要送去整备。"),
        new Chapter("industry", "植物培养机", "",
                "先试着种小麦。前三格依次放泥土、小麦种子和水桶，再接上电源。泥土和种子会留在机器里。\n\n每批用时 20 秒，消耗 250 mB 水和 8000 XH。一桶水够用 4 批。可以接水管持续供水，从底部取走作物和空桶。"),
        new Chapter("industry", "给植物选对环境", "",
                "泥土或草方块：作物、树苗和甘蔗。树苗产出对应的原木。\n\n沙子：仙人掌、甘蔗、海带和海泡菜。水生植物要持续供水。\n\n丛林木放可可豆，灵魂沙放下界疣，末地石放紫颂花。绯红菌和诡异菌需要各自对应的菌岩。\n\n换样本前，先等当前这批加工完成。"),
        new Chapter("utilities", "用蓝图施工", "",
                "用纸和蓝色染料做一张设计图，放入施工器。点击“扫描目录”，选中想建的蓝图。\n\n把建材放入材料箱或相邻的箱子。施工从机器前方第 2 格开始，确认前方有足够空间再开工。\n\n想暂停就给施工器红石信号。设计图可以重复使用。"),
        new Chapter("utilities", "测绘与分享", "",
                "用木棍、铁锭和蓝色染料制作测绘笔，背包里放一张空白设计图。右键选取建筑的两个对角，选错了就潜行右键重选。\n\n在施工器里导出 .sfbp.json 文件。收到文件的人把它放进 blueprints 文件夹，就能导入。蓝图只记录结构和工艺设置，不会复制库存、水或电。"),
        new Chapter("gear", "提高工具耐久", "",
                "先给镐装上耐磨镶片，耐久上限提高 10%。有了晶料后，把晶料放在铁锭上方，做成工具加固扣，换上后提高到 20%。两种加成不叠加。\n\n想加固盾牌，把晶料放在铁锭左边，做成盾面衬片。它能提高 20% 的耐久上限，但不会修复已有损耗。"),
        new Chapter("gear", "修理和升级装备", "",
                "用铁砧时，把要保留加固效果的装备放在左边。右边装备的加固效果不会转移。\n\n在工作台合并两件同类装备会保留加固，但会清除名称和普通附魔。用砂轮时，名称取自上方的装备。\n\n加固过的钻石镐也能升级成下界合金镐。名称、附魔、加固等级和已损耗的比例都会保留。"),
        new Chapter("gear", "复合强化", "",
                "先把镐的耐久加成提高到 20%，再搭配耐磨镶片、硼玻璃和烈焰粉进行复合强化。\n\n强化后，耐久上限比原来高 30%。相同等级的强化只能装一次。"),
        new Chapter("guide", "用晶料换铁", "supply_terminal",
                "拿着合格的 Q0 晶料右键工务交付终端，每份可换 1 个铁锭。\n\n每天最多交易 4 次，所有终端共用这个额度。空手右键可以查看今天还剩几次。")
    );

    public FieldManualItem(Properties p) {
        super(p.stacksTo(1).component(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough("星落蓝图 · 营地手册"), "游子独立团 · 工务组", 0,
                CHAPTERS.stream().map(Chapter::page).toList(), true)));
    }
}
