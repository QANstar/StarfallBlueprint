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
        new Chapter("guide", "起步备料", "",
                "先搭一条自动合成线，用它批量制作铜导线。\n\n设备：铁锭 ×4、铜锭 ×4、红石粉 ×2、纸 ×2、玻璃 ×1、熔炉 ×1、工作台 ×1。另留一个工作台用于合成。\n\n试运行：铜锭、纸、煤或木炭各一份。"),
        new Chapter("guide", "基础控制板", "control_board",
                "基础控制板用于制作自动合成台。无序配方不限制位置，每件材料单独占一格。"),
        new Chapter("guide", "燃料发电", "catalogue_en-g01",
                "放下余烬供能机组，在一侧留出两个空位给导线和自动合成台。接好线后再加燃料。"),
        new Chapter("guide", "基础铜导线", "catalogue_en-c01",
                "紧贴机组放一段导线，再留一段作为自动合成的样品。余下的可用来延长线路。"),
        new Chapter("guide", "自动合成台", "catalogue_pc-m17",
                "把自动合成台放在导线另一端，确保导线同时接触机组和合成台。"),
        new Chapter("guide", "第一次自动合成", "",
                "给机组加煤或木炭。打开自动合成台，在样品槽放一段基础铜导线，确认预览显示 4 段导线。\n\n原料区放入一个铜锭和一张纸。通电约 2 秒后取出 4 段新导线，样品不会消耗。"),
        new Chapter("guide", "分两层找矿", "",
                "按 F3 查看高度，用铁镐或更好的镐采矿。精准采集会保留矿石方块。\n\nY = −16 附近：赤钛、灰硼和黑钨最集中，生成范围为主世界 Y = −64 至 32。\n\nY = −54 附近：挖水平矿道收集陨相和红石。陨相在 Y = 16 以下生成，越深越常见。"),
        new Chapter("guide", "选择发展方向", "",
                "继续建厂，可查看“工业制造”和“能源物流”。选择“按阵营”可查看以下路线，顺序不限。\n\n贝斯特：驾驶机甲采矿、施工或战斗。\n岭川：冶炼层相合金，组装黑狗战甲。\n海珈：搭建输能网络，发射卫星或驾驶飞行器。"),
        new Chapter("industry", "并列自动熔炉", "catalogue_sv-m01",
                "可用燃料或铜导线供能。放入普通熔炉可烧炼的原料，初始可同时烧炼 4 件，供能充足时每批耗时 10 秒。"),
        new Chapter("industry", "制作整备台", "preparation_bench",
                "把灰硼原矿放进原料格，燃料格放煤或木炭。灰硼不用加水，等 10 秒即可取出 10 份硼酸盐精料。取走尾砂，给下一批留空位。\n\n急用时也可以用普通熔炉，每块灰硼原矿能烧出 2 份精料。"),
        new Chapter("industry", "提取陨相晶料", "",
                "手持水桶右键整备台，再放入陨相原矿。燃料格放煤或木炭，上一批的余能可以继续用。\n\n等 10 秒，取出通用稳相晶料和湿尾砂。原矿品位为 6%、12%、24% 时，每批分别得到 5、10、20 份晶料。\n\n停机时检查剩余水量、燃料和输出槽。每批需要 250 mB 水和 40 kXH 能量，一桶水够用 4 批，一块煤够用 8 批。"),
        new Chapter("industry", "普通绝缘基材", "insulation",
                "用于制作断路保护器和普通密封盒。需要铜／硼隔离基底时，请改用铜板加工。"),
        new Chapter("industry", "其他矿物的处理", "",
                "赤钛原矿用熔炉可得 2 份钛质陶粉。用整备台加 250 mB 水处理，可得 10 份。\n\n黑钨矿放入熔炉或高炉，烧成钨锭。\n\n找陨相时，手持近距寻矿指示片右键扫描周围 8 格。它提示附近是否有矿，换个位置等 2 秒再试。"),
        new Chapter("utilities", "储水和集雨", "water_tank",
                "常压罐最多储存 4 桶水。\n\n把罐做成集雨器，放在整备台正上方，顶部不要遮挡。下雨时每秒能收集 100 mB 水，自动补给下方的整备台。"),
        new Chapter("industry", "整备台自动进出料", "",
                "任意一面都能用漏斗或管道送入原矿、燃料，取出晶料和尾砂。水可以另接水管。\n\n拆下整备台搬家时，库存、水和加工进度都会保留。"),
        new Chapter("industry", "管道调向与分流", "",
                "空手右键普通管道，轮换整网的输入端。金色箭头指向出口，普通管优先直行，拐弯时只走一路。物品抽取器从背面取货。\n\n潜行右键过滤分流器或流体阀，切换白色直通、绿色分流、橙色汇流。分流从背面进，汇流向正面出。右键分流器可设置过滤条件。"),
        new Chapter("industry", "炼出第一批钢", "alloy_furnace",
                "1. 上方两个原料格分别放 3 个铁锭和 1 份煤或木炭。接电即可运行，没电时可在下方燃料格另放燃料。\n\n2. 等 10 秒取出 3 个钢坯，再放进普通熔炉烧成普通钢。"),
        new Chapter("industry", "板材和基础机架", "",
                "两个铁锭竖着放，得到两块铁板。三个铁锭横着放，得到三组铁制固定件。铜板须由电动辊压机（或机械动力辊压机）压制铜锭制成，铁板与铜板可与机械动力对应金属板通用。\n\n做基础机架需要 4 个铁锭、2 个铜锭、2 块圆石和 1 组铁制固定件。每格放一件，位置不限。"),
        new Chapter("utilities", "机组燃料与输出", "",
                "余烬机组接受熔炉燃料。每刻输出（XH）：木材 200，煤或木炭 500，烈焰棒 1000，煤炭块 1500，岩浆桶 2000。\n\n总电量按熔炉燃烧刻数 × 200 XH 计算。一块煤有 320 kXH，一桶岩浆有 4000 kXH。记得取走空桶，成品槽满了就不能烧下一桶。"),
        new Chapter("utilities", "风、水和太阳能", "",
                "鸣风机上方要露天。每刻发电 320 XH，Y≥96 时提高到 640 XH。\n\n流相水轮要紧贴流动水，单台每刻发电 500 XH。同一股水能同时带动多台水轮。\n\n辉光板露天晴昼发电 1200 XH/t，雨昼 600，夜间停机。"),
        new Chapter("utilities", "岩浆和地热发电", "",
                "在工作台把流相水轮升级为熔流发电机。紧贴有源头的流动岩浆，每台每刻发电 4000 XH，同源可叠加。只挨着岩浆源不发电。\n\n地热机正好相反：把热源放在机器正下方。每刻发电量分别是：点燃的篝火 120 XH、灵魂篝火 180 XH、岩浆块 320 XH、岩浆源 640 XH。流动的岩浆无效。"),
        new Chapter("industry", "电动辊压机", "",
                "任意面均可送入铁锭或铜锭、接电和收取板材。机器会根据来料自动选择配方。\n\n每 2 秒压出一块板，消耗 1000 XH。需要暂停时，给机器一个红石信号。"),
        new Chapter("industry", "自动合成台换配方与进出料", "",
                "样品槽决定产物，右侧箭头可切换同一产物的不同配方。原料放入库存即可，不需要按九宫格摆放。\n\n每批耗时 2 秒，消耗 4000 XH。各面均可进出料，使用桶装原料时要给空桶预留位置。"),
        new Chapter("industry", "破碎机产物", "",
                "建材：圆石破碎一次变成沙砾，再破碎一次变成沙子。砂岩和红砂岩各能得到 4 份对应的沙子。\n\n其他材料：一根骨头出 6 份骨粉，一根烈焰棒出 3 份烈焰粉，一个萤石块出 4 份萤石粉。\n\n机器占地 2×2，每批消耗 2000 XH，用时 2 秒。"),
        new Chapter("industry", "批量做混凝土", "",
                "让自动合成台用 4 份沙子、4 份沙砾和 1 份染料制作 8 份混凝土粉末。\n\n在自动合成台下放一个朝下的漏斗，接到整备台顶部。整备台每次用 1 桶水和 8 份同色粉末，做出 8 块混凝土。\n\n从整备台底部接漏斗和成品箱。机器停了，先检查粉末颜色是否一致，再查水和电。"),
        new Chapter("industry", "地脉共振仪", "",
                "想生产圆石、粗铜或粗铁，就在机器下面铺满 2×2 的同种共振基底，正面留出两格空间。每 10 秒出料一次。\n\n8 块石头围住 1 份红石粉，可做 4 块基底。铜铁用石头垫四角，上下放同种矿石，左右放铜锭，中心放陨相原矿，每次做 2 块。基底可反复使用。\n\n停机后装入广谱共振组件，还能生产钻石等原版矿物。要生产陨相、赤钛或灰硼，请改用相核凝矿阵。"),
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
        new Chapter("utilities", "用晶料换铁", "supply_terminal",
                "手持合格的 Q0 通用稳相晶料右键供应终端，每份可换 1 个铁锭。\n\n每天最多交易 4 次，所有终端共用这个额度。空手右键查看剩余次数。"),
        new Chapter("utilities", "搭建生辉燃机", "",
                "在燃机正上方连续搭 1～6 层，每层 3×3。中心放高炉，四角放铁块，四边中点放铜块（涂蜡防氧化）。\n\n第一层额定 8000 XH/刻，每加一层翻倍，最高 256000。断层以上不计。\n\n给底部燃机分别接生辉液和水。每刻各用 4～128 mB，每对 1 mB 发电 2000 XH。满载需多路管道和工业母线。"),
        new Chapter("utilities", "重核聚变堆供料", "",
                "把石头、圆石等石材和水送进控制台。可手持石材或水桶右键，也可接物品管和流体管。两个能源输出口只负责送电。\n\n空手右键点火，预热 3 秒后每刻最多发电 1,048,576 XH。满载每秒用 1 块石材，每刻用 64 mB 水。断供暂停，补齐自动恢复。潜行空手右键停机。")
    );

    public FieldManualItem(Properties p) {
        super(p.stacksTo(1).component(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough("星落蓝图 · 制作说明书"), "星落蓝图", 0,
                CHAPTERS.stream().map(Chapter::page).toList(), true)));
    }
}
