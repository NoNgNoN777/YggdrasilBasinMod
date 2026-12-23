package forest.yggdrasil;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;

/**
 * Loader-neutral entry points and registry bindings shared by NeoForge and Fabric adapters.
 * Contains no loader-specific imports.
 */
public final class YggdrasilCommon {
    public static final String MOD_ID = "yggdrasil";
    public static final String VERSION = ModVersion.VALUE;
    public static final TagKey<Block> WOOD_TAG = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(MOD_ID, "wood"));
    public static final TagKey<Block> SLOW_BURNING_TAG = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(MOD_ID, "slow_burning"));
    public static final TagKey<Structure> SINK_UNDER_BASIN_TAG = TagKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(MOD_ID, "sink_under_basin"));
    public static final TagKey<Structure> ALLOWED_IN_BASIN_TAG = TagKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(MOD_ID, "allowed_in_basin"));
    public static final TagKey<Structure> BLOCKED_IN_BASIN_TAG = TagKey.create(Registries.STRUCTURE, ResourceLocation.fromNamespaceAndPath(MOD_ID, "blocked_in_basin"));
    public static final TagKey<Block> BRANCH_CANNOT_REPLACE = TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath(MOD_ID, "branch_cannot_replace"));
    public static final TagKey<Biome> NO_FALLEN_BRANCH = biomeTag("no_fallen_branch");
    public static final TagKey<Biome> BRANCH_SNOWY = biomeTag("branch_variant/snowy");
    public static final TagKey<Biome> BRANCH_COASTAL = biomeTag("branch_variant/coastal");
    public static final TagKey<Biome> BRANCH_ARID = biomeTag("branch_variant/arid");
    public static final TagKey<Biome> BRANCH_LUSH = biomeTag("branch_variant/lush");
    public static final TagKey<Biome> C_IS_SWAMP = TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath("c", "is_swamp"));
    public static final TagKey<Biome> C_IS_BEACH = TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath("c", "is_beach"));
    public static final TagKey<Biome> C_IS_RIVER = TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath("c", "is_river"));
    public static final TagKey<Biome> C_IS_OCEAN = TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath("c", "is_ocean"));
    public static final TagKey<Biome> C_IS_SHALLOW_OCEAN = TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath("c", "is_shallow_ocean"));

    private static volatile Supplier<? extends Block> leaves;
    private static volatile Supplier<? extends Block> wood;
    private static volatile Supplier<? extends Block> strippedWood;
    private static volatile Supplier<? extends Block> planks;
    private static volatile Supplier<? extends Block> stairs;
    private static volatile Supplier<? extends Item> rootKey;
    private static volatile Supplier<? extends Block> door;
    private static volatile Supplier<StructurePlacementType<BasinVillagePlacement>> villagePlacement;
    private static volatile Supplier<StructureProcessorType<SwapBlockProcessor>> swapBlocks;

    private static volatile Supplier<StructureType<BranchStructure>> branchStructure;
    private static volatile Supplier<StructurePieceType> branchPiece;

    private static volatile Supplier<EntityType<BranchKeeper>> keeper;

    private YggdrasilCommon() {}

    public static void bindKeeper(Supplier<EntityType<BranchKeeper>> type) {
        keeper = type;
    }

    public static EntityType<BranchKeeper> keeperType() {
        return keeper.get();
    }

    private static TagKey<Biome> biomeTag(String path) {
        return TagKey.create(Registries.BIOME, ResourceLocation.fromNamespaceAndPath(MOD_ID, path));
    }

    public static void bindBranches(Supplier<StructureType<BranchStructure>> structure, Supplier<StructurePieceType> piece) {
        branchStructure = structure;
        branchPiece = piece;
    }

    public static StructureType<BranchStructure> branchStructure() {
        return branchStructure.get();
    }

    public static StructurePieceType branchPiece() {
        return branchPiece.get();
    }

    public static void bindRegistries(
            Supplier<? extends Block> leavesSupplier,
            Supplier<StructurePlacementType<BasinVillagePlacement>> placementSupplier,
            Supplier<StructureProcessorType<SwapBlockProcessor>> processorSupplier) {
        leaves = leavesSupplier;
        villagePlacement = placementSupplier;
        swapBlocks = processorSupplier;
    }

    public static void bindWood(
            Supplier<? extends Block> woodSupplier,
            Supplier<? extends Block> strippedSupplier,
            Supplier<? extends Block> planksSupplier,
            Supplier<? extends Block> stairsSupplier) {
        wood = woodSupplier;
        strippedWood = strippedSupplier;
        planks = planksSupplier;
        stairs = stairsSupplier;
    }

    public static void bindDoor(Supplier<? extends Block> doorSupplier) {
        door = doorSupplier;
    }

    public static Block door() {
        return door.get();
    }

    public static void bindRootKey(Supplier<? extends Item> keySupplier) {
        rootKey = keySupplier;
    }

    public static Item rootKey() {
        return rootKey.get();
    }

    public static Block leaves() {
        return leaves.get();
    }

    public static Block wood() {
        return wood.get();
    }

    public static Block strippedWood() {
        return strippedWood.get();
    }

    public static Block planks() {
        return planks.get();
    }

    public static Block stairs() {
        return stairs.get();
    }

    public static StructurePlacementType<BasinVillagePlacement> villagePlacement() {
        return villagePlacement.get();
    }

    public static StructureProcessorType<SwapBlockProcessor> swapBlocks() {
        return swapBlocks.get();
    }

    /** Called by the loader adapter when a ServerLevel loads. */
    public static void onLevelLoaded(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) return;
        ExpeditionWorldOrigin.loaded(level);
        Worldgen.overworldSeed = level.getSeed();
        Worldgen.overworld = level.getChunkSource().getGenerator();
        Worldgen.overworldStructureState = level.getChunkSource().getGeneratorState();
        BasinLayout.useVillages(level.getServer().getWorldData().worldGenOptions().generateStructures());
        BasinLayout.useBiomes(level.getSeed(), Worldgen.biomes(Worldgen.overworld.getBiomeSource(), level.getChunkSource().randomState()));
    }

    /** Called by the loader adapter when a ServerLevel unloads. */
    public static void onLevelUnloaded(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) return;
        ExpeditionWorldOrigin.unloaded(level);
        if (Worldgen.overworld == level.getChunkSource().getGenerator()) {
            Worldgen.overworld = null;
            Worldgen.overworldStructureState = null;
        }
        BasinLayout.clearWorldContext();
        CanopyWalk.clearCache();
        Heartwood.clearCache();
        RiverJournal.clearCache();
        FallenBranches.clearCache();
    }

    /** Called by the loader adapter ONLY during initial spawn creation of a brand-new Overworld. */
    public static void onInitialSpawn(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) return;
        ExpeditionWorldOrigin.initialSpawn(level);
    }

    /** Registers the /yggdrasil locate operator command (permission level 2). */
    public static void registerCommands(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("yggdrasil")
            .requires(source -> source.hasPermission(2))
            .then(Commands.literal("locate").executes(ctx -> {
                var source = ctx.getSource();
                if (source.getLevel().dimension() != Level.OVERWORLD) {
                    source.sendFailure(Component.literal("Yggdrasil grows in the Overworld."));
                    return 0;
                }
                if (!(source.getLevel().getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator)) {
                    source.sendFailure(Component.translatable("command.yggdrasil.locate.no_noise"));
                    return 0;
                }
                var pos = source.getPosition();
                long seed = source.getLevel().getSeed();
                var layout = Basin.nearest(seed, (int) Math.floor(pos.x), (int) Math.floor(pos.z)).layout(seed);
                String tp = String.format(Locale.ROOT, "/tp @s %.1f %d %.1f %.0f %.0f",
                    layout.viewX, layout.viewY, layout.viewZ, layout.viewYaw, layout.viewPitch);
                Component view = Component.literal(tp).withStyle(style -> style.withUnderlined(true)
                    .withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, tp))
                    .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.literal("Click to put this in chat"))));
                source.sendSuccess(() -> Component.literal("Yggdrasil (" + layout.typeName() + "): X " + Math.round(layout.treeX)
                    + "  Z " + Math.round(layout.treeZ) + "   |   View: ").append(view), false);
                VillageSite village = layout.village();
                if (village != null)
                    source.sendSuccess(() -> Component.literal("Rootbank " + village.size.name().toLowerCase(Locale.ROOT)
                        + " town: X " + (int) village.x + "  Y " + (village.padY + 1)
                        + "  Z " + (int) village.z + (village.dock == null ? "" : "   |   Dock: X " + village.dock.x() + "  Z " + village.dock.z())), false);
                int[] bridge = layout.bridgeAt();
                if (bridge != null)
                    source.sendSuccess(() -> Component.literal("Fallen limb across the creek: X " + bridge[0] + "  Z " + bridge[1]), false);
                return Command.SINGLE_SUCCESS;
            }))
            .then(Commands.literal("info").executes(ctx -> infoCommand(ctx.getSource()))));
    }

    private static int infoCommand(CommandSourceStack source) {
        ServerLevel overworld = source.getServer().overworld();
        if (overworld == null) {
            source.sendFailure(Component.translatable("command.yggdrasil.info.no_overworld"));
            return 0;
        }
        String originVer = ExpeditionWorldOrigin.loadedVersion(overworld);
        List<String> features = new ArrayList<>();
        if (ExpeditionWorldOrigin.landings(overworld)) features.add("landings");
        if (ExpeditionWorldOrigin.journals(overworld)) features.add("journals");
        if (ExpeditionWorldOrigin.canopy(overworld)) features.add("canopy");
        if (BasinLayout.rules() != VillageSite.Rules.LEGACY) features.add("towns");
        if (BasinLayout.rules().reborn()) features.add("new_rootbank");
        if (ExpeditionWorldOrigin.heartwood(overworld)) features.add("heartwood");
        if (ExpeditionWorldOrigin.modpack(overworld)) features.add("modpack");
        if (ExpeditionWorldOrigin.fallen(overworld)) features.add("basin_branches");
        String featText = features.isEmpty() ? "none" : String.join(", ", features);
        source.sendSuccess(() -> Component.translatable("command.yggdrasil.info.header", VERSION, originVer, featText), false);

        boolean useTags = BasinLayout.waterRule() == BasinLayout.WaterRule.TAGS;
        var biomeRegistry = overworld.registryAccess().registryOrThrow(Registries.BIOME);
        List<String> moddedWater = new ArrayList<>();
        biomeRegistry.holders().forEach(h -> {
            ResourceLocation id = h.key().location();
            if (!id.getNamespace().equals("minecraft") && !id.getNamespace().equals(MOD_ID)) {
                int w = Worldgen.waterOf(h, useTags);
                if (w > 0) moddedWater.add(id + "(" + w + ")");
            }
        });
        String waterSample = moddedWater.isEmpty() ? "none"
            : String.join(", ", moddedWater.subList(0, Math.min(10, moddedWater.size())))
                + (moddedWater.size() > 10 ? " ..." : "");
        source.sendSuccess(() -> Component.translatable("command.yggdrasil.info.water",
            BasinLayout.waterRule().name(), moddedWater.size(), waterSample), false);

        var structRegistry = overworld.registryAccess().registryOrThrow(Registries.STRUCTURE);
        source.sendSuccess(() -> Component.translatable("command.yggdrasil.info.tag",
            "sink_under_basin", formatStructureTag(structRegistry, SINK_UNDER_BASIN_TAG)), false);
        source.sendSuccess(() -> Component.translatable("command.yggdrasil.info.tag",
            "allowed_in_basin", formatStructureTag(structRegistry, ALLOWED_IN_BASIN_TAG)), false);
        source.sendSuccess(() -> Component.translatable("command.yggdrasil.info.tag",
            "blocked_in_basin", formatStructureTag(structRegistry, BLOCKED_IN_BASIN_TAG)), false);

        var state = overworld.getChunkSource().getGeneratorState();
        List<String> placements = new ArrayList<>();
        structRegistry.getTag(SINK_UNDER_BASIN_TAG).ifPresent(tag -> {
            for (Holder<Structure> h : tag) {
                String id = h.unwrapKey().map(k -> k.location().toString()).orElse("?");
                for (StructurePlacement p : state.getPlacementsForStructure(h)) {
                    String pName = p instanceof ConcentricRingsStructurePlacement ? "concentric_rings"
                        : String.valueOf(BuiltInRegistries.STRUCTURE_PLACEMENT.getKey(p.type()));
                    placements.add(id + " -> " + pName);
                }
            }
        });
        String placementText = placements.isEmpty() ? "none" : String.join(", ", placements);
        source.sendSuccess(() -> Component.translatable("command.yggdrasil.info.placements", placementText), false);

        source.sendSuccess(() -> Component.translatable("command.yggdrasil.info.cache",
            BasinLayout.cacheSize(), CanopyWalk.cacheSize(), Heartwood.cacheSize()), false);

        // Where fallen branches may lie, by look: lets a pack author check modded biomes without walking to them.
        int[] looks = new int[BranchShape.Variant.values().length];
        int branchBiomes = 0;
        var branch = structRegistry.get(ResourceLocation.fromNamespaceAndPath(MOD_ID, "fallen_branch"));
        if (branch != null) {
            for (var biome : branch.biomes()) {
                if (biome.is(NO_FALLEN_BRANCH)) continue;
                branchBiomes++;
                looks[BranchStructure.variantOf(biome).ordinal()]++;
            }
        }
        Object[] counts = {branchBiomes, looks[BranchShape.Variant.TEMPERATE.ordinal()], looks[BranchShape.Variant.SNOWY.ordinal()],
            looks[BranchShape.Variant.ARID.ordinal()], looks[BranchShape.Variant.LUSH.ordinal()], looks[BranchShape.Variant.COASTAL.ordinal()]};
        source.sendSuccess(() -> Component.translatable("command.yggdrasil.info.branches", counts), false);
        return Command.SINGLE_SUCCESS;
    }

    private static String formatStructureTag(net.minecraft.core.Registry<Structure> registry, TagKey<Structure> tagKey) {
        List<String> ids = new ArrayList<>();
        registry.getTag(tagKey).ifPresent(tag -> {
            for (Holder<Structure> h : tag) {
                h.unwrapKey().ifPresent(k -> ids.add(k.location().toString()));
            }
        });
        return ids.isEmpty() ? "none" : String.join(", ", ids);
    }
}
