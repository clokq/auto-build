package dev.autobuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Loads Sponge (.schem) and Litematica (.litematic) files into a flat list of relative block states. */
public final class Schematic {
    public record Entry(BlockPos pos, BlockState state) {}

    public final String name;
    public final List<Entry> blocks = new ArrayList<>();
    public int sizeX, sizeY, sizeZ;

    private Schematic(String name) { this.name = name; }

    public static Schematic load(Path path) throws IOException {
        CompoundTag root;
        try (InputStream in = Files.newInputStream(path)) {
            root = NbtIo.readCompressed(in, NbtAccounter.unlimitedHeap());
        }
        Schematic s = new Schematic(path.getFileName().toString());
        if (s.name.toLowerCase().endsWith(".litematic")) s.readLitematic(root);
        else s.readSponge(root);
        s.finish();
        return s;
    }

    private void readSponge(CompoundTag root) throws IOException {
        CompoundTag s = root.contains("Schematic") ? root.getCompoundOrEmpty("Schematic") : root;
        int w = s.getShortOr("Width", (short) 0) & 0xFFFF;
        int h = s.getShortOr("Height", (short) 0) & 0xFFFF;
        int l = s.getShortOr("Length", (short) 0) & 0xFFFF;
        CompoundTag pal;
        byte[] data;
        if (s.contains("Blocks")) {
            CompoundTag b = s.getCompoundOrEmpty("Blocks");
            pal = b.getCompoundOrEmpty("Palette");
            data = b.getByteArray("Data").orElse(new byte[0]);
        } else {
            pal = s.getCompoundOrEmpty("Palette");
            data = s.getByteArray("BlockData").orElse(new byte[0]);
        }
        if (w == 0 || h == 0 || l == 0 || pal.isEmpty()) throw new IOException("Not a valid Sponge schematic");

        int max = 0;
        for (String k : pal.keySet()) max = Math.max(max, pal.getIntOr(k, 0));
        BlockState[] states = new BlockState[max + 1];
        for (String k : pal.keySet()) states[pal.getIntOr(k, 0)] = parseState(k);

        int idx = 0, i = 0;
        while (i < data.length && idx < w * h * l) {
            int value = 0, shift = 0;
            byte b;
            do {
                b = data[i++];
                value |= (b & 0x7F) << shift;
                shift += 7;
            } while ((b & 0x80) != 0 && i < data.length);
            BlockState st = value < states.length ? states[value] : null;
            if (st != null && !st.isAir()) {
                int x = idx % w, z = (idx / w) % l, y = idx / (w * l);
                blocks.add(new Entry(new BlockPos(x, y, z), st));
            }
            idx++;
        }
    }

    private void readLitematic(CompoundTag root) throws IOException {
        CompoundTag regions = root.getCompoundOrEmpty("Regions");
        if (regions.isEmpty()) throw new IOException("Not a valid litematic");
        for (String key : regions.keySet()) {
            CompoundTag r = regions.getCompoundOrEmpty(key);
            CompoundTag p = r.getCompoundOrEmpty("Position"), sz = r.getCompoundOrEmpty("Size");
            int px = p.getIntOr("x", 0), py = p.getIntOr("y", 0), pz = p.getIntOr("z", 0);
            int sx = sz.getIntOr("x", 0), sy = sz.getIntOr("y", 0), sz2 = sz.getIntOr("z", 0);
            int ax = Math.abs(sx), ay = Math.abs(sy), az = Math.abs(sz2);
            ListTag palList = r.getListOrEmpty("BlockStatePalette");
            BlockState[] palette = new BlockState[palList.size()];
            for (int i = 0; i < palette.length; i++) palette[i] = parseState(stateString(palList.getCompoundOrEmpty(i)));
            long[] arr = r.getLongArray("BlockStates").orElse(new long[0]);
            int bits = Math.max(2, 32 - Integer.numberOfLeadingZeros(Math.max(1, palette.length - 1)));
            long mask = (1L << bits) - 1;
            for (int y = 0; y < ay; y++) for (int z = 0; z < az; z++) for (int x = 0; x < ax; x++) {
                long index = ((long) y * az + z) * ax + x;
                long startBit = index * bits;
                int si = (int) (startBit >> 6), ei = (int) (((index + 1) * bits - 1) >> 6), off = (int) (startBit & 63);
                if (si >= arr.length) continue;
                int v = (int) (si == ei ? (arr[si] >>> off) & mask
                        : ((arr[si] >>> off) | (arr[ei] << (64 - off))) & mask);
                if (v >= palette.length || palette[v] == null || palette[v].isAir()) continue;
                int wx = px + (sx < 0 ? x + sx + 1 : x);
                int wy = py + (sy < 0 ? y + sy + 1 : y);
                int wz = pz + (sz2 < 0 ? z + sz2 + 1 : z);
                blocks.add(new Entry(new BlockPos(wx, wy, wz), palette[v]));
            }
        }
    }

    private void finish() throws IOException {
        if (blocks.isEmpty()) throw new IOException("Schematic contains no blocks");
        int mx = Integer.MAX_VALUE, my = mx, mz = mx, Mx = Integer.MIN_VALUE, My = Mx, Mz = Mx;
        for (Entry e : blocks) {
            mx = Math.min(mx, e.pos.getX()); my = Math.min(my, e.pos.getY()); mz = Math.min(mz, e.pos.getZ());
            Mx = Math.max(Mx, e.pos.getX()); My = Math.max(My, e.pos.getY()); Mz = Math.max(Mz, e.pos.getZ());
        }
        final int fx = mx, fy = my, fz = mz;
        blocks.replaceAll(e -> new Entry(e.pos.offset(-fx, -fy, -fz), e.state));
        sizeX = Mx - mx + 1; sizeY = My - my + 1; sizeZ = Mz - mz + 1;
    }

    private static String stateString(CompoundTag c) {
        StringBuilder sb = new StringBuilder(c.getStringOr("Name", "minecraft:air"));
        CompoundTag props = c.getCompoundOrEmpty("Properties");
        if (!props.isEmpty()) {
            sb.append('[');
            boolean first = true;
            for (String k : props.keySet()) {
                if (!first) sb.append(',');
                sb.append(k).append('=').append(props.getStringOr(k, ""));
                first = false;
            }
            sb.append(']');
        }
        return sb.toString();
    }

    public static BlockState parseState(String s) {
        String name = s;
        String props = null;
        int br = s.indexOf('[');
        if (br >= 0) { name = s.substring(0, br); props = s.substring(br + 1, s.length() - 1); }
        Block block = BuiltInRegistries.BLOCK.getValue(Identifier.parse(name));
        BlockState state = block.defaultBlockState();
        if (props != null && !props.isEmpty()) {
            for (String kv : props.split(",")) {
                String[] p = kv.split("=", 2);
                if (p.length != 2) continue;
                Property<?> prop = block.getStateDefinition().getProperty(p[0]);
                if (prop != null) state = apply(state, prop, p[1]);
            }
        }
        return state;
    }

    private static <T extends Comparable<T>> BlockState apply(BlockState s, Property<T> p, String v) {
        return p.getValue(v).map(x -> s.setValue(p, x)).orElse(s);
    }
}
