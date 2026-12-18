package forest.yggdrasil;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.Filterable;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ComparatorBlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.PistonType;
import net.minecraft.world.level.block.state.properties.RedstoneSide;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Minecraft 1.21.1 integration layer for HeartwoodPlan.
 * Translates pure planner edits into world blocks, block entities, bubble columns, and 1x1x1 NBT pieces.
 */
final class Heartwood {
    private static final Map<TreeShape, HeartwoodPlan> CACHE = Collections.synchronizedMap(new WeakHashMap<>());

    private static final ResourceKey<LootTable> LOOT_KEY = lootKey("chests/heartwood/key");
    private static final ResourceKey<LootTable> LOOT_COMMON = lootKey("chests/heartwood/common");
    /** One table per zone; each holds a different page of the warden's journal. */
    private static final List<ResourceKey<LootTable>> LOOT_SECRET = List.of(
        lootKey("chests/heartwood/secret_dry"), lootKey("chests/heartwood/secret_sap"), lootKey("chests/heartwood/secret_subroot"));

    private static final ResourceLocation TPL_VAULT = ResourceLocation.fromNamespaceAndPath("yggdrasil", "heartwood/vault");
    private static final ResourceLocation TPL_SPAWNER_DRY = ResourceLocation.fromNamespaceAndPath("yggdrasil", "heartwood/spawner_dry");
    private static final ResourceLocation TPL_SPAWNER_SAP = ResourceLocation.fromNamespaceAndPath("yggdrasil", "heartwood/spawner_sap");
    private static final ResourceLocation TPL_SPAWNER_SUBROOT = ResourceLocation.fromNamespaceAndPath("yggdrasil", "heartwood/spawner_subroot");
    private static final ResourceLocation TPL_SPAWNER_VAULT = ResourceLocation.fromNamespaceAndPath("yggdrasil", "heartwood/spawner_vault");

    private static final Direction[] DIRS = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private Heartwood() {}

    static void clearCache() {
        CACHE.clear();
    }

    static int cacheSize() {
        return CACHE.size();
    }

