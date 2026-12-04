package com.hackatoa.mobhighlighter.client;

import com.mojang.blaze3d.platform.InputConstants;
import org.jspecify.annotations.Nullable;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.CommonColors;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.EntityHitResult;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;


public class MobHighlighterClient implements ClientModInitializer {

    private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath("mob_highlighter", "category")
    );

    public static final KeyMapping SELECT_KEY = KeyMappingHelper.registerKeyMapping(
            new KeyMapping(
                    "key.mob_highlighter.select",
                    InputConstants.Type.KEYBOARD,
                    InputConstants.KEY_H,
                    CATEGORY
            )
    );

    // Opt-in: unbound by default so existing behaviour is unchanged. Players can bind it
    // in Controls to hide/show the tracker HUD while keeping the glow highlight active.
    public static final KeyMapping TOGGLE_HUD_KEY = KeyMappingHelper.registerKeyMapping(
            new KeyMapping(
                    "key.mob_highlighter.toggle_hud",
                    InputConstants.Type.KEYBOARD,
                    InputConstants.UNKNOWN.getValue(),
                    CATEGORY
            )
    );

    // Opt-in: unbound by default. Reports distance + compass direction to the nearest
    // tracked mob in chat, for when the glow is off-screen or behind you.
    public static final KeyMapping LOCATE_KEY = KeyMappingHelper.registerKeyMapping(
            new KeyMapping(
                    "key.mob_highlighter.locate",
                    InputConstants.Type.KEYBOARD,
                    InputConstants.UNKNOWN.getValue(),
                    CATEGORY
            )
    );

    private static final String[] COMPASS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    private boolean hudVisible = true;

    @Override
    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
        HudElementRegistry.attachElementAfter(
                VanillaHudElements.BOSS_BAR,
                Identifier.fromNamespaceAndPath("mob_highlighter", "tracker_hud"),
                this::renderHud
        );
    }

    // Nearby-entity count for the HUD, refreshed once per game tick (20/s) instead of
    // every render frame, since frame rates can run well above tick rate and the HUD
    // text doesn't need sub-tick precision.
    private int cachedNearbyCount = 0;

    // Localized display name for the selected entity type, cached so renderHud (called
    // every frame) doesn't re-run a Component.translatable(...).getString() lookup on
    // every single frame while tracking is active. Only recomputed when the selection
    // actually changes.
    @Nullable
    private EntityType<?> cachedNameType = null;
    private String cachedName = "";

    // Cached HUD text string and width to avoid recreating strings and measuring text
    // on every frame. Regenerated only when cachedNearbyCount or selected entity changes.
    private String cachedHudText = "";
    private int cachedHudTextWidth = 0;
    private int cachedHudCount = -1;

    private void onTick(Minecraft client) {
        if (client.player == null) return;

        while (SELECT_KEY.consumeClick()) {
            if (client.hitResult instanceof EntityHitResult hit) {
                Entity entity = hit.getEntity();
                EntityType<?> prev = MobHighlightManager.INSTANCE.getSelectedType();
                MobHighlightManager.INSTANCE.toggleType(entity.getType());
                EntityType<?> next = MobHighlightManager.INSTANCE.getSelectedType();

                if (next != null) {
                    client.player.sendSystemMessage(
                            Component.translatable("msg.mob_highlighter.tracking",
                                    Component.translatable(entity.getType().getDescriptionId()))
                    );
                } else {
                    client.player.sendSystemMessage(
                            Component.translatable("msg.mob_highlighter.cleared")
                    );
                }
            } else {
                if (MobHighlightManager.INSTANCE.getSelectedType() != null) {
                    MobHighlightManager.INSTANCE.clearSelection();
                    client.player.sendSystemMessage(
                            Component.translatable("msg.mob_highlighter.cleared")
                    );
                } else {
                    client.player.sendSystemMessage(
                            Component.translatable("msg.mob_highlighter.no_target")
                    );
                }
            }
        }

        while (TOGGLE_HUD_KEY.consumeClick()) {
            hudVisible = !hudVisible;
            client.player.sendSystemMessage(Component.translatable(hudVisible
                    ? "msg.mob_highlighter.hud_shown"
                    : "msg.mob_highlighter.hud_hidden"));
        }

        while (LOCATE_KEY.consumeClick()) {
            locateNearest(client);
        }

        updateNearbyCount(client);
    }

    private void locateNearest(Minecraft client) {
        EntityType<?> selected = MobHighlightManager.INSTANCE.getSelectedType();
        if (selected == null || client.level == null || client.player == null) {
            if (client.player != null) {
                client.player.sendSystemMessage(Component.translatable("msg.mob_highlighter.no_target"));
            }
            return;
        }

        Entity nearest = null;
        double nearestSq = (double) MobHighlightManager.RANGE * MobHighlightManager.RANGE;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity.isAlive() && entity.getType() == selected) {
                double d = entity.distanceToSqr(client.player);
                if (d <= nearestSq) {
                    nearestSq = d;
                    nearest = entity;
                }
            }
        }

        Component name = Component.translatable(selected.getDescriptionId());
        if (nearest == null) {
            client.player.sendSystemMessage(Component.translatable(
                    "msg.mob_highlighter.locate_none", name, MobHighlightManager.RANGE));
            return;
        }

        double dx = nearest.getX() - client.player.getX();
        double dz = nearest.getZ() - client.player.getZ();
        client.player.sendSystemMessage(Component.translatable(
                "msg.mob_highlighter.locate",
                name,
                (int) Math.round(Math.sqrt(nearestSq)),
                compassDirection(dx, dz),
                nearest.getBlockX(), nearest.getBlockY(), nearest.getBlockZ()));
    }

    // Minecraft axes: +X is east, -Z is north. Returns an 8-point bearing.
    static String compassDirection(double dx, double dz) {
        double deg = Math.toDegrees(Math.atan2(dx, -dz));
        int idx = (int) Math.round(((deg % 360) + 360) % 360 / 45.0) % 8;
        return COMPASS[idx];
    }

    private void updateNearbyCount(Minecraft client) {
        EntityType<?> selected = MobHighlightManager.INSTANCE.getSelectedType();
        if (selected == null || client.level == null || client.player == null) {
            cachedNearbyCount = 0;
            return;
        }

        int count = 0;
        double rangeSq = (double) MobHighlightManager.RANGE * MobHighlightManager.RANGE;
        for (Entity entity : client.level.entitiesForRendering()) {
            if (entity.isAlive() && entity.getType() == selected
                    && entity.distanceToSqr(client.player) <= rangeSq) {
                count++;
            }
        }
        cachedNearbyCount = count;
    }

    private void renderHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        EntityType<?> selected = MobHighlightManager.INSTANCE.getSelectedType();
        if (selected == null || !hudVisible) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.player == null || mc.gui.hud.isHidden()) return;

        if (selected != cachedNameType) {
            cachedNameType = selected;
            cachedName = Component.translatable(selected.getDescriptionId()).getString();
            cachedHudCount = -1;
        }

        if (cachedNearbyCount != cachedHudCount) {
            cachedHudCount = cachedNearbyCount;
            String countText = cachedNearbyCount > 0
                    ? String.valueOf(cachedNearbyCount)
                    : "0";
            cachedHudText = cachedName + ": " + countText + "  (within " + MobHighlightManager.RANGE + "m)";
            cachedHudTextWidth = mc.font.width(cachedHudText);
        }

        int x = (graphics.guiWidth() - cachedHudTextWidth) / 2;
        int y = graphics.guiHeight() - 55;
        int color = cachedNearbyCount > 0 ? CommonColors.WHITE : CommonColors.LIGHT_GRAY;

        graphics.fill(x - 4, y - 3, x + cachedHudTextWidth + 4, y + 11, 0x88000000);
        graphics.text(mc.font, cachedHudText, x, y, color);
    }
}
