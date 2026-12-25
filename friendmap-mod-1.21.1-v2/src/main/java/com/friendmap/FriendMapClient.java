package com.friendmap;

import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.DimensionRenderingRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.*;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.world.World;
import org.joml.Matrix4f;

import java.util.Random;

public class FriendMapClient implements ClientModInitializer {

    private static final Identifier SKY_TEXTURE = Identifier.of("friendmap", "textures/sky.png");
    private static final Identifier SCREAMER_TEXTURE = Identifier.of("friendmap", "textures/screamer.png");

    private static final Random RANDOM = new Random();

    // Таймери (20 тіків = 1 секунда)
    private static int playTicks = 0;
    private static final int SKY_FADE_START = 2400;    // 2:00 — небо починає з'являтися
    private static final int SKY_FADE_DURATION = 1200; // 1:00 — до 3:00 небо стає 100% видимим

    private static float skyAlpha = 0.0f;
    private static int screamerTicksLeft = 0;
    private static int nextScreamerCooldown = -1;      // Перший скрімер після 3-ї хвилини
    private static int nextCreeperHissCooldown = 1400; // Перше шипіння кріпера через ~70 сек

    @Override
    public void onInitializeClient() {
        // 1. Поступова поява фотки на небі
        DimensionRenderingRegistry.registerSkyRenderer(World.OVERWORLD, context -> {
            if (skyAlpha > 0.01f) {
                renderPhotoSky(context.matrixStack(), skyAlpha);
            }
        });

        // 2. Логіка таймерів, шипіння кріпера, розвороту та скрімера
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.world == null || client.isPaused()) {
                return;
            }

            playTicks++;

            // Випадкове шипіння кріпера (параноя)
            if (nextCreeperHissCooldown > 0) {
                nextCreeperHissCooldown--;
                if (nextCreeperHissCooldown == 0) {
                    client.player.playSound(SoundEvents.ENTITY_CREEPER_PRIMED, 1.0f, 0.5f);
                    // Наступне шипіння через 35–80 секунд
                    nextCreeperHissCooldown = 700 + RANDOM.nextInt(900);
                }
            }

            // Плавна поява неба між 2:00 і 3:00
            if (playTicks >= SKY_FADE_START) {
                float progress = (float) (playTicks - SKY_FADE_START) / (float) SKY_FADE_DURATION;
                skyAlpha = MathHelper.clamp(progress, 0.0f, 1.0f);
            }

            // Після 3:00 (коли небо повністю з'явилось) запускаємо таймер скрімера
            if (skyAlpha >= 1.0f && nextScreamerCooldown == -1) {
                // Скрімер вилетить через 15–45 секунд після 3-ї хвилини (на 3:15–3:45)
                nextScreamerCooldown = 300 + RANDOM.nextInt(600);
            }

