package com.moneynotify;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import org.joml.Matrix3x2fStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class ToastRenderer {
    private static final int W = 156, H = 34;
    private static final List<Toast> TOASTS = new ArrayList<>();
    private static final Random RNG = new Random();

    private static final class Toast {
        final boolean receive;
        final double amount;
        final String player;
        final int tier;
        final long start = System.nanoTime();
        final float duration;
        float curY = -1;
        final float[] px, py, vx, vy;

        Toast(boolean receive, double amount, String player, int tier) {
            this.receive = receive;
            this.amount = amount;
            this.player = player == null ? "" : player;
            this.tier = tier;
            Config c = Config.get();
            this.duration = tier > 0 ? c.bigDuration : c.normalDuration;
            int n = tier * 10;
            px = new float[n]; py = new float[n]; vx = new float[n]; vy = new float[n];
            for (int i = 0; i < n; i++) {
                px[i] = RNG.nextFloat() * W;
                py[i] = RNG.nextFloat() * H;
                vx[i] = (RNG.nextFloat() - 0.5f) * 90f;
                vy[i] = -(25f + RNG.nextFloat() * 80f);
            }
        }
    }

    public static void add(boolean receive, double amount, String player) {
        Config c = Config.get();
        int tier = (receive || c.animateOnSend) ? Config.tierOf(amount) : 0;
        TOASTS.add(new Toast(receive, amount, player, tier));
        while (TOASTS.size() > Math.max(1, c.maxToasts)) TOASTS.remove(0);
        if (c.playSounds) playSound(receive, tier);
    }

    private static void playSound(boolean receive, int tier) {
        MinecraftClient mc = MinecraftClient.getInstance();
        SoundEvent s;
        float pitch = 1f;
        if (tier >= 3) { s = SoundEvents.UI_TOAST_CHALLENGE_COMPLETE; }
        else if (tier >= 1) { s = SoundEvents.ENTITY_PLAYER_LEVELUP; pitch = 0.9f + tier * 0.1f; }
        else { s = SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP; pitch = receive ? 1.2f : 0.8f; }
        mc.getSoundManager().play(PositionedSoundInstance.master(s, pitch));
    }

    public static void render(DrawContext ctx, RenderTickCounter tick) {
        if (TOASTS.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options.hudHidden) return;

        long now = System.nanoTime();
        TOASTS.removeIf(t -> (now - t.start) / 1e9f > t.duration);

        int sw = ctx.getScaledWindowWidth();
        for (int i = 0; i < TOASTS.size(); i++) {
            draw(ctx, mc.textRenderer, TOASTS.get(i), i, sw, now);
        }
    }

    private static void draw(DrawContext ctx, TextRenderer tr, Toast t, int idx, int sw, long now) {
        float age = (now - t.start) / 1e9f;

        float targetY = 6 + idx * (H + 4);
        if (t.curY < 0) t.curY = targetY; else t.curY += (targetY - t.curY) * 0.2f;

        float ease = easeOutBack(clamp(age / 0.35f, 0, 1));
        float fade = age > t.duration - 0.4f ? clamp((t.duration - age) / 0.4f, 0, 1) : 1f;

        float x = (sw - W - 6) + (1f - ease) * (W + 12);
        float y = t.curY;
        if (t.tier >= 3 && age < 0.5f) x += (float) Math.sin(age * 90) * 3f * (1f - age / 0.5f);

        float pop = t.tier > 0 ? 1f + 0.12f * (float) Math.sin(Math.PI * clamp(age / 0.6f, 0, 1)) : 1f;

        int a = (int) (255 * fade);
        if (a < 5) return;

        int baseRgb = t.receive ? rgb(85, 235, 110) : rgb(240, 90, 90);
        int goldRgb = rgb(255, 200, 40);

        Matrix3x2fStack m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(x + W / 2f, y + H / 2f);
        m.scale(pop, pop);
        m.translate(-W / 2f, -H / 2f);

        // fundo
        ctx.fill(0, 0, W, H, argb((int) (225 * fade), 18, 18, 22));

        // borda (dourada e pulsando nos valores grandes)
        int border;
        if (t.tier > 0) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(age * 6f);
            border = withAlpha(mix(goldRgb, rgb(255, 255, 255), pulse * 0.6f), a);
        } else {
            border = withAlpha(baseRgb, (int) (a * 0.8f));
        }
        ctx.fill(0, 0, W, 1, border);
        ctx.fill(0, H - 1, W, H, border);
        ctx.fill(0, 0, 1, H, border);
        ctx.fill(W - 1, 0, W, H, border);

        // faixa lateral
        ctx.fill(1, 1, 4, H - 1, withAlpha(t.tier > 0 ? goldRgb : baseRgb, a));

        // brilho passando (tier 2+)
        if (t.tier >= 2) {
            float cycle = (age % 1.3f) / 1.3f;
            int bx = (int) (cycle * (W + 24)) - 12;
            int x1 = Math.max(bx, 5), x2 = Math.min(bx + 10, W - 1);
            if (x2 > x1) ctx.fill(x1, 1, x2, H - 1, argb((int) (50 * fade), 255, 255, 255));
        }

        // flash inicial (tier 4)
        if (t.tier >= 4 && age < 0.5f) {
            ctx.fill(0, 0, W, H, argb((int) (150 * (1f - age / 0.5f) * fade), 255, 240, 160));
        }

        // textos
        String label = t.receive ? "Recebido" : "Enviado";
        if (!t.player.isEmpty()) label += (t.receive ? " de " : " para ") + t.player;
        label = tr.trimToWidth(label, W - 16);
        ctx.drawTextWithShadow(tr, label, 10, 6, argb(a, 175, 175, 175));

        String amountText = (t.receive ? "+ " : "- ") + Config.get().currencySymbol + MoneyParser.format(t.amount);
        int amountColor = withAlpha(t.tier > 0 ? goldRgb : baseRgb, a);
        ctx.drawTextWithShadow(tr, amountText, 10, 19, amountColor);

        // partículas de moedas
        if (t.tier > 0 && age < 1.4f) {
            float life = 1f - age / 1.4f;
            int size = t.tier >= 4 ? 3 : 2;
            for (int i = 0; i < t.px.length; i++) {
                int ppx = (int) (t.px[i] + t.vx[i] * age);
                int ppy = (int) (t.py[i] + t.vy[i] * age + 60f * age * age);
                int col = (i % 3 == 0) ? rgb(255, 245, 160) : (i % 3 == 1 ? rgb(255, 200, 40) : rgb(255, 160, 20));
                ctx.fill(ppx, ppy, ppx + size, ppy + size, withAlpha(col, (int) (255 * life * fade)));
            }
        }

        m.popMatrix();
    }

    // ---------- helpers ----------
    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    private static float easeOutBack(float t) {
        float c1 = 1.70158f, c3 = c1 + 1f;
        float u = t - 1f;
        return 1f + c3 * u * u * u + c1 * u * u;
    }

    private static int rgb(int r, int g, int b) { return (r << 16) | (g << 8) | b; }
    private static int argb(int a, int r, int g, int b) { return (clampI(a) << 24) | (r << 16) | (g << 8) | b; }
    private static int withAlpha(int rgb, int a) { return (clampI(a) << 24) | (rgb & 0xFFFFFF); }
    private static int clampI(int v) { return Math.max(0, Math.min(255, v)); }

    private static int mix(int c1, int c2, float t) {
        int r = (int) (((c1 >> 16) & 255) * (1 - t) + ((c2 >> 16) & 255) * t);
        int g = (int) (((c1 >> 8) & 255) * (1 - t) + ((c2 >> 8) & 255) * t);
        int b = (int) ((c1 & 255) * (1 - t) + (c2 & 255) * t);
        return rgb(r, g, b);
    }

    private ToastRenderer() {}
}
