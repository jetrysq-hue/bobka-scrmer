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
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.World;
import org.joml.Matrix4f;

import java.util.Random;

public class FriendMapClient implements ClientModInitializer {

    private static final Identifier SKY_TEXTURE = Identifier.of("friendmap", "textures/sky.png");
    private static final Identifier SCREAMER_TEXTURE = Identifier.of("friendmap", "textures/screamer.png");

    private static final Identifier MYASKO_SOUND_ID = Identifier.of("friendmap", "myasko");
    private static final SoundEvent MYASKO_SOUND = SoundEvent.of(MYASKO_SOUND_ID);

    private static final Random RANDOM = new Random();

    // Таймери (20 тіків = 1 секунда)
    private static int playTicks = 0;
    private static final int SKY_FADE_START = 2400;    // 2:00 — фейковий вхід, небо проявляється, вова гурік іде до тебе
    private static final int SKY_FADE_DURATION = 1200; // 1:00 — до 3:00 він доходить впритул

    private static float skyAlpha = 0.0f;
    private static float vovaProgress = 0.0f;
    private static int forceLookUpTicks = 0;
    private static int hitFlashTicks = 0;              // Червоний спалах від фейкового удару в спину
    private static boolean didVovaArrive = false;
    private static int screamerTicksLeft = 0;
    private static int nextScreamerCooldown = -1;
    private static int nextCreeperHissCooldown = 1400; // Перше шипіння кріпера через ~70 сек