    private static ResourceKey<LootTable> lootKey(String path) {
        return ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath("yggdrasil", path));
    }

    static HeartwoodPlan getOrCreate(ServerLevel level, BasinLayout layout, TreeWood wood) {
        TreeShape tree = layout.tree();
        synchronized (tree) {
            HeartwoodPlan plan = CACHE.get(tree);
            if (plan == null) {
                HeartwoodPlan.Lookout lookout = null;
                if (ExpeditionWorldOrigin.canopy(level)) {
                    CanopyWalk walk = CanopyWalk.getOrCreate(layout, tree,
                        ExpeditionWorldOrigin.spiral(level), ExpeditionWorldOrigin.rooted(level), wood);
                    if (walk.lookoutCenter != null && walk.entryFloor != null) {
                        lookout = new HeartwoodPlan.Lookout(
                            walk.lookoutCenter.getX(), walk.lookoutCenter.getY(), walk.lookoutCenter.getZ(),
                            walk.entryFloor.getX(), walk.entryFloor.getZ());
                    }
                }
                plan = new HeartwoodPlan(layout, tree, lookout);
                CACHE.put(tree, plan);
            }
            return plan;
        }
    }

    /**
     * Draws the chunk's slice of Heartwood if enabled for this world (1.1+, Generate Structures on, clear of strongholds).
     * Returns the HeartwoodPlan (for CanopyWalk rail cutout) or null when Heartwood is suppressed.
     */
    static HeartwoodPlan draw(WorldGenLevel region, ChunkAccess chunk, BasinLayout layout, TreeWood wood) {
        ServerLevel level = region.getLevel();
        if (!ExpeditionWorldOrigin.heartwood(level)) return null;
        if (!level.getServer().getWorldData().worldGenOptions().generateStructures()) return null;
        ChunkPos cp = chunk.getPos();
        if (!CanopyWalk.nearTree(layout, cp)) return null;
        if (!RiverJournal.clearOfStrongholds(level, (int) Math.floor(layout.treeX), (int) Math.floor(layout.treeZ), CanopyWalk.STRONGHOLD_CHUNKS)) {
            return null;
        }
        HeartwoodPlan plan = getOrCreate(level, layout, wood);
        long[] edits = plan.editsInChunk(cp.x, cp.z);
        if (edits == null || edits.length == 0) return plan;

        int x0 = cp.getMinBlockX(), z0 = cp.getMinBlockZ();
        var pos = new BlockPos.MutableBlockPos();
        for (long e : edits) {
            int x = x0 + HeartwoodPlan.editLocalX(e);
            int y = HeartwoodPlan.editY(e);
            int z = z0 + HeartwoodPlan.editLocalZ(e);
            pos.set(x, y, z);
            if (chunk.isOutsideBuildHeight(pos)) continue;

            HeartwoodPlan.Kind kind = HeartwoodPlan.editKind(e);
            int meta = HeartwoodPlan.editMeta(e);
            Direction dir = DIRS[meta & 3];

            switch (kind) {
                case VAULT -> placeTemplate(region, level, pos, TPL_VAULT, Blocks.VAULT);
                case SPAWNER_DRY -> placeTemplate(region, level, pos, TPL_SPAWNER_DRY, Blocks.TRIAL_SPAWNER);
                case SPAWNER_SAP -> placeTemplate(region, level, pos, TPL_SPAWNER_SAP, Blocks.TRIAL_SPAWNER);
                case SPAWNER_SUBROOT -> placeTemplate(region, level, pos, TPL_SPAWNER_SUBROOT, Blocks.TRIAL_SPAWNER);
                case SPAWNER_VAULT -> placeTemplate(region, level, pos, TPL_SPAWNER_VAULT, Blocks.TRIAL_SPAWNER);
                case CHEST_KEY -> placeChest(region, pos, dir, LOOT_KEY);
                case CHEST_COMMON -> placeChest(region, pos, dir, LOOT_COMMON);
                case CHEST_SECRET -> placeChest(region, pos, dir, LOOT_SECRET.get(Math.min(2, meta >> 2)));
                case LECTERN -> placeLectern(region, pos, dir);
                case SOUL_SAND -> {
                    region.setBlock(pos, Blocks.SOUL_SAND.defaultBlockState(), 2);
                    region.scheduleTick(pos.immutable(), Blocks.SOUL_SAND, 2);
                }
                case BUBBLE_COLUMN -> {
                    region.setBlock(pos, Blocks.BUBBLE_COLUMN.defaultBlockState().setValue(BubbleColumnBlock.DRAG_DOWN, false), 2);
                }
                case COMPARATOR -> {
                    boolean powered = (meta & 4) != 0;
                    region.setBlock(pos, Blocks.COMPARATOR.defaultBlockState()
                        .setValue(ComparatorBlock.FACING, dir)
                        .setValue(ComparatorBlock.POWERED, powered), 2);
                    if (powered && region.getBlockEntity(pos) instanceof ComparatorBlockEntity comp) {
                        comp.setOutputSignal(15);
                    }
                }
                default -> {
                    BlockState state = stateFor(kind, dir, meta, wood);
                    if (state != null) {
                        region.setBlock(pos, state, 2);
                    }
                }
            }
        }
        return plan;
    }

    private static BlockState stateFor(HeartwoodPlan.Kind kind, Direction dir, int meta, TreeWood wood) {
        return switch (kind) {
            case AIR -> Blocks.AIR.defaultBlockState();
            case PLANKS -> wood.planks();
            case STAIRS -> wood.stairs().defaultBlockState().setValue(StairBlock.FACING, dir);
            case WALL_STRIPPED -> wood.stripped();
            case WALL_BARK -> wood.bark();
            case WALL_MOSS -> Blocks.MOSS_BLOCK.defaultBlockState();
            case SHROOMLIGHT -> Blocks.SHROOMLIGHT.defaultBlockState();
            case FROGLIGHT -> Blocks.OCHRE_FROGLIGHT.defaultBlockState();
            case GLASS -> Blocks.GLASS.defaultBlockState();
            case FENCE_GATE -> Blocks.DARK_OAK_FENCE_GATE.defaultBlockState()
                .setValue(FenceGateBlock.FACING, dir).setValue(FenceGateBlock.OPEN, true);
            case MANGROVE_ROOTS -> Blocks.MANGROVE_ROOTS.defaultBlockState();
            case MOSS_CARPET -> Blocks.MOSS_CARPET.defaultBlockState();
            case COBWEB -> Blocks.COBWEB.defaultBlockState();
            case BARREL -> Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP);
            case BOOKSHELF -> Blocks.BOOKSHELF.defaultBlockState();
            case HANGING_ROOTS -> Blocks.HANGING_ROOTS.defaultBlockState();
            case IRON_DOOR_LOWER -> Blocks.IRON_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, dir).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
            case IRON_DOOR_UPPER -> Blocks.IRON_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, dir).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
            case WOOD_DOOR_LOWER -> Blocks.DARK_OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, dir).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
            case WOOD_DOOR_UPPER -> Blocks.DARK_OAK_DOOR.defaultBlockState()
                .setValue(DoorBlock.FACING, dir).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
            case STONE_BUTTON -> Blocks.STONE_BUTTON.defaultBlockState()
                .setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, dir);
            case WOOD_BUTTON -> Blocks.DARK_OAK_BUTTON.defaultBlockState()
                .setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, dir);
            case STICKY_PISTON -> Blocks.STICKY_PISTON.defaultBlockState()
                .setValue(PistonBaseBlock.FACING, dir)
                .setValue(PistonBaseBlock.EXTENDED, (meta & 4) != 0);
            case PISTON_HEAD -> Blocks.PISTON_HEAD.defaultBlockState()
                .setValue(PistonHeadBlock.FACING, dir)
                .setValue(PistonHeadBlock.TYPE, PistonType.STICKY)
                .setValue(PistonHeadBlock.SHORT, false);
            case COPPER_BULB_LIT -> Blocks.WAXED_COPPER_BULB.defaultBlockState()
                .setValue(CopperBulbBlock.LIT, true).setValue(CopperBulbBlock.POWERED, false);
            case REPEATER -> Blocks.REPEATER.defaultBlockState()
                .setValue(RepeaterBlock.FACING, dir)
                .setValue(RepeaterBlock.DELAY, ((meta >> 2) & 3) + 1)
                .setValue(RepeaterBlock.POWERED, (meta & 16) != 0);
            case REDSTONE_WIRE -> Blocks.REDSTONE_WIRE.defaultBlockState()
                .setValue(BlockStateProperties.NORTH_REDSTONE, RedstoneSide.SIDE)
                .setValue(BlockStateProperties.EAST_REDSTONE, RedstoneSide.SIDE)
                .setValue(BlockStateProperties.SOUTH_REDSTONE, RedstoneSide.SIDE)
                .setValue(BlockStateProperties.WEST_REDSTONE, RedstoneSide.SIDE)
                .setValue(BlockStateProperties.POWER, Math.min(15, meta));
            case BANNER -> Blocks.GREEN_WALL_BANNER.defaultBlockState()
                .setValue(net.minecraft.world.level.block.WallBannerBlock.FACING, dir);
            case GUIDE_LIGHT -> Blocks.VERDANT_FROGLIGHT.defaultBlockState();
            case PLINTH_STONE -> Blocks.CHISELED_STONE_BRICKS.defaultBlockState();
            default -> null;
        };
    }

    private static void placeChest(WorldGenLevel region, BlockPos pos, Direction dir, ResourceKey<LootTable> loot) {
        if (region.getBlockState(pos).is(Blocks.CHEST)) return;
        region.setBlock(pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, dir), 2);
        if (region.getBlockEntity(pos) instanceof ChestBlockEntity chest) {
            chest.setLootTable(loot, Noise.hash(region.getSeed(), pos.getX() * 31 + pos.getY(), pos.getZ()));
        }
    }

    private static void placeLectern(WorldGenLevel region, BlockPos pos, Direction dir) {
        if (region.getBlockState(pos).is(Blocks.LECTERN)) return;
        region.setBlock(pos, Blocks.LECTERN.defaultBlockState()
            .setValue(LecternBlock.FACING, dir)
            .setValue(LecternBlock.HAS_BOOK, true), 2);
        if (region.getBlockEntity(pos) instanceof LecternBlockEntity lectern) {
            lectern.setBook(heartwoodBook());
        }
    }

    private static ItemStack heartwoodBook() {
        var page = Component.translatable("book.yggdrasil.heartwood");
        var stack = new ItemStack(Items.WRITTEN_BOOK);
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(
            Filterable.passThrough("Heartwood Warden's Note"), "Rootbank", 0, List.of(Filterable.passThrough(page)), true));
        stack.set(DataComponents.ITEM_NAME, Component.translatable("journal.yggdrasil.heartwood.title"));
        return stack;
    }

    private static void placeTemplate(WorldGenLevel region, ServerLevel level, BlockPos pos, ResourceLocation id, Block guardBlock) {
        if (region.getBlockState(pos).is(guardBlock)) return;
        Optional<StructureTemplate> tpl = level.getStructureManager().get(id);
        if (tpl.isPresent()) {
            tpl.get().placeInWorld(region, pos, pos, new StructurePlaceSettings(),
                RandomSource.create(Noise.hash(region.getSeed(), pos.getX(), pos.getZ())), 2);
        } else {
            region.setBlock(pos, guardBlock.defaultBlockState(), 2);
        }
    }
}
