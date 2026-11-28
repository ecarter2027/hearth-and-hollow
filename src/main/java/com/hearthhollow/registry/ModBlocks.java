package com.hearthhollow.registry;

import com.hearthhollow.HearthHollow;
import com.hearthhollow.block.ChimneyBlock;
import com.hearthhollow.block.CupboardBlock;
import com.hearthhollow.block.FacingShapedBlock;
import com.hearthhollow.block.FireflyJarBlock;
import com.hearthhollow.block.HangingBlock;
import com.hearthhollow.block.HearthBlock;
import com.hearthhollow.block.HobbitDoorBlock;
import com.hearthhollow.block.HobbitDoorShape;
import com.hearthhollow.block.SconceBlock;
import com.hearthhollow.block.SeatBlock;
import com.hearthhollow.block.ShapeUtil;
import com.hearthhollow.block.BookshelfBlock;
import com.hearthhollow.block.CandelabraBlock;
import com.hearthhollow.block.SofaBlock;
import com.hearthhollow.block.StewPotBlock;
import com.hearthhollow.block.StoveBlock;
import com.hearthhollow.block.TimberFrameBlock;
import com.hearthhollow.block.WallMountedBlock;
import com.hearthhollow.block.FoodBlock;
import com.hearthhollow.block.TabletopBlock;
import com.hearthhollow.block.ChandelierBlock;
import com.hearthhollow.block.ConnectedWindowBlock;
import com.hearthhollow.block.Candles;
import com.hearthhollow.block.DrinkBlock;
import com.hearthhollow.block.KegBlock;
import com.hearthhollow.block.WritingDeskBlock;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.block.GlassBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Every block, in creative-tab order. Shapes are in pixels, facing north (front towards -z), and match the models
 * written by tools/gen_models.py.
 */
