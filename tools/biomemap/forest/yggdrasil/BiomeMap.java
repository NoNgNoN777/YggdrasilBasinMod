package forest.yggdrasil;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;
import java.util.List;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.minecraft.SharedConstants;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * Real vanilla biomes around each basin, with the mod's basin drawn on top. Uses Minecraft's own biome source
 * (booted outside the game from the server jar), so the biomes match the game and Chunkbase.
 *   java -cp <mc libs> forest.yggdrasil.BiomeMap SEED OUTDIR COUNT
 * Renders the COUNT basins nearest spawn, one PNG each, plus biomes.json listing what was drawn.
 */
public final class BiomeMap {
    static final int R = 1560, STEP = 4, N = 2 * R / STEP;

    public static void main(String[] args) throws Exception {
        long seed = Long.parseLong(args[0]);
        File out = new File(args[1]);
        int count = Integer.parseInt(args[2]);
        out.mkdirs();
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        var lookup = VanillaRegistries.createLookup();
        var settings = lookup.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        var params = lookup.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD);
        MultiNoiseBiomeSource source = MultiNoiseBiomeSource.createFromPreset(params);
        RandomState random = RandomState.create(settings.value(), lookup.lookupOrThrow(Registries.NOISE), seed);
        Climate.Sampler sampler = random.sampler();
        Map<Integer, String> names = new HashMap<>();
        BasinLayout.Biomes biomes = new BasinLayout.Biomes() {
            @Override public int at(int x, int z) {
                String id = source.getNoiseBiome(x >> 2, 16, z >> 2, sampler).unwrapKey().map(k -> k.location().getPath()).orElse("?");
                int h = id.hashCode();
                names.putIfAbsent(h, id);
                return h;
            }
            // Same rule as the game (Worldgen.biomes), so ridges and sea waterfalls match.
            @Override public int water(int x, int z) {
                return BasinLayout.waterOf(source.getNoiseBiome(x >> 2, 16, z >> 2, sampler).unwrapKey().map(k -> k.location().getPath()).orElse("?"));
            }
        };
        BasinLayout.useBiomes(seed, biomes);

