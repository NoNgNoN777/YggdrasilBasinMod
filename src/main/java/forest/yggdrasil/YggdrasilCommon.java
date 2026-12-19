package forest.yggdrasil;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import java.util.Locale;
import java.util.function.Supplier;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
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

    private static volatile Supplier<? extends Block> leaves;
    private static volatile Supplier<? extends Block> wood;
    private static volatile Supplier<? extends Block> strippedWood;
    private static volatile Supplier<? extends Block> planks;
    private static volatile Supplier<? extends Block> stairs;
    private static volatile Supplier<? extends Item> rootKey;
    private static volatile Supplier<StructurePlacementType<BasinVillagePlacement>> villagePlacement;
    private static volatile Supplier<StructureProcessorType<SwapBlockProcessor>> swapBlocks;

    private YggdrasilCommon() {}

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
        BasinLayout.useVillages(level.getServer().getWorldData().worldGenOptions().generateStructures());
        BasinLayout.useBiomes(level.getSeed(), Worldgen.biomes(Worldgen.overworld.getBiomeSource(), level.getChunkSource().randomState()));
    }

    /** Called by the loader adapter when a ServerLevel unloads. */
    public static void onLevelUnloaded(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) return;
        ExpeditionWorldOrigin.unloaded(level);
        if (Worldgen.overworld == level.getChunkSource().getGenerator()) {
            Worldgen.overworld = null;
        }
        BasinLayout.clearWorldContext();
        CanopyWalk.clearCache();
        Heartwood.clearCache();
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
            })));
    }
}
