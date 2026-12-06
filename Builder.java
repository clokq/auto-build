package dev.autobuilder;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Build state machine. Uses only ordinary block placement and chest clicks, within normal reach. */
public final class Builder {
    public record Target(BlockPos pos, BlockState state) {}

    public static final double REACH = 4.5;

    public static Schematic schematic;
    public static BlockPos origin;
    public static BlockPos chest;
    public static boolean running;
    public static int speed = 4; // blocks per second
    public static String status = "Idle";
    public static int total, done;
    /** Set while this mod itself is clicking, so the axe-selection hook ignores it. */
    public static boolean internalClick;

    public static final LinkedList<Target> pending = new LinkedList<>();
    private static final Map<BlockPos, Integer> lastTry = new HashMap<>();
    private static double acc;
    private static int tickCounter;
    private static int lastReportedTenth = -1;
    private static boolean restocking;
    private static int restockTicks, restockCooldown;
    private static Set<Item> restockNeeds = new HashSet<>();

    private Builder() {}

    public static void prepare() {
        pending.clear();
        lastTry.clear();
        lastReportedTenth = -1;
        if (schematic == null || origin == null) return;
        List<Target> list = new ArrayList<>();
        for (Schematic.Entry e : schematic.blocks) list.add(new Target(origin.offset(e.pos()), e.state()));
        list.sort(Comparator.comparingInt((Target t) -> t.pos().getY())
                .thenComparingInt(t -> t.pos().getX()).thenComparingInt(t -> t.pos().getZ()));
        pending.addAll(list);
        total = list.size();
        done = 0;
    }

    public static void cancel() {
        running = false;
        restocking = false;
        pending.clear();
        status = "Cancelled";
    }

    public static void toggle() {
        if (schematic == null || origin == null) { status = "Pick a schematic and set the origin first"; return; }
        if (pending.isEmpty()) prepare();
        running = !running;
        status = running ? "Building" : "Paused";
    }

    public static void tick(Minecraft mc) {
        tickCounter++;
        if (!running || mc.player == null || mc.level == null || mc.gameMode == null) return;
        if (restockCooldown > 0) restockCooldown--;
        if (restocking) { handleRestock(mc); return; }
        acc += speed / 20.0;
        while (acc >= 1) {
            if (!placeOne(mc)) { acc = 0; break; }
            acc -= 1;
        }
        int tenth = total == 0 ? 0 : done * 10 / total;
        if (tenth != lastReportedTenth && running) {
            lastReportedTenth = tenth;
            mc.player.sendSystemMessage(Component.literal("[AutoBuilder] " + (tenth * 10) + "% (" + done + "/" + total + ")"));
        }
    }