    @Override
    public void onInitializeClient() {
        Registry.register(Registries.SOUND_EVENT, MYASKO_SOUND_ID, MYASKO_SOUND);

        DimensionRenderingRegistry.registerSkyRenderer(World.OVERWORLD, context -> {
            if (skyAlpha > 0.01f && context.positionMatrix() != null) {
                renderPhotoSky(context.positionMatrix(), skyAlpha);
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.world == null || client.isPaused()) {
                return;
            }

            playTicks++;

            // Випадкове шипіння кріпера
            if (nextCreeperHissCooldown > 0) {
                nextCreeperHissCooldown--;
                if (nextCreeperHissCooldown == 0) {
                    client.player.playSound(SoundEvents.ENTITY_CREEPER_PRIMED, 1.0f, 0.5f);
                    nextCreeperHissCooldown = 700 + RANDOM.nextInt(900);
                }
            }

            // Фейковий вхід у гру на 2:00
            if (playTicks == SKY_FADE_START) {
                sendFakeChat(client, Text.literal("вова гурік joined the game").formatted(Formatting.YELLOW));
            }

            // Повідомлення в чат, поки він наближається
            if (playTicks == SKY_FADE_START + 400) { // 2:20
                sendFakeChat(client, Text.literal("<вова гурік> я тебе бачу"));
            } else if (playTicks == SKY_FADE_START + 800) { // 2:40
                sendFakeChat(client, Text.literal("<вова гурік> я вже близько"));
            } else if (playTicks == SKY_FADE_START + 1100) { // 2:55
                sendFakeChat(client, Text.literal("<вова гурік> не обертайся").formatted(Formatting.RED));
            }

            // Плавна поява неба та рух червоної точки
            if (playTicks >= SKY_FADE_START) {
                float progress = (float) (playTicks - SKY_FADE_START) / (float) SKY_FADE_DURATION;
                skyAlpha = MathHelper.clamp(progress, 0.0f, 1.0f);
                vovaProgress = skyAlpha;
            }

            // 3:00 — вова гурік дійшов впритул: удар у спину + спам + твій звук + погляд у небо
            if (vovaProgress >= 1.0f && !didVovaArrive) {
                didVovaArrive = true;
                hitFlashTicks = 16;    // ~0.8 сек червоного екрана
                forceLookUpTicks = 95; // ~4.8 сек погляду в небо

                // Звук удару в спину + твій звук
                client.player.playSound(SoundEvents.ENTITY_PLAYER_HURT, 2.5f, 0.85f);
                client.player.playSound(MYASKO_SOUND, 3.0f, 1.0f);

                // Спам у чат
                for (int i = 0; i < 6; i++) {
                    sendFakeChat(client, Text.literal("§4§k123 §c§lМЯСКО МЯКЕНЬКЕ §4§k123"));
                }

                // Перший скрімер через 15–45 секунд
                nextScreamerCooldown = 300 + RANDOM.nextInt(600);
            }

            if (hitFlashTicks > 0) {
                hitFlashTicks--;
            }

            if (forceLookUpTicks > 0) {
                forceLookUpTicks--;
                client.player.setPitch(-90.0f);
            }

            if (screamerTicksLeft > 0) {
                screamerTicksLeft--;
            } else if (nextScreamerCooldown > 0) {
                nextScreamerCooldown--;
                if (nextScreamerCooldown == 0) {
                    screamerTicksLeft = 30;
                    hitFlashTicks = 12;
                    nextScreamerCooldown = 1200 + RANDOM.nextInt(1800);

                    // Удар + різкий розворот камери на 180 градусів
                    client.player.setYaw(client.player.getYaw() + 180.0f);
                    client.player.playSound(SoundEvents.ENTITY_PLAYER_HURT, 2.5f, 0.85f);
                    client.player.playSound(SoundEvents.ENTITY_ENDERMAN_SCREAM, 3.0f, 0.45f);
                    client.player.playSound(SoundEvents.ENTITY_GHAST_SCREAM, 2.5f, 0.6f);

                    sendFakeChat(client, Text.literal("<вова гурік> Я ЗА СПИНОЮ").formatted(Formatting.DARK_RED, Formatting.BOLD));
                }
            }
        });

        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> {
            MinecraftClient client = MinecraftClient.getInstance();
            if (client.player == null || client.world == null || client.options.hudHidden) {
                return;
            }

            renderFriendMinimap(drawContext, client);

            int width = client.getWindow().getScaledWidth();
            int height = client.getWindow().getScaledHeight();

            // Червоний спалах від фейкового удару в спину
            if (hitFlashTicks > 0) {
                int alpha = Math.min(180, hitFlashTicks * 12);
                int color = (alpha << 24) | 0xCC0000;
                drawContext.fill(0, 0, width, height, color);
            }

            if (screamerTicksLeft > 0) {
                int shakeX = RANDOM.nextInt(24) - 12;
                int shakeY = RANDOM.nextInt(24) - 12;

                RenderSystem.enableBlend();
                drawContext.drawTexture(SCREAMER_TEXTURE, shakeX, shakeY, 0, 0, width, height, width, height);
                RenderSystem.disableBlend();
            }

            if (forceLookUpTicks > 0 || screamerTicksLeft > 0) {
                String text = "МЯСКО МЯКЕНЬКЕ";
                int shakeX = RANDOM.nextInt(10) - 5;
                int shakeY = RANDOM.nextInt(10) - 5;

                drawContext.getMatrices().push();
                drawContext.getMatrices().translate(width / 2.0f + shakeX, height / 2.0f + shakeY, 0);
                drawContext.getMatrices().scale(3.0f, 3.0f, 1.0f);
                int textW = client.textRenderer.getWidth(text);
                drawContext.drawTextWithShadow(client.textRenderer, text, -textW / 2, -4, 0xFFFF1111);
                drawContext.getMatrices().pop();
            }
        });
    }

    private void sendFakeChat(MinecraftClient client, Text message) {
        if (client.inGameHud != null && client.inGameHud.getChatHud() != null) {
            client.inGameHud.getChatHud().addMessage(message);
        }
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

        if (vovaProgress > 0.0f && !didVovaArrive) {
            int dist = (int) ((1.0f - vovaProgress) * maxRadius);
            int vx = centerX + dist;
            int vy = centerY + dist;

            ctx.fill(vx - 2, vy - 2, vx + 3, vy + 3, 0xFFFF2222);
            String vovaName = "вова гурік";
            ctx.drawTextWithShadow(client.textRenderer, vovaName, vx - client.textRenderer.getWidth(vovaName) / 2, vy - 10, 0xFFFF3333);
        }

        ctx.fill(centerX - 2, centerY - 2, centerX + 3, centerY + 3, 0xFFFFFFFF);

        String coords = String.format("%d, %d, %d", (int) myX, (int) client.player.getY(), (int) myZ);
        int textW = client.textRenderer.getWidth(coords);
        ctx.drawTextWithShadow(client.textRenderer, coords, centerX - textW / 2, y0 + mapSize + 4, 0xFFE0E0E0);
    }

    private void renderPhotoSky(Matrix4f baseMatrix, float alpha) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexProgram);
        RenderSystem.setShaderTexture(0, SKY_TEXTURE);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);

        Tessellator tessellator = Tessellator.getInstance();
        BufferBuilder buffer = tessellator.begin(VertexFormat.DrawMode.QUADS, VertexFormats.POSITION_TEXTURE);

        float radius = 100.0F;
        int stacks = 16;
        int slices = 32;

        for (int half = 0; half < 2; half++) {
            float ySign = (half == 0) ? 1.0F : -1.0F;

            for (int i = 0; i < stacks; i++) {
                float lat0 = (float) (Math.PI / 2.0 * i / stacks);
                float lat1 = (float) (Math.PI / 2.0 * (i + 1) / stacks);

                float y0 = (float) Math.sin(lat0) * radius * ySign;
                float r0 = (float) Math.cos(lat0) * radius;

                float y1 = (float) Math.sin(lat1) * radius * ySign;
                float r1 = (float) Math.cos(lat1) * radius;

                for (int j = 0; j < slices; j++) {
                    float lon0 = (float) (2.0 * Math.PI * j / slices);
                    float lon1 = (float) (2.0 * Math.PI * (j + 1) / slices);

                    float x00 = (float) Math.cos(lon0) * r0;
                    float z00 = (float) Math.sin(lon0) * r0;
                    float x01 = (float) Math.cos(lon1) * r0;
                    float z01 = (float) Math.sin(lon1) * r0;

                    float x11 = (float) Math.cos(lon1) * r1;
                    float z11 = (float) Math.sin(lon1) * r1;
                    float x10 = (float) Math.cos(lon0) * r1;
                    float z10 = (float) Math.sin(lon0) * r1;

                    float u00 = (x00 / radius + 1.0F) * 0.5F;
                    float v00 = (z00 / radius + 1.0F) * 0.5F;
                    float u01 = (x01 / radius + 1.0F) * 0.5F;
                    float v01 = (z01 / radius + 1.0F) * 0.5F;
                    float u11 = (x11 / radius + 1.0F) * 0.5F;
                    float v11 = (z11 / radius + 1.0F) * 0.5F;
                    float u10 = (x10 / radius + 1.0F) * 0.5F;
                    float v10 = (z10 / radius + 1.0F) * 0.5F;

                    buffer.vertex(baseMatrix, x00, y0, z00).texture(u00, v00);
                    buffer.vertex(baseMatrix, x01, y0, z01).texture(u01, v01);
                    buffer.vertex(baseMatrix, x11, y1, z11).texture(u11, v11);
                    buffer.vertex(baseMatrix, x10, y1, z10).texture(u10, v10);
                }
            }
        }

        BufferRenderer.drawWithGlobalProgram(buffer.end());

        RenderSystem.enableCull();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }
}