            if (screamerTicksLeft > 0) {
                screamerTicksLeft--;
            } else if (nextScreamerCooldown > 0) {
                nextScreamerCooldown--;
                if (nextScreamerCooldown == 0) {
                    // Запускаємо скрімер на 1.5 секунди (30 тіків)
                    screamerTicksLeft = 30;
                    // Наступний скрімер через 60–150 секунд
                    nextScreamerCooldown = 1200 + RANDOM.nextInt(1800);

                    // Різкий розворот камери на 180 градусів
                    client.player.setYaw(client.player.getYaw() + 180.0f);

                    // Гучний крик
                    client.player.playSound(SoundEvents.ENTITY_ENDERMAN_SCREAM, 3.0f, 0.45f);
                    client.player.playSound(SoundEvents.ENTITY_GHAST_SCREAM, 2.5f, 0.6f);
                }
            }
        });

        // 3. Мінімапа + скрімер поверх екрана
        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || client.world == null || client.options.hudHidden) {
                return;
            }

            renderFriendMinimap(drawContext, client);

            if (screamerTicksLeft > 0) {
                int width = client.getWindow().getScaledWidth();
                int height = client.getWindow().getScaledHeight();

                int shakeX = RANDOM.nextInt(24) - 12;
                int shakeY = RANDOM.nextInt(24) - 12;

                RenderSystem.enableBlend();
                drawContext.drawTexture(SCREAMER_TEXTURE, shakeX, shakeY, 0, 0, width, height, width, height);
                RenderSystem.disableBlend();
            }
        });
    }

    private void renderFriendMinimap(DrawContext ctx, MinecraftClient client) {
        int mapSize = 84;
        int margin = 10;
        int screenWidth = client.getWindow().getScaledWidth();
        int x0 = screenWidth - mapSize - margin;
        int y0 = margin;
        int centerX = x0 + mapSize / 2;
        int centerY = y0 + mapSize / 2;

        ctx.fill(x0 - 2, y0 - 2, x0 + mapSize + 2, y0 + mapSize + 2, 0xCC111111);
        ctx.fill(x0, y0, x0 + mapSize, y0 + mapSize, 0xAA1E2B1E);

        ctx.fill(centerX, y0, centerX + 1, y0 + mapSize, 0x44FFFFFF);
        ctx.fill(x0, centerY, x0 + mapSize, centerY + 1, 0x44FFFFFF);

        ctx.drawTextWithShadow(client.textRenderer, "N", centerX - 3, y0 + 2, 0xFFCCCCCC);

        double myX = client.player.getX();
        double myZ = client.player.getZ();
        double scale = 0.5;
        int maxRadius = (mapSize / 2) - 4;

        for (AbstractClientPlayerEntity other : client.world.getPlayers()) {
            if (other == client.player) continue;

            double dx = (other.getX() - myX) * scale;
            double dz = (other.getZ() - myZ) * scale;

            int px = centerX + (int) MathHelper.clamp(dx, -maxRadius, maxRadius);
            int py = centerY + (int) MathHelper.clamp(dz, -maxRadius, maxRadius);

            ctx.fill(px - 2, py - 2, px + 3, py + 3, 0xFF00FF66);
            String name = other.getName().getString();
            ctx.drawTextWithShadow(client.textRenderer, name, px - client.textRenderer.getWidth(name) / 2, py - 10, 0xFF00FF66);
        }

        ctx.fill(centerX - 2, centerY - 2, centerX + 3, centerY + 3, 0xFFFFFFFF);

        String coords = String.format("%d, %d, %d", (int) myX, (int) client.player.getY(), (int) myZ);
        int textW = client.textRenderer.getWidth(coords);
        ctx.drawTextWithShadow(client.textRenderer, coords, centerX - textW / 2, y0 + mapSize + 4, 0xFFE0E0E0);
    }

    private void renderPhotoSky(MatrixStack matrices, float alpha) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionTexProgram);
        RenderSystem.setShaderTexture(0, SKY_TEXTURE);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);

        Tessellator tessellator = Tessellator.getInstance();

        for (int i = 0; i < 6; i++) {
            matrices.push();
            if (i == 1) matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(90.0F));
            if (i == 2) matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(-90.0F));
            if (i == 3) matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(180.0F));
            if (i == 4) matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(90.0F));
            if (i == 5) matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(-90.0F));

            Matrix4f matrix = matrices.peek().getPositionMatrix();
            BufferBuilder buffer = tessellator.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);

            buffer.vertex(matrix, -100.0F, -100.0F, -100.0F).texture(0.0F, 0.0F);
            buffer.vertex(matrix, -100.0F, -100.0F, 100.0F).texture(0.0F, 1.0F);
            buffer.vertex(matrix, 100.0F, -100.0F, 100.0F).texture(1.0F, 1.0F);
            buffer.vertex(matrix, 100.0F, -100.0F, -100.0F).texture(1.0F, 0.0F);

            BufferRenderer.drawWithGlobalProgram(buffer.end());
            matrices.pop();
        }

        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }
}
