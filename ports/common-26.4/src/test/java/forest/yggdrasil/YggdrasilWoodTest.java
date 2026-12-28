package forest.yggdrasil;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.IdentityHashMap;
import java.util.concurrent.Callable;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Step S0 regression checks: Yggdrasil wood properties, origin gating (1.0.x vs 1.1+),
 * and CanopyWalk cache separation across TreeWood palettes.
 */
class YggdrasilWoodTest {
    private static Block wood;
    private static Block stripped;
    private static Block planks;
    private static Block stairs;
    private static Block leaves;

    @BeforeAll
    static void boot() throws Exception {
        TestWorld.registries();
        unlocked(BuiltInRegistries.BLOCK, () -> {
            wood = new RotatedPillarBlock(TreeWood.woodProperties().setId(blockKey("yggdrasil_wood")));
            stripped = new RotatedPillarBlock(TreeWood.woodProperties().setId(blockKey("stripped_yggdrasil_wood")));
            planks = new Block(TreeWood.woodProperties().setId(blockKey("yggdrasil_planks")));
            stairs = new StairBlock(planks.defaultBlockState(), TreeWood.woodProperties().setId(blockKey("yggdrasil_stairs")));
            leaves = new SunLeaves(TreeWood.leavesProperties().setId(blockKey("yggdrasil_leaves")));
            return null;
        });
        YggdrasilCommon.bindLeaves(() -> leaves);
        YggdrasilCommon.bindWood(() -> wood, () -> stripped, () -> planks, () -> stairs);
    }

    /**
     * Temporarily enables intrusive holders on a registry to construct standalone test blocks or items without mutating
     * its entries (in case the loader's mod init did not run in unit tests).
     */
    private static <T> T unlocked(Registry<?> registry, Callable<T> make) throws Exception {
        Field frozenField = MappedRegistry.class.getDeclaredField("frozen");
        frozenField.setAccessible(true);
        Field intrusiveField = MappedRegistry.class.getDeclaredField("unregisteredIntrusiveHolders");
        intrusiveField.setAccessible(true);
        boolean wasFrozen = frozenField.getBoolean(registry);
        Object previous = intrusiveField.get(registry);
        frozenField.setBoolean(registry, false);
        if (previous == null) intrusiveField.set(registry, new IdentityHashMap<>());
        try {
            return make.call();
        } finally {
            intrusiveField.set(registry, previous);
            frozenField.setBoolean(registry, wasFrozen);
        }
    }

