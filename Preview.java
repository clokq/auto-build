package dev.autobuilder;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;

/** Lightweight in-world preview drawn with client-side particles: bounds, next blocks, supply chest. */
public final class Preview {
    private static int tick;

    private Preview() {}

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null || ++tick % 10 != 0) return;
        Vec3 me = mc.player.position();

        if (Builder.chest != null && me.distanceToSqr(Vec3.atCenterOf(Builder.chest)) < 64 * 64) {
            Vec3 c = Vec3.atCenterOf(Builder.chest);
            mc.level.addParticle(ParticleTypes.HAPPY_VILLAGER, c.x, c.y + 0.9, c.z, 0, 0, 0);
        }
        if (Builder.schematic == null || Builder.origin == null) return;

        BlockPos o = Builder.origin;
        int sx = Builder.schematic.sizeX, sy = Builder.schematic.sizeY, sz = Builder.schematic.sizeZ;
        int budget = 300;
        for (int ex = 0; ex <= 1; ex++) for (int ey = 0; ey <= 1; ey++) {
            budget = edge(mc, me, o.getX() + ex * sx, o.getY() + ey * sy, o.getZ(), 0, 0, 1, sz, budget);
        }
        for (int ex = 0; ex <= 1; ex++) for (int ez = 0; ez <= 1; ez++) {
            budget = edge(mc, me, o.getX() + ex * sx, o.getY(), o.getZ() + ez * sz, 0, 1, 0, sy, budget);
        }
        for (int ey = 0; ey <= 1; ey++) for (int ez = 0; ez <= 1; ez++) {
            budget = edge(mc, me, o.getX(), o.getY() + ey * sy, o.getZ() + ez * sz, 1, 0, 0, sx, budget);
        }

        Iterator<Builder.Target> it = Builder.pending.iterator();
        for (int i = 0; i < 40 && it.hasNext(); i++) {
            Vec3 p = Vec3.atCenterOf(it.next().pos());
            if (me.distanceToSqr(p) < 48 * 48) mc.level.addParticle(ParticleTypes.END_ROD, p.x, p.y, p.z, 0, 0, 0);
        }
    }

    private static int edge(Minecraft mc, Vec3 me, double x, double y, double z, int dx, int dy, int dz, int len, int budget) {
        int step = Math.max(1, len / 24);
        for (int i = 0; i <= len && budget > 0; i += step) {
            double px = x + dx * i, py = y + dy * i, pz = z + dz * i;
            if (me.distanceToSqr(px, py, pz) > 48 * 48) continue;
            mc.level.addParticle(ParticleTypes.ELECTRIC_SPARK, px, py, pz, 0, 0, 0);
            budget--;
        }
        return budget;
    }
}