        List<Basin> near = new ArrayList<>();
        for (int gx = -3; gx <= 3; gx++) for (int gz = -3; gz <= 3; gz++) near.add(Basin.cell(seed, gx, gz));
        near.sort(Comparator.comparingDouble(b -> Math.hypot(b.x(), b.z())));
        StringBuilder json = new StringBuilder("[\n");
        for (int k = 0; k < Math.min(count, near.size()); k++) {
            Basin b = near.get(k);
            BasinLayout l = BasinLayout.of(seed, b);
            String file = "biome_" + seed + "_" + b.gridX() + "_" + b.gridZ() + ".png";
            Set<String> seen = render(l, biomes, names, new File(out, file));
            json.append(String.format(Locale.ROOT, "{\"file\":\"%s\",\"seed\":\"%d\",\"x\":%d,\"z\":%d,\"tree\":[%d,%d],\"type\":\"%s\",\"center\":\"%s\",\"style\":\"%s\",\"biomes\":%s}%s%n",
                file, seed, b.x(), b.z(), (int) l.treeX, (int) l.treeZ, l.type, l.center, l.style, quoted(seen), k + 1 < count ? "," : ""));
            System.out.println(file + " " + l.typeName() + " biomes=" + seen);
        }
        json.append("]\n");
        java.nio.file.Files.writeString(new File(out, "biomes_" + seed + ".json").toPath(), json);
    }

    static String quoted(Set<String> s) {
        StringJoiner j = new StringJoiner(",", "[", "]");
        s.forEach(v -> j.add("\"" + v + "\""));
        return j.toString();
    }

    static Set<String> render(BasinLayout L, BasinLayout.Biomes biomes, Map<Integer, String> names, File file) throws Exception {
        Basin b = L.basin;
        int[] bio = new int[N * N], ys = new int[N * N];
        Terrain.Kind[] kinds = new Terrain.Kind[N * N];
        boolean[] water = new boolean[N * N];
        IntStream.range(0, N).parallel().forEach(i -> {
            Terrain.Column c = new Terrain.Column();
            for (int j = 0; j < N; j++) {
                int x = b.x() - R + i * STEP, z = b.z() - R + j * STEP;
                int id = biomes.at(x, z);
                bio[i * N + j] = id;
                String name = names.getOrDefault(id, "");
                Terrain.plan(L, x, z, name.contains("ocean") ? 62 : 70, 63, c);
                ys[i * N + j] = c.y;
                kinds[i * N + j] = c.kind;
                water[i * N + j] = c.water != Terrain.NONE;
            }
        });
        Set<String> seen = new TreeSet<>();
        BufferedImage img = new BufferedImage(N, N, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < N; i++) for (int j = 0; j < N; j++) {
            int k = i * N + j;
            String name = names.getOrDefault(bio[k], "?");
            seen.add(name);
            Color col = biomeColor(name);
            Terrain.Kind kind = kinds[k];
            if (kind != Terrain.Kind.UNTOUCHED) {
                int y = ys[k], yE = i < N - 1 ? ys[k + N] : y, yS = j < N - 1 ? ys[k + 1] : y;
                int drop = Math.max(Math.abs(y - yE), Math.abs(y - yS));
                if (water[k]) col = new Color(45, 120, 230);
                else if (kind == Terrain.Kind.OUTER) col = new Color(150, 145, 135);
                else if (drop >= 3 * STEP) col = L.style == BasinLayout.CliffStyle.TERRACOTTA ? new Color(180, 95, 55) : new Color(140, 140, 140);
                else col = new Color(120, 200, 80);
            }
            img.setRGB(i, j, col.getRGB());
        }
        // basin outline so the edge reads against busy biome colours
        for (int i = 1; i < N - 1; i++) for (int j = 1; j < N - 1; j++) {
            int k = i * N + j;
            boolean in = kinds[k] != Terrain.Kind.UNTOUCHED && kinds[k] != Terrain.Kind.OUTER;
            boolean edge = false;
            for (int d : new int[] {1, -1, N, -N}) {
                boolean o = kinds[k + d] != Terrain.Kind.UNTOUCHED && kinds[k + d] != Terrain.Kind.OUTER;
                if (o != in) edge = true;
            }
            if (edge && in) img.setRGB(i, j, Color.BLACK.getRGB());
        }
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        double s = 1.0 / STEP;
        java.util.function.DoubleUnaryOperator X = v -> (v - b.x() + R) * s, Z = v -> (v - b.z() + R) * s;
        TreeShape t = L.tree();
        g.setColor(new Color(20, 70, 20, 90));
        g.fill(new Ellipse2D.Double(X.applyAsDouble(L.treeX - t.canopyReach), Z.applyAsDouble(L.treeZ - t.canopyReach), 2 * t.canopyReach * s, 2 * t.canopyReach * s));
        g.setColor(new Color(110, 65, 30));
        g.fill(new Ellipse2D.Double(X.applyAsDouble(L.treeX) - 7, Z.applyAsDouble(L.treeZ) - 7, 14, 14));
        g.setStroke(new BasicStroke(3));
        g.setColor(Color.YELLOW);
        for (BasinLayout.Ramp rp : L.ramps) g.draw(new Line2D.Double(X.applyAsDouble(rp.ax()), Z.applyAsDouble(rp.az()), X.applyAsDouble(rp.ax() + rp.dx()), Z.applyAsDouble(rp.az() + rp.dz())));
        for (BasinLayout.Fall f : L.falls) {
            g.setColor(Color.WHITE);
            double r = f.sea() ? 11 : 6;
            g.fill(new Ellipse2D.Double(X.applyAsDouble(f.x()) - r, Z.applyAsDouble(f.z()) - r, 2 * r, 2 * r));
            if (f.sea()) {
                g.setColor(new Color(45, 120, 230));
                g.draw(new Line2D.Double(X.applyAsDouble(f.x()), Z.applyAsDouble(f.z()), X.applyAsDouble(f.x() - f.nx() * L.seaLen), Z.applyAsDouble(f.z() - f.nz() * L.seaLen)));
            }
            g.setColor(new Color(45, 120, 230));
            g.fill(new Ellipse2D.Double(X.applyAsDouble(f.x()) - 3, Z.applyAsDouble(f.z()) - 3, 6, 6));
        }
        g.setColor(Color.RED);
        g.fill(new Ellipse2D.Double(X.applyAsDouble(L.viewX) - 6, Z.applyAsDouble(L.viewZ) - 6, 12, 12));
        g.setColor(Color.WHITE);
        g.fillRect(12, N - 22, (int) (500 * s), 6);
        g.setFont(new Font("SansSerif", Font.BOLD, 14));
        g.drawString("500 blocks", 12, N - 28);
        g.dispose();
        ImageIO.write(img, "png", file);
        return seen;
    }

    /** Colours close to the common biome-map palette (Amidst / Chunkbase). */
    static Color biomeColor(String id) {
        return switch (id) {
            case "ocean" -> new Color(0, 0, 112);
            case "deep_ocean" -> new Color(0, 0, 48);
            case "warm_ocean" -> new Color(0, 0, 172);
            case "lukewarm_ocean" -> new Color(0, 0, 144);
            case "deep_lukewarm_ocean" -> new Color(0, 0, 64);
            case "cold_ocean" -> new Color(32, 32, 112);
            case "deep_cold_ocean" -> new Color(32, 32, 56);
            case "frozen_ocean" -> new Color(112, 112, 214);
            case "deep_frozen_ocean" -> new Color(64, 64, 144);
            case "river" -> new Color(0, 0, 255);
            case "frozen_river" -> new Color(160, 160, 255);
            case "beach" -> new Color(250, 222, 85);
            case "snowy_beach" -> new Color(250, 240, 192);
            case "stony_shore" -> new Color(162, 162, 132);
            case "plains" -> new Color(141, 179, 96);
            case "sunflower_plains" -> new Color(181, 219, 136);
            case "snowy_plains" -> new Color(255, 255, 255);
            case "ice_spikes" -> new Color(180, 220, 220);
            case "desert" -> new Color(250, 148, 24);
            case "swamp" -> new Color(7, 249, 178);
            case "mangrove_swamp" -> new Color(44, 204, 142);
            case "forest" -> new Color(5, 102, 33);
            case "flower_forest" -> new Color(45, 142, 73);
            case "birch_forest" -> new Color(48, 116, 68);
            case "old_growth_birch_forest" -> new Color(88, 156, 108);
            case "dark_forest" -> new Color(64, 81, 26);
            case "taiga" -> new Color(11, 102, 89);
            case "snowy_taiga" -> new Color(49, 85, 74);
            case "old_growth_pine_taiga" -> new Color(89, 102, 81);
            case "old_growth_spruce_taiga" -> new Color(129, 142, 121);
            case "jungle" -> new Color(83, 123, 9);
            case "sparse_jungle" -> new Color(98, 139, 23);
            case "bamboo_jungle" -> new Color(118, 142, 20);
            case "savanna" -> new Color(189, 178, 95);
            case "savanna_plateau" -> new Color(167, 157, 100);
            case "windswept_savanna" -> new Color(229, 218, 135);
            case "badlands" -> new Color(217, 69, 21);
            case "wooded_badlands" -> new Color(176, 151, 101);
            case "eroded_badlands" -> new Color(255, 109, 61);
            case "meadow" -> new Color(96, 164, 69);
            case "cherry_grove" -> new Color(255, 155, 208);
            case "grove" -> new Color(71, 114, 108);
            case "snowy_slopes" -> new Color(196, 196, 196);
            case "frozen_peaks" -> new Color(160, 160, 160);
            case "jagged_peaks" -> new Color(220, 220, 200);
            case "stony_peaks" -> new Color(123, 143, 116);
            case "windswept_hills" -> new Color(96, 96, 96);
            case "windswept_gravelly_hills" -> new Color(136, 136, 136);
            case "windswept_forest" -> new Color(80, 112, 80);
            case "mushroom_fields" -> new Color(255, 0, 255);
            default -> new Color(120, 120, 120);
        };
    }
}
