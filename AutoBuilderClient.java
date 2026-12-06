package dev.autobuilder;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;

public final class AutoBuilderClient implements ClientModInitializer {
    private static KeyMapping menuKey;

    private static boolean freed;

    /** Vanilla binds 9 to hotbar slot 9, which would also fire. Unbind it once so 9 only opens the menu. */
    private static void freeNineKey(net.minecraft.client.Minecraft mc) {
        if (freed || mc.options == null) return;
        freed = true;
        var slot9 = mc.options.keyHotbarSlots[8];
        if (slot9.isDefault()) {
            slot9.setKey(InputConstants.UNKNOWN);
            KeyMapping.resetMapping();
            mc.options.save();
        }
    }

    @Override
    public void onInitializeClient() {
        // Hotbar slot 9 is unbound on first tick (see freeNineKey) so the 9 key only opens the menu.
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("autobuilder", "main"));
        menuKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.autobuilder.menu", InputConstants.Type.KEYSYM, InputConstants.KEY_9, category));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            freeNineKey(mc);
            while (menuKey.consumeClick()) {
                if (mc.player != null && mc.gui.screen() == null) mc.gui.setScreen(new BuilderScreen());
            }
            Builder.tick(mc);
            Preview.tick(mc);
        });

        // Right-click a chest/barrel while holding an axe to select it as the supply chest.
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (!level.isClientSide() || Builder.internalClick) return InteractionResult.PASS;
            if (!player.getItemInHand(hand).is(ItemTags.AXES)) return InteractionResult.PASS;
            Block b = level.getBlockState(hit.getBlockPos()).getBlock();
            if (!(b instanceof ChestBlock) && !(b instanceof BarrelBlock)) return InteractionResult.PASS;
            Builder.chest = hit.getBlockPos().immutable();
            player.sendSystemMessage(Component.literal("[AutoBuilder] Supply chest set: " + Builder.chest.toShortString()));
            return InteractionResult.SUCCESS;
        });
    }
}