    private static boolean placeOne(Minecraft mc) {
        LocalPlayer p = mc.player;
        Vec3 eye = p.getEyePosition();
        Set<Item> missing = new HashSet<>();
        boolean outOfReach = false, unsupported = false;
        int scanned = 0;
        Iterator<Target> it = pending.iterator();
        while (it.hasNext() && scanned++ < 6000) {
            Target t = it.next();
            BlockState cur = mc.level.getBlockState(t.pos());
            if (cur.getBlock() == t.state().getBlock()) { it.remove(); done++; continue; }
            if (!cur.canBeReplaced()) continue; // something else is in the way
            if (lastTry.getOrDefault(t.pos(), -100) > tickCounter - 10) continue;
            if (eye.distanceToSqr(Vec3.atCenterOf(t.pos())) > REACH * REACH) { outOfReach = true; continue; }
            BlockHitResult hit = findSupport(mc, t);
            if (hit == null) { unsupported = true; continue; }
            Item item = t.state().getBlock().asItem();
            if (item == Items.AIR) { it.remove(); done++; continue; } // not placeable as an item (e.g. fluids)
            if (!equip(mc, item)) { missing.add(item); continue; }
            internalClick = true;
            try { mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, hit); } finally { internalClick = false; }
            p.swing(InteractionHand.MAIN_HAND);
            lastTry.put(t.pos(), tickCounter);
            status = "Building (" + done + "/" + total + ")";
            return true;
        }
        if (pending.isEmpty()) {
            running = false;
            status = "Finished!";
            p.sendSystemMessage(Component.literal("[AutoBuilder] Finished!"));
            return false;
        }
        if (!missing.isEmpty() && !p.isCreative()) {
            startRestock(mc, missing);
        } else if (outOfReach) {
            status = "Move closer to the unfinished area";
        } else if (unsupported) {
            status = "Waiting for supporting blocks";
        } else {
            status = "Waiting (" + done + "/" + total + ")";
        }
        return false;
    }

    private static BlockHitResult findSupport(Minecraft mc, Target t) {
        Direction best = null;
        boolean wantAxis = t.state().hasProperty(BlockStateProperties.AXIS);
        for (Direction d : Direction.values()) {
            BlockPos n = t.pos().relative(d);
            BlockState ns = mc.level.getBlockState(n);
            if (ns.canBeReplaced() || !ns.getFluidState().isEmpty()) continue;
            if (best == null) best = d;
            if (wantAxis && d.getAxis() == t.state().getValue(BlockStateProperties.AXIS)) { best = d; break; }
        }
        if (best == null) return null;
        BlockPos n = t.pos().relative(best);
        Direction side = best.getOpposite();
        Vec3 hit = Vec3.atCenterOf(n).add(side.getStepX() * 0.5, side.getStepY() * 0.5, side.getStepZ() * 0.5);
        return new BlockHitResult(hit, side, n, false);
    }

    private static boolean equip(Minecraft mc, Item item) {
        LocalPlayer p = mc.player;
        var inv = p.getInventory();
        for (int i = 0; i < 9; i++) if (inv.getItem(i).is(item)) { inv.setSelectedSlot(i); return true; }
        for (int i = 9; i < 36; i++) {
            if (inv.getItem(i).is(item)) {
                mc.gameMode.handleContainerInput(0, i, inv.getSelectedSlot(), ContainerInput.SWAP, p);
                return true;
            }
        }
        if (p.isCreative()) {
            mc.gameMode.handleCreativeModeItemAdd(new ItemStack(item, 64), 36 + inv.getSelectedSlot());
            return true;
        }
        return false;
    }

    private static void startRestock(Minecraft mc, Set<Item> missing) {
        String names = missing.stream().limit(3).map(i -> i.getName().getString()).reduce((a, b) -> a + ", " + b).orElse("");
        if (chest == null) { status = "Out of: " + names + " (no chest selected)"; return; }
        if (restockCooldown > 0) { status = "Out of: " + names + " (chest may be empty)"; return; }
        if (mc.player.getEyePosition().distanceToSqr(Vec3.atCenterOf(chest)) > REACH * REACH) {
            status = "Out of: " + names + " - move within reach of the chest";
            return;
        }
        restockNeeds = new HashSet<>(missing);
        restocking = true;
        restockTicks = 0;
        status = "Restocking from chest";
        internalClick = true;
        try {
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(chest), Direction.UP, chest, false));
        } finally { internalClick = false; }
    }

    private static void handleRestock(Minecraft mc) {
        restockTicks++;
        var menu = mc.player.containerMenu;
        if (menu instanceof ChestMenu c) {
            if (restockTicks < 3) return; // let the contents sync
            int n = c.getRowCount() * 9;
            for (int i = 0; i < n; i++) {
                ItemStack s = c.getSlot(i).getItem();
                if (!s.isEmpty() && restockNeeds.contains(s.getItem())) {
                    mc.gameMode.handleContainerInput(c.containerId, i, 0, ContainerInput.QUICK_MOVE, mc.player);
                }
            }
            mc.player.closeContainer();
            restocking = false;
            restockCooldown = 60;
        } else if (restockTicks > 40) {
            restocking = false;
            restockCooldown = 60;
            status = "Could not open the chest";
        }
    }
}
