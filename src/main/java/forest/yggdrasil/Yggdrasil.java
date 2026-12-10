package forest.yggdrasil;

import com.mojang.brigadier.Command;
import java.util.Locale;
import net.neoforged.bus.api.IEventBus;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureProcessorType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.level.LevelEvent;

@Mod("yggdrasil")
public final class Yggdrasil {
    /** Mod version; generated from gradle.properties (single source of truth with META-INF/neoforge.mods.toml). */
    static final String VERSION = ModVersion.VALUE;

    static final DeferredRegister.Blocks BLOCKS =
        DeferredRegister.createBlocks("yggdrasil");
    static final DeferredBlock<SunLeaves> LEAVES = BLOCKS.registerBlock(
        "yggdrasil_leaves", SunLeaves::new, BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_LEAVES));
    private static final DeferredRegister.Items ITEMS =
        DeferredRegister.createItems("yggdrasil");
    static { ITEMS.registerSimpleBlockItem(LEAVES); }

    private static final DeferredRegister<StructurePlacementType<?>> PLACEMENTS =
        DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, "yggdrasil");
    static final DeferredHolder<StructurePlacementType<?>, StructurePlacementType<BasinVillagePlacement>> VILLAGE_PLACEMENT =
        PLACEMENTS.register("basin_village", () -> () -> BasinVillagePlacement.CODEC);

    private static final DeferredRegister<StructureProcessorType<?>> PROCESSORS =
        DeferredRegister.create(Registries.STRUCTURE_PROCESSOR, "yggdrasil");
    static final DeferredHolder<StructureProcessorType<?>, StructureProcessorType<SwapBlockProcessor>> SWAP_BLOCKS =
        PROCESSORS.register("swap_blocks", () -> () -> SwapBlockProcessor.CODEC);

    public Yggdrasil(IEventBus bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        PLACEMENTS.register(bus);
        PROCESSORS.register(bus);
        NeoForge.EVENT_BUS.addListener(ExpeditionMap::trades);
        NeoForge.EVENT_BUS.addListener(ExpeditionWorldOrigin::initialSpawn);
        NeoForge.EVENT_BUS.addListener(ExpeditionWorldOrigin::unloaded);
        NeoForge.EVENT_BUS.addListener(Yggdrasil::commands);
        NeoForge.EVENT_BUS.addListener(Yggdrasil::levelLoaded);
    }

    private static void levelLoaded(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD) {
            ExpeditionWorldOrigin.loaded(level);
            Worldgen.overworldSeed = level.getSeed();
            Worldgen.overworld = level.getChunkSource().getGenerator();
            BasinLayout.useVillages(level.getServer().getWorldData().worldGenOptions().generateStructures());
            BasinLayout.useBiomes(level.getSeed(), Worldgen.biomes(Worldgen.overworld.getBiomeSource(), level.getChunkSource().randomState()));
        }
    }

    private static void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("yggdrasil")
            .requires(source -> source.hasPermission(2))
            .then(Commands.literal("locate").executes(ctx -> {
            var source = ctx.getSource();
            if (source.getLevel().dimension() != Level.OVERWORLD) {
                source.sendFailure(Component.literal("Yggdrasil grows in the Overworld."));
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
                source.sendSuccess(() -> Component.literal("Rootbank " + village.size.name().toLowerCase(java.util.Locale.ROOT) + " town: X " + (int) village.x + "  Y " + (village.padY + 1)
                    + "  Z " + (int) village.z + (village.dock == null ? "" : "   |   Dock: X " + village.dock.x() + "  Z " + village.dock.z())), false);
            int[] bridge = layout.bridgeAt();
            if (bridge != null)
                source.sendSuccess(() -> Component.literal("Fallen limb across the creek: X " + bridge[0] + "  Z " + bridge[1]), false);
            return Command.SINGLE_SUCCESS;
        })));
    }
}
