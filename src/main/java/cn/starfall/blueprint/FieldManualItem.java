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
        new Chapter("guide", "01  起步备料", "",
                "用原版材料搭一条自动合成线。先准备铁镐，挖铁、铜和红石。把沙子烧成玻璃，用甘蔗做纸。\n\n设备共需 4 个铁锭、4 个铜锭、2 份红石粉、2 张纸、1 块玻璃、1 个熔炉和 1 个工作台。另留一个工作台用来合成。\n\n试生产再备 1 个铜锭、1 张纸和 1 块煤或木炭。"),
        new Chapter("guide", "02  基础控制板", "control_board",
                "把铜锭、红石粉、玻璃和纸各放一格，取出基础控制板。它负责控制自动合成台。\n\n这一步和接下来的三张工作台配方都可以随意摆放。相同材料要分开放，每格一件。"),
        new Chapter("guide", "03  燃料发电", "catalogue_en-g01",
                "用 1 个熔炉、2 个铁锭、1 个铜锭和 1 份红石粉做余烬供能机组。\n\n把机组放在地上，在旁边留出两个空位。先别放燃料，等接好导线再启动。"),
        new Chapter("guide", "04  基础铜导线", "catalogue_en-c01",
                "用 1 个铜锭和 1 张纸做出 4 段基础铜导线。\n\n紧贴机组放 1 段。再留 1 段作试生产的样品，其余用来延长线路。"),
        new Chapter("guide", "05  自动合成台", "catalogue_pc-m17",
                "用 2 个铁锭、1 个铜锭、1 块基础控制板和 1 个工作台做自动合成台。\n\n把它放到导线另一端。三格排成一行，依次是余烬供能机组、基础铜导线、自动合成台。"),
        new Chapter("guide", "06  第一次自动合成", "",
                "在机组里放 1 块煤或木炭。打开自动合成台，把 1 段导线放进样品槽，确认预览为 4 段基础铜导线。\n\n原料区放 1 个铜锭和 1 张纸。供电后约 2 秒即可取出 4 段新导线，样品保留。\n\n想自动烧矿，可看“并列自动熔炉”。点“下一页”继续了解找矿与制造首台机甲。"),
        new Chapter("guide", "07  分两层找矿", "",
                "按 F3 查看 Y 坐标。用铁镐或更好的镐采矿，带有精准采集的镐会保留矿石方块。\n\n先到 Y=-16 附近找灰硼矿。赤钛、灰硼和黑钨在主世界 Y=-64 至 32 生成，和普通金矿一样在这一层最集中。\n\n再到 Y=-54 附近挖水平矿道，收集陨相和红石。陨相在 Y=16 以下，越深越常见，略少于钻石。许多矿脉埋在岩石里，记得避开熔岩。"),
        new Chapter("guide", "08  首台机甲与充能", "catalogue_best-m01",
                "先在工作台做贝斯特工务装配台。挖到陨相原矿后留一块，不用提纯。打开装配台的“机体装配”，选择涓流工程机。\n\n机体另需 12 个铁块、6 个铜块、8 块基础控制板、4 个活塞和 2 个红石块。材料放背包即可确认制造；出厂自带 20% 初始电量（4M XH）和 1 台钻切工程臂。\n\n补能方式有三种：手持收纳机甲潜行按住右键瞄准发电机／储能块；直接把机甲放进发电机或备用电源的充能槽挂机充；或用铁锭、铜锭、铁块与控制板造机甲整备平台（从正下方中心格接线），停上即可自动充能。\n\n右键地面部署后直接上机，按 E 或 I 打开机甲终端（下机后潜行空手右键也可打开）。"),
        new Chapter("industry", "并列自动熔炉", "catalogue_sv-m01",
                "和自动合成台的做法相似，把工作台换成熔炉。可直接烧燃料，也可以接入铜导线。\n\n放入普通熔炉可烧炼的原料。两路可同时工作，每路每 20 秒完成一次烧炼。"),
        new Chapter("industry", "制作整备台", "preparation_bench",
                "在工作台上按图摆放，最下面一排中间留空。放好整备台，右键打开。\n\n把灰硼原矿放进原料格，燃料格放煤或木炭。灰硼不用加水，等 10 秒即可取出 10 份硼酸盐精料。取走尾砂，给下一批留空位。\n\n急用时也可以用普通熔炉，每块灰硼原矿能烧出 2 份精料。"),
        new Chapter("industry", "提取陨相晶料", "",
                "手持水桶右键整备台，再放入陨相原矿。燃料格放煤或木炭，上一批的余能可以继续用。\n\n等 10 秒，取出通用稳相晶料和湿尾砂。原矿品位为 6%、12%、24% 时，每批分别得到 5、10、20 份晶料。\n\n停机时检查剩余水量、燃料和输出槽。每批需要 250 mB 水和 40 kXH 能量，一桶水够用 4 批，一块煤够用 8 批。"),
        new Chapter("industry", "制作绝缘基材", "insulation",
                "在工作台上放入 1 张纸和 1 份硼酸盐精料，位置不限。取出 2 份普通绝缘基材。\n\n可用于制作断路保护器和普通密封盒。用铜板做出来的铜／硼隔离基底是另一种材料。"),
        new Chapter("industry", "其他矿物的处理", "",
                "赤钛原矿用熔炉可得 2 份钛质陶粉。用整备台加 250 mB 水处理，可得 10 份。\n\n黑钨矿放入熔炉或高炉，烧成钨锭。\n\n找陨相时，手持近距寻矿指示片右键扫描周围 8 格。它提示附近是否有矿，换个位置等 2 秒再试。"),
        new Chapter("utilities", "储水和集雨", "water_tank",
                "用玻璃和铁锭做一个常压罐，最多能装 4 桶水。\n\n把罐做成集雨器，放在整备台正上方，顶部不要遮挡。下雨时每秒能收集 100 mB 水，自动补给下方的整备台。"),
        new Chapter("industry", "整备台自动进出料", "",
                "顶部：用漏斗送入原矿。\n\n侧面：用漏斗补充煤或木炭。水可以另接水管。\n\n底部：用漏斗把晶料和尾砂送进箱子。\n\n如果机器停了，先检查水和燃料，再看看尾砂槽是否已满。拆下整备台搬家时，库存、水和加工进度都会保留。"),
        new Chapter("industry", "炼出第一批钢", "alloy_furnace",
                "先做合金混料炉。中间放普通熔炉，旁边和下面用圆石。\n\n1. 上方两个原料格分别放 3 个铁锭和 1 份煤或木炭。下方燃料格还要另外放燃料。\n\n2. 等 10 秒取出 3 个钢坯，再放进普通熔炉烧成普通钢。"),
        new Chapter("industry", "板材和基础机架", "",
                "两个铁锭竖着放，得到两块铁板。三个铁锭横着放，得到三组铁制固定件。一个铜锭可以做一块铜板。\n\n做基础机架需要 4 个铁锭、2 个铜锭、2 块圆石和 1 组铁制固定件。每格放一件，位置不限。"),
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
                "想生产圆石、粗铜或粗铁，就在机器下面铺满 2×2 的同种共振基底，正面留出两格空间。每 10 秒从背面出料一次。\n\n8 块石头围住 1 份红石粉，可做 4 块基底。铜铁用石头垫四角，上下放同种矿石，左右放铜锭，中心放陨相原矿，每次做 2 块。基底可反复使用。\n\n停机后装入广谱共振组件，还能生产钻石等原版矿物。要生产陨相、赤钛或灰硼，请改用相核凝矿阵。"),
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
                "手持合格的 Q0 通用稳相晶料右键供应终端，每份可换 1 个铁锭。\n\n每天最多交易 4 次，所有终端共用这个额度。空手右键查看剩余次数。")
    );

    public FieldManualItem(Properties p) {
        super(p.stacksTo(1).component(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
                Filterable.passThrough("星落蓝图 · 制作说明书"), "星落蓝图", 0,
                CHAPTERS.stream().map(Chapter::page).toList(), true)));
    }
}