public final class ModBlocks {
    private ModBlocks() {}

    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, HearthHollow.MOD_ID);
    /** Blocks whose item ModItems registers as a plain BlockItem (doors get DoubleHighBlockItem). */
    public static final List<RegistryObject<Block>> SIMPLE_ITEMS = new ArrayList<>();
    public static final List<RegistryObject<Block>> DOORS = new ArrayList<>();

    // ---- shapes ----
    private static final VoxelShape TABLE = ShapeUtil.boxes(
            new double[]{0, 13, 0, 16, 16, 16},
            new double[]{1, 0, 1, 3, 13, 3}, new double[]{13, 0, 1, 15, 13, 3},
            new double[]{1, 0, 13, 3, 13, 15}, new double[]{13, 0, 13, 15, 13, 15});
    private static final VoxelShape CHAIR = ShapeUtil.boxes(new double[]{1, 0, 1, 15, 12, 15}, new double[]{1, 12, 12.5, 15, 24, 15});
    private static final VoxelShape ROCKING_CHAIR = ShapeUtil.boxes(new double[]{1.5, 0, 0, 14.5, 11, 16}, new double[]{1.5, 11, 12.5, 14.5, 24, 14.5});
    private static final VoxelShape STOOL = ShapeUtil.boxes(new double[]{3, 0, 3, 13, 11, 13});
    private static final VoxelShape BENCH = ShapeUtil.boxes(new double[]{0, 0, 3, 16, 9, 13});
    private static final VoxelShape ARMCHAIR = ShapeUtil.boxes(new double[]{0, 0, 0, 16, 10.5, 16},
            new double[]{0, 10.5, 12.5, 16, 24, 16}, new double[]{0, 10.5, 0, 2.5, 16, 12.5}, new double[]{13.5, 10.5, 0, 16, 16, 12.5});
    private static final VoxelShape SOFA = ShapeUtil.boxes(new double[]{0, 0, 1, 16, 10.5, 16}, new double[]{0, 10.5, 12.5, 16, 22, 16});
    private static final VoxelShape FOOTSTOOL = ShapeUtil.boxes(new double[]{2, 0, 2, 14, 8, 14});
    private static final VoxelShape ROUND_TABLE = ShapeUtil.boxes(new double[]{0, 13, 0, 16, 16, 16},
            new double[]{6, 0, 6, 10, 13, 10}, new double[]{2, 0, 2, 14, 2, 14});
    private static final VoxelShape COFFEE_TABLE = ShapeUtil.boxes(new double[]{0, 0, 1, 16, 9, 15});
    private static final VoxelShape DESK = ShapeUtil.boxes(new double[]{0, 13, 0, 16, 16, 16}, new double[]{9, 0, 1, 15, 13, 15},
            new double[]{1, 0, 1, 3, 13, 15});
    private static final VoxelShape NIGHTSTAND = ShapeUtil.boxes(new double[]{0.5, 0, 0.5, 15.5, 15, 15.5});
    private static final VoxelShape WALL_SHELF = ShapeUtil.boxes(new double[]{0, 4, 9, 16, 14, 16});
    private static final VoxelShape STOVE = ShapeUtil.boxes(new double[]{2, 0, 2, 14, 13, 14}, new double[]{6.5, 13, 6.5, 9.5, 16, 9.5});
    private static final VoxelShape STEW_POT_BOX = ShapeUtil.boxes(new double[]{2, 0, 2, 14, 10, 14});
    private static final VoxelShape KEG_BOX = ShapeUtil.boxes(new double[]{1, 0, 0, 15, 14, 16});
    private static final VoxelShape TANKARDS_BOX = ShapeUtil.boxes(new double[]{3, 0, 4, 13, 5.5, 12});
    private static final VoxelShape PIE = ShapeUtil.boxes(new double[]{3, 0, 3, 13, 3, 13});
    private static final VoxelShape CANDELABRA_BOX = ShapeUtil.boxes(new double[]{2.5, 0, 6.5, 13.5, 15, 9.5});
    private static final VoxelShape POT_PLANT = ShapeUtil.boxes(new double[]{3.5, 0, 3.5, 12.5, 14, 12.5});
    private static final VoxelShape HANGING_POTS_BOX = ShapeUtil.boxes(new double[]{1, 3, 6, 15, 16, 10});
    private static final VoxelShape HEARTH = ShapeUtil.boxes(new double[]{0, 0, 0, 16, 2, 16}, new double[]{0, 2, 12, 16, 16, 16},
            new double[]{0, 2, 0, 3, 16, 12}, new double[]{13, 2, 0, 16, 16, 12}, new double[]{3, 12, 0, 13, 16, 12});
    private static final VoxelShape SCONCE = ShapeUtil.boxes(new double[]{6, 4, 9, 10, 12, 16});
    private static final VoxelShape JAR = ShapeUtil.boxes(new double[]{4.5, 0, 4.5, 11.5, 10, 11.5});
    private static final VoxelShape CHANDELIER_BOX = ShapeUtil.boxes(new double[]{2, 4, 2, 14, 16, 14});
    private static final VoxelShape CART = ShapeUtil.boxes(new double[]{1, 0, 2, 15, 10, 14});
    private static final VoxelShape HERBS = ShapeUtil.boxes(new double[]{4, 2, 4, 12, 16, 12});
    private static final VoxelShape CHEESE = ShapeUtil.boxes(new double[]{2, 0, 2, 14, 5, 14});
    private static final VoxelShape BASKET = ShapeUtil.boxes(new double[]{3, 0, 4, 13, 6, 12});
    private static final VoxelShape TEAPOT_BOX = ShapeUtil.boxes(new double[]{5, 0, 3, 11, 7, 13});
    private static final VoxelShape PLANTER = ShapeUtil.boxes(new double[]{0, 0, 9, 16, 6, 16});
    private static final VoxelShape FULL = ShapeUtil.boxes(new double[]{0, 0, 0, 16, 16, 16});
    private static final VoxelShape PATH = ShapeUtil.boxes(new double[]{0, 0, 0, 16, 15, 16});

    // ---- hobbit doors (3x3) ----
    public static final RegistryObject<Block> GREEN_HOBBIT_DOOR = hobbitDoor("green_hobbit_door", HobbitDoorShape.ROUND, MapColor.COLOR_GREEN);
    public static final RegistryObject<Block> RED_HOBBIT_DOOR = hobbitDoor("red_hobbit_door", HobbitDoorShape.ROUND, MapColor.COLOR_RED);
    public static final RegistryObject<Block> BLUE_HOBBIT_DOOR = hobbitDoor("blue_hobbit_door", HobbitDoorShape.ROUND, MapColor.COLOR_BLUE);
    public static final RegistryObject<Block> YELLOW_HOBBIT_DOOR = hobbitDoor("yellow_hobbit_door", HobbitDoorShape.ROUND, MapColor.COLOR_YELLOW);
    public static final RegistryObject<Block> OAK_HOBBIT_DOOR = hobbitDoor("oak_hobbit_door", HobbitDoorShape.ROUND, MapColor.WOOD);
    public static final RegistryObject<Block> SPRUCE_OCTAGONAL_DOOR = hobbitDoor("spruce_octagonal_door", HobbitDoorShape.OCTAGON, MapColor.PODZOL);
    public static final RegistryObject<Block> DARK_OAK_OCTAGONAL_DOOR = hobbitDoor("dark_oak_octagonal_door", HobbitDoorShape.OCTAGON, MapColor.COLOR_BROWN);
    public static final RegistryObject<Block> GREEN_OCTAGONAL_DOOR = hobbitDoor("green_octagonal_door", HobbitDoorShape.OCTAGON, MapColor.COLOR_GREEN);

    // ---- cottage doors ----
    public static final RegistryObject<Block> COTTAGE_DOOR = door("cottage_door", MapColor.WOOD);
    public static final RegistryObject<Block> RUSTIC_DOOR = door("rustic_door", MapColor.PODZOL);
    public static final RegistryObject<Block> STUDDED_DOOR = door("studded_door", MapColor.COLOR_BROWN);
    public static final RegistryObject<Block> COTTAGE_SHUTTER = simple("cottage_shutter",
            () -> new TrapDoorBlock(wood(MapColor.COLOR_GREEN).noOcclusion(), BlockSetType.OAK));

    // ---- windows ----
    public static final RegistryObject<Block> ROUND_WINDOW = simple("round_window",
            () -> new ConnectedWindowBlock(wood(MapColor.WOOD).strength(1.5F).noOcclusion().isViewBlocking((s, l, p) -> false), FULL));
    public static final RegistryObject<Block> OCTAGONAL_WINDOW = simple("octagonal_window",
            () -> new ConnectedWindowBlock(wood(MapColor.PODZOL).strength(1.5F).noOcclusion().isViewBlocking((s, l, p) -> false), FULL));
    public static final RegistryObject<Block> LEADED_GLASS = simple("leaded_glass", () -> new GlassBlock(glass()) {});
    public static final RegistryObject<Block> LEADED_GLASS_PANE = simple("leaded_glass_pane", () -> new IronBarsBlock(glass()) {});

    // ---- building ----
    public static final RegistryObject<Block> THATCH = simple("thatch", () -> new Block(thatch()));
    public static final RegistryObject<Block> THATCH_STAIRS = stairs("thatch_stairs", THATCH, ModBlocks::thatch);
    public static final RegistryObject<Block> THATCH_SLAB = simple("thatch_slab", () -> new SlabBlock(thatch()));

    public static final RegistryObject<Block> WATTLE_AND_DAUB = simple("wattle_and_daub", () -> new Block(plaster()));
    public static final RegistryObject<Block> TIMBER_FRAME = simple("timber_frame", () -> new TimberFrameBlock(plaster()));
    public static final RegistryObject<Block> TIMBER_FRAME_CROSS = simple("timber_frame_cross", () -> new TimberFrameBlock(plaster()));
    public static final RegistryObject<Block> TIMBER_FRAME_UPRIGHT = simple("timber_frame_upright", () -> new TimberFrameBlock(plaster()));
    public static final RegistryObject<Block> TIMBER_FRAME_BEAM = simple("timber_frame_beam", () -> new TimberFrameBlock(plaster()));
    public static final RegistryObject<Block> TIMBER_FRAME_BRACE_LEFT = simple("timber_frame_brace_left", () -> new TimberFrameBlock(plaster()));
    public static final RegistryObject<Block> TIMBER_FRAME_BRACE_RIGHT = simple("timber_frame_brace_right", () -> new TimberFrameBlock(plaster()));

    public static final RegistryObject<Block> FIELDSTONE = simple("fieldstone", () -> new Block(stone()));
    public static final RegistryObject<Block> FIELDSTONE_STAIRS = stairs("fieldstone_stairs", FIELDSTONE, ModBlocks::stone);
    public static final RegistryObject<Block> FIELDSTONE_SLAB = simple("fieldstone_slab", () -> new SlabBlock(stone()));
    public static final RegistryObject<Block> FIELDSTONE_WALL = simple("fieldstone_wall", () -> new WallBlock(stone().forceSolidOn()));
    public static final RegistryObject<Block> MOSSY_FIELDSTONE = simple("mossy_fieldstone", () -> new Block(stone()));
    public static final RegistryObject<Block> MOSSY_FIELDSTONE_STAIRS = stairs("mossy_fieldstone_stairs", MOSSY_FIELDSTONE, ModBlocks::stone);
    public static final RegistryObject<Block> MOSSY_FIELDSTONE_SLAB = simple("mossy_fieldstone_slab", () -> new SlabBlock(stone()));
    public static final RegistryObject<Block> MOSSY_FIELDSTONE_WALL = simple("mossy_fieldstone_wall", () -> new WallBlock(stone().forceSolidOn()));

    public static final RegistryObject<Block> CLAY_SHINGLES = simple("clay_shingles", () -> new Block(shingles(MapColor.TERRACOTTA_RED)));
    public static final RegistryObject<Block> CLAY_SHINGLE_STAIRS = stairs("clay_shingle_stairs", CLAY_SHINGLES, () -> shingles(MapColor.TERRACOTTA_RED));
    public static final RegistryObject<Block> CLAY_SHINGLE_SLAB = simple("clay_shingle_slab", () -> new SlabBlock(shingles(MapColor.TERRACOTTA_RED)));
    public static final RegistryObject<Block> SLATE_SHINGLES = simple("slate_shingles", () -> new Block(shingles(MapColor.DEEPSLATE)));
    public static final RegistryObject<Block> SLATE_SHINGLE_STAIRS = stairs("slate_shingle_stairs", SLATE_SHINGLES, () -> shingles(MapColor.DEEPSLATE));
    public static final RegistryObject<Block> SLATE_SHINGLE_SLAB = simple("slate_shingle_slab", () -> new SlabBlock(shingles(MapColor.DEEPSLATE)));

    public static final RegistryObject<Block> TURF = simple("turf", () -> new Block(Properties.copy(Blocks.DIRT).mapColor(MapColor.GRASS).sound(SoundType.GRASS)));
    public static final RegistryObject<Block> GARDEN_PATH = simple("garden_path",
            () -> new FacingShapedBlock(Properties.copy(Blocks.DIRT_PATH).strength(1.0F), PATH));
    public static final RegistryObject<Block> OAK_HERRINGBONE_FLOOR = simple("oak_herringbone_floor", () -> new Block(Properties.copy(Blocks.OAK_PLANKS)));
    public static final RegistryObject<Block> SPRUCE_HERRINGBONE_FLOOR = simple("spruce_herringbone_floor", () -> new Block(Properties.copy(Blocks.SPRUCE_PLANKS)));

    // ---- furniture ----
    public static final String[] WOODS = {"oak", "spruce", "birch", "dark_oak"};

    static {
        for (String wood : WOODS) furniture(wood + "_table", woodColor(wood), TABLE);
        for (String wood : WOODS) furniture(wood + "_round_table", woodColor(wood), ROUND_TABLE);
        for (String wood : WOODS) simple(wood + "_coffee_table", () -> new TabletopBlock(wood(woodColor(wood)).strength(2.0F).noOcclusion(), COFFEE_TABLE, 9));
        for (String wood : WOODS) simple(wood + "_writing_desk", () -> new WritingDeskBlock(wood(woodColor(wood)).strength(2.0F).noOcclusion(), DESK));
        for (String wood : WOODS) seat(wood + "_chair", woodColor(wood), CHAIR, 12);
        for (String wood : WOODS) seat(wood + "_rocking_chair", woodColor(wood), ROCKING_CHAIR, 11);
        for (String wood : WOODS) seat(wood + "_stool", woodColor(wood), STOOL, 11);
        for (String wood : WOODS) seat(wood + "_bench", woodColor(wood), BENCH, 9);
    }

    public static final RegistryObject<Block> RED_ARMCHAIR = simple("red_armchair",
            () -> new SeatBlock(Properties.copy(Blocks.RED_WOOL).strength(1.0F).noOcclusion(), ARMCHAIR, 10.5));
    public static final RegistryObject<Block> GREEN_ARMCHAIR = simple("green_armchair",
            () -> new SeatBlock(Properties.copy(Blocks.GREEN_WOOL).strength(1.0F).noOcclusion(), ARMCHAIR, 10.5));
    public static final RegistryObject<Block> RED_SOFA = simple("red_sofa",
            () -> new SofaBlock(Properties.copy(Blocks.RED_WOOL).strength(1.0F).noOcclusion(), SOFA, 10.5));
    public static final RegistryObject<Block> GREEN_SOFA = simple("green_sofa",
            () -> new SofaBlock(Properties.copy(Blocks.GREEN_WOOL).strength(1.0F).noOcclusion(), SOFA, 10.5));
    public static final RegistryObject<Block> RED_FOOTSTOOL = simple("red_footstool",
            () -> new SeatBlock(Properties.copy(Blocks.RED_WOOL).strength(0.8F).noOcclusion(), FOOTSTOOL, 8));
    public static final RegistryObject<Block> GREEN_FOOTSTOOL = simple("green_footstool",
            () -> new SeatBlock(Properties.copy(Blocks.GREEN_WOOL).strength(0.8F).noOcclusion(), FOOTSTOOL, 8));

    static {
        for (String wood : WOODS) simple(wood + "_cupboard", () -> new CupboardBlock(wood(woodColor(wood)).strength(2.5F)));
        for (String wood : WOODS) simple(wood + "_dresser", () -> new CupboardBlock(wood(woodColor(wood)).strength(2.5F)));
        for (String wood : WOODS) simple(wood + "_kitchen_counter", () -> new CupboardBlock(wood(woodColor(wood)).strength(2.5F)));
        for (String wood : WOODS) simple(wood + "_nightstand", () -> new CupboardBlock(wood(woodColor(wood)).strength(2.0F).noOcclusion(), 1, NIGHTSTAND));
        for (String wood : WOODS) simple(wood + "_bookshelf", () -> new BookshelfBlock(wood(woodColor(wood)).strength(1.5F).noOcclusion(), FULL));
        for (String wood : WOODS) simple(wood + "_wall_shelf", () -> new WallMountedBlock(wood(woodColor(wood)).strength(1.0F).noOcclusion()
                .pushReaction(PushReaction.DESTROY), WALL_SHELF));
    }

    public static final RegistryObject<Block> WOODEN_CRATE = simple("wooden_crate", () -> new CupboardBlock(wood(MapColor.WOOD).strength(2.0F)));

    // ---- hearth and light ----
    public static final RegistryObject<Block> COTTAGE_HEARTH = simple("cottage_hearth", () -> new HearthBlock(stone().noOcclusion()
            .lightLevel(s -> s.getValue(HearthBlock.LIT) ? 15 : 0), HEARTH));
    public static final RegistryObject<Block> IRON_STOVE = simple("iron_stove", () -> new StoveBlock(Properties.of().mapColor(MapColor.METAL)
            .requiresCorrectToolForDrops().strength(3.0F, 6.0F).sound(SoundType.LANTERN).noOcclusion()
            .lightLevel(s -> s.getValue(HearthBlock.LIT) ? 13 : 0), STOVE));
    public static final RegistryObject<Block> STONE_CHIMNEY = simple("stone_chimney", () -> new ChimneyBlock(stone().noOcclusion()));
    public static final RegistryObject<Block> BRICK_CHIMNEY = simple("brick_chimney", () -> new ChimneyBlock(stone().mapColor(MapColor.COLOR_RED).noOcclusion()));
    public static final RegistryObject<Block> IRON_SCONCE = simple("iron_sconce", () -> new SconceBlock(Properties.of().mapColor(MapColor.METAL)
            .strength(0.5F).sound(SoundType.LANTERN).noCollission().noOcclusion().lightLevel(s -> Candles.light(s, 13)).pushReaction(PushReaction.DESTROY), SCONCE));
    public static final RegistryObject<Block> CANDELABRA = simple("candelabra", () -> new CandelabraBlock(Properties.of().mapColor(MapColor.METAL)
            .strength(0.8F).sound(SoundType.LANTERN).noOcclusion().lightLevel(s -> Candles.light(s, 14)).pushReaction(PushReaction.DESTROY), CANDELABRA_BOX));
    public static final RegistryObject<Block> CHANDELIER = simple("chandelier", () -> new ChandelierBlock(Properties.of().mapColor(MapColor.METAL)
            .strength(0.8F).sound(SoundType.LANTERN).noCollission().noOcclusion().lightLevel(s -> Candles.light(s, 15)).pushReaction(PushReaction.DESTROY), CHANDELIER_BOX));
    public static final RegistryObject<Block> FIREFLY_JAR = simple("firefly_jar", () -> new FireflyJarBlock(Properties.of().mapColor(MapColor.NONE)
            .strength(0.3F).sound(SoundType.GLASS).noOcclusion().lightLevel(s -> 10).pushReaction(PushReaction.DESTROY), JAR));

    // ---- homely bits ----
    public static final RegistryObject<Block> DRIED_HERBS = simple("dried_herbs", () -> new HangingBlock(Properties.of().mapColor(MapColor.PLANT)
            .instabreak().sound(SoundType.GRASS).noCollission().noOcclusion().pushReaction(PushReaction.DESTROY), HERBS));
    public static final RegistryObject<Block> CHEESE_WHEEL = simple("cheese_wheel", () -> new FoodBlock(decor(MapColor.COLOR_YELLOW, SoundType.WOOL), CHEESE,
            4, 3, 0.5F, 2.0F, false, new ItemStack(Items.YELLOW_DYE)));
    public static final RegistryObject<Block> BREAD_BASKET = simple("bread_basket", () -> new FoodBlock(decor(MapColor.WOOD, SoundType.BAMBOO_WOOD), BASKET,
            2, 5, 0.6F, 2.0F, true, new ItemStack(Items.BREAD), Items.BREAD));
    public static final RegistryObject<Block> TEAPOT = simple("teapot", () -> new DrinkBlock(decor(MapColor.COLOR_LIGHT_BLUE, SoundType.DECORATED_POT), TEAPOT_BOX,
            DrinkBlock.Kind.TEA, 4, 1, 0.2F, 1.0F));
    public static final RegistryObject<Block> FLOWER_BOX = simple("flower_box", () -> new FacingShapedBlock(decor(MapColor.COLOR_BROWN, SoundType.WOOD), PLANTER));
    public static final RegistryObject<Block> STEW_POT = simple("stew_pot", () -> new StewPotBlock(decor(MapColor.METAL, SoundType.LANTERN), STEW_POT_BOX,
            new ItemStack(Items.MUSHROOM_STEW), Items.MUSHROOM_STEW, Items.RABBIT_STEW, Items.BEETROOT_SOUP));
    public static final RegistryObject<Block> KEG = simple("keg", () -> new KegBlock(wood(MapColor.WOOD).strength(1.5F).noOcclusion(), KEG_BOX));
    public static final RegistryObject<Block> FIREWOOD_STACK = simple("firewood_stack", () -> new FacingShapedBlock(wood(MapColor.WOOD).strength(1.5F), FULL));
    public static final RegistryObject<Block> GARDEN_CART = simple("garden_cart", () -> new CupboardBlock(wood(MapColor.WOOD).strength(1.5F).noOcclusion(), 2, CART));
    public static final RegistryObject<Block> APPLE_BASKET = simple("apple_basket", () -> new FoodBlock(decor(MapColor.WOOD, SoundType.BAMBOO_WOOD), BASKET,
            3, 4, 0.3F, 2.0F, true, new ItemStack(Items.APPLE), Items.APPLE));
    public static final RegistryObject<Block> TANKARDS = simple("tankards", () -> new DrinkBlock(decor(MapColor.WOOD, SoundType.WOOD), TANKARDS_BOX,
            DrinkBlock.Kind.MEAD, 3, 2, 0.4F, 1.0F));
    public static final RegistryObject<Block> BERRY_PIE = simple("berry_pie", () -> new FoodBlock(decor(MapColor.TERRACOTTA_ORANGE, SoundType.WOOL), PIE,
            4, 4, 0.5F, 3.0F, false, new ItemStack(Items.SWEET_BERRIES)));
    public static final RegistryObject<Block> POTTED_LAVENDER = simple("potted_lavender",
            () -> new FacingShapedBlock(decor(MapColor.TERRACOTTA_ORANGE, SoundType.DECORATED_POT), POT_PLANT));
    public static final RegistryObject<Block> HANGING_POTS = simple("hanging_pots", () -> new HangingBlock(Properties.of().mapColor(MapColor.COLOR_ORANGE)
            .strength(0.8F).sound(SoundType.COPPER).noCollission().noOcclusion().pushReaction(PushReaction.DESTROY), HANGING_POTS_BOX));
    public static final RegistryObject<Block> PATCHWORK_QUILT = rug("patchwork_quilt", MapColor.COLOR_PINK);
    public static final RegistryObject<Block> RED_WOVEN_RUG = rug("red_woven_rug", MapColor.COLOR_RED);
    public static final RegistryObject<Block> GREEN_WOVEN_RUG = rug("green_woven_rug", MapColor.COLOR_GREEN);
    public static final RegistryObject<Block> BLUE_WOVEN_RUG = rug("blue_woven_rug", MapColor.COLOR_BLUE);

    // ---- mithril ----
    public static final RegistryObject<Block> MITHRIL_ORE = simple("mithril_ore", () -> new DropExperienceBlock(stone()
            .strength(4.5F, 6.0F), UniformInt.of(3, 7)));
    public static final RegistryObject<Block> DEEPSLATE_MITHRIL_ORE = simple("deepslate_mithril_ore", () -> new DropExperienceBlock(stone()
            .mapColor(MapColor.DEEPSLATE).strength(6.0F, 6.0F).sound(SoundType.DEEPSLATE), UniformInt.of(3, 7)));
    public static final RegistryObject<Block> MITHRIL_BLOCK = simple("mithril_block", () -> new Block(Properties.of().mapColor(MapColor.METAL)
            .instrument(NoteBlockInstrument.IRON_XYLOPHONE).requiresCorrectToolForDrops().strength(5.0F, 9.0F).sound(SoundType.NETHERITE_BLOCK)));

    // ---- helpers ----
    private static RegistryObject<Block> simple(String name, Supplier<Block> block) {
        RegistryObject<Block> obj = BLOCKS.register(name, block);
        SIMPLE_ITEMS.add(obj);
        return obj;
    }

    private static RegistryObject<Block> hobbitDoor(String name, HobbitDoorShape shape, MapColor color) {
        return simple(name, () -> new HobbitDoorBlock(shape, wood(color).strength(3.0F).noOcclusion().pushReaction(PushReaction.BLOCK)));
    }

    private static RegistryObject<Block> door(String name, MapColor color) {
        RegistryObject<Block> obj = BLOCKS.register(name, () -> new DoorBlock(wood(color).strength(3.0F).noOcclusion()
                .pushReaction(PushReaction.DESTROY), BlockSetType.OAK));
        DOORS.add(obj);
        return obj;
    }

    private static RegistryObject<Block> stairs(String name, RegistryObject<Block> base, Supplier<Properties> props) {
        return simple(name, () -> new StairBlock(() -> base.get().defaultBlockState(), props.get()));
    }

    private static RegistryObject<Block> furniture(String name, MapColor color, VoxelShape shape) {
        return simple(name, () -> new FacingShapedBlock(wood(color).strength(2.0F).noOcclusion(), shape));
    }

    private static RegistryObject<Block> seat(String name, MapColor color, VoxelShape shape, double seatPixels) {
        return simple(name, () -> new SeatBlock(wood(color).strength(2.0F).noOcclusion(), shape, seatPixels));
    }

    private static MapColor woodColor(String wood) {
        return switch (wood) {
            case "spruce" -> MapColor.PODZOL;
            case "birch" -> MapColor.SAND;
            case "dark_oak" -> MapColor.COLOR_BROWN;
            default -> MapColor.WOOD;
        };
    }

    private static RegistryObject<Block> rug(String name, MapColor color) {
        return simple(name, () -> new CarpetBlock(Properties.copy(Blocks.WHITE_CARPET).mapColor(color)) {});
    }

    private static Properties wood(MapColor color) {
        return Properties.of().mapColor(color).instrument(NoteBlockInstrument.BASS).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava();
    }

    private static Properties stone() {
        return Properties.of().mapColor(MapColor.STONE).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops().strength(2.0F, 6.0F);
    }

    private static Properties thatch() {
        return Properties.of().mapColor(MapColor.COLOR_YELLOW).instrument(NoteBlockInstrument.BANJO).strength(0.6F).sound(SoundType.GRASS).ignitedByLava();
    }

    private static Properties plaster() {
        return Properties.of().mapColor(MapColor.SAND).instrument(NoteBlockInstrument.BASEDRUM).strength(1.5F, 3.0F).sound(SoundType.MUD_BRICKS);
    }

    private static Properties shingles(MapColor color) {
        return Properties.of().mapColor(color).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops().strength(1.5F, 6.0F)
                .sound(SoundType.DECORATED_POT);
    }

    private static Properties glass() {
        return Properties.copy(Blocks.GLASS);
    }

    private static Properties decor(MapColor color, SoundType sound) {
        return Properties.of().mapColor(color).strength(0.5F).sound(sound).noOcclusion().pushReaction(PushReaction.DESTROY);
    }
}