    private static ResourceKey<Block> blockKey(String path) {
        return ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath("yggdrasil", path));
    }

    /** With a plain block item a door put on tall grass is used up and leaves nothing standing. */
    @Test
    void onlyTheDoorHasATwoBlockHighItem() throws Exception {
        for (TreeWood.Extra extra : TreeWood.WOOD_SET) {
            Block block = unlocked(BuiltInRegistries.BLOCK,
                () -> extra.factory().apply(extra.properties().get().setId(blockKey(extra.name()))));
            BlockItem item = unlocked(BuiltInRegistries.ITEM, () -> extra.item(block, new Item.Properties()
                .setId(ResourceKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("yggdrasil", extra.name())))));
            assertEquals(extra.name().equals("yggdrasil_door"), item instanceof DoubleHighBlockItem, extra.name());
            assertEquals(block, item.getBlock());
        }
    }

    @Test
    void woodAndLeavesPropertiesMatchSpec() {
        for (Block b : new Block[]{wood, stripped, planks, stairs}) {
            assertEquals(3.0F, b.defaultDestroyTime(), "destroyTime for " + b);
            assertEquals(6.0F, b.getExplosionResistance(), "explosionResistance for " + b);
            assertFalse(b.defaultBlockState().ignitedByLava(), "wood must not be ignited by lava: " + b);
        }
        assertFalse(leaves.defaultBlockState().ignitedByLava(), "yggdrasil_leaves must not be ignited by lava");
    }

    @Test
    void waterloggedStairsAndLeavesHaveNonEmptyFluidState() {
        var dryStairs = stairs.defaultBlockState().setValue(StairBlock.WATERLOGGED, false);
        var wetStairs = stairs.defaultBlockState().setValue(StairBlock.WATERLOGGED, true);
        dryStairs.initCache();
        wetStairs.initCache();
        assertTrue(dryStairs.getFluidState().isEmpty());
        assertFalse(wetStairs.getFluidState().isEmpty(), "Waterlogged stairs must have fluid state so fire hooks reject them");

        var dryLeaves = leaves.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.WATERLOGGED, false);
        var wetLeaves = leaves.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.WATERLOGGED, true);
        dryLeaves.initCache();
        wetLeaves.initCache();
        assertTrue(dryLeaves.getFluidState().isEmpty());
        assertFalse(wetLeaves.getFluidState().isEmpty(), "Waterlogged leaves must have fluid state so fire hooks reject them");
    }

    @Test
    void heartwoodOriginThresholdPreserves10xWorlds() {
        assertFalse(ExpeditionWorldOrigin.parse("0.9.6") >= ExpeditionWorldOrigin.HEARTWOOD);
        assertFalse(ExpeditionWorldOrigin.parse("1.0.0") >= ExpeditionWorldOrigin.HEARTWOOD);
        assertFalse(ExpeditionWorldOrigin.parse("1.0.1") >= ExpeditionWorldOrigin.HEARTWOOD);
        assertFalse(ExpeditionWorldOrigin.parse("1.0.9") >= ExpeditionWorldOrigin.HEARTWOOD);
        assertFalse(ExpeditionWorldOrigin.parse("") >= ExpeditionWorldOrigin.HEARTWOOD);
        assertFalse(ExpeditionWorldOrigin.parse("abc") >= ExpeditionWorldOrigin.HEARTWOOD);
        assertTrue(ExpeditionWorldOrigin.parse("1.1.0") >= ExpeditionWorldOrigin.HEARTWOOD);
        assertTrue(ExpeditionWorldOrigin.parse("1.1.1") >= ExpeditionWorldOrigin.HEARTWOOD);
        assertTrue(ExpeditionWorldOrigin.parse("1.2.0") >= ExpeditionWorldOrigin.HEARTWOOD);
    }

    @Test
    void canopyWalkCacheSeparatesDarkOakAndYggdrasilWood() {
        BasinLayout.useRules(VillageSite.Rules.TOWNS);
        BasinLayout.useVillages(true);
        BasinLayout.useBiomes(12345L, (x, z) -> 0);
        try {
            BasinLayout layout = null;
            TreeShape tree = null;
            CanopyWalk oldWalk = null;
            outer:
            for (int cx = -2; cx <= 2; cx++) {
                for (int cz = -2; cz <= 2; cz++) {
                    BasinLayout candidate = Basin.cell(12345L, cx, cz).layout(12345L);
                    TreeShape candidateTree = candidate.tree();
                    CanopyWalk.clearCache();
                    CanopyWalk probe = CanopyWalk.getOrCreate(candidate, candidateTree, true, true, TreeWood.DARK_OAK);
                    if (!probe.chunks.isEmpty()) {
                        layout = candidate;
                        tree = candidateTree;
                        oldWalk = probe;
                        break outer;
                    }
                }
            }
            assertTrue(oldWalk != null && !oldWalk.chunks.isEmpty(), "Expected at least one CanopyWalk in seed 12345 radius 2");

            CanopyWalk newWalk = CanopyWalk.getOrCreate(layout, tree, true, true, TreeWood.yggdrasil());
            CanopyWalk oldWalkAgain = CanopyWalk.getOrCreate(layout, tree, true, true, TreeWood.DARK_OAK);

            assertEquals(oldWalk.chunks.size(), newWalk.chunks.size());
            assertTrue(oldWalk == oldWalkAgain, "Repeated DARK_OAK lookup should hit cache");
            assertNotEquals(oldWalk, newWalk, "DARK_OAK and Yggdrasil walks must not collide in cache");

            boolean oldHasDarkOak = oldWalk.chunks.values().stream().flatMap(java.util.List::stream)
                .anyMatch(e -> e.getValue().is(Blocks.DARK_OAK_PLANKS));
            boolean oldHasYggdrasil = oldWalk.chunks.values().stream().flatMap(java.util.List::stream)
                .anyMatch(e -> e.getValue().is(planks));
            boolean newHasYggdrasil = newWalk.chunks.values().stream().flatMap(java.util.List::stream)
                .anyMatch(e -> e.getValue().is(planks));
            boolean newHasDarkOak = newWalk.chunks.values().stream().flatMap(java.util.List::stream)
                .anyMatch(e -> e.getValue().is(Blocks.DARK_OAK_PLANKS));

            assertTrue(oldHasDarkOak && !oldHasYggdrasil, "1.0.x walk must use dark oak only");
            assertTrue(newHasYggdrasil && !newHasDarkOak, "1.1+ walk must use Yggdrasil wood only");
        } finally {
            CanopyWalk.clearCache();
            BasinLayout.clearWorldContext();
        }
    }
}
