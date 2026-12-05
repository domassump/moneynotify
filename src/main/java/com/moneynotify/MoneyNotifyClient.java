package com.moneynotify;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.text.Normalizer;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommandManager.literal;

public class MoneyNotifyClient implements ClientModInitializer {
    public static final String ID = "moneynotify";
    public static final Logger LOGGER = LoggerFactory.getLogger(ID);

    @Override
    public void onInitializeClient() {
        Config.load();

        // Mensagens de sistema (plugins de economia normalmente chegam por aqui)
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) schedule(message.getString());
        });
        // Chat de jogadores (desligado por padrão: qualquer um poderia fingir uma mensagem de pagamento)
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, ts) -> {
            if (Config.get().listenPlayerChat) schedule(message.getString());
        });

        HudElementRegistry.addLast(Identifier.of(ID, "toasts"), ToastRenderer::render);

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
            dispatcher.register(literal("moneynotify")
                .then(literal("test")
                    .then(literal("receive").then(argument("valor", StringArgumentType.word())
                        .executes(c -> test(c, true))))
                    .then(literal("send").then(argument("valor", StringArgumentType.word())
                        .executes(c -> test(c, false)))))
                .then(literal("reload").executes(c -> {
                    Config.load();
                    c.getSource().sendFeedback(Text.literal("[MoneyNotify] Config recarregada."));
                    return 1;
                }))
                .then(literal("debug").executes(c -> {
                    Config.get().debug = !Config.get().debug;
                    String ver = FabricLoader.getInstance().getModContainer(ID)
                        .map(mc -> mc.getMetadata().getVersion().getFriendlyString()).orElse("?");
                    c.getSource().sendFeedback(Text.literal("[MoneyNotify v" + ver + "] debug = " + Config.get().debug
                        + " (mensagens com cara de dinheiro aparecem no chat como [MoneyNotify debug])"));
                    return 1;
                }))
            ));
    }

    private static int test(CommandContext<FabricClientCommandSource> c, boolean receive) {
        double v = MoneyParser.parse(StringArgumentType.getString(c, "valor"));
        if (Double.isNaN(v) || v <= 0) {
            c.getSource().sendFeedback(Text.literal("[MoneyNotify] Valor inválido. Ex: 500, 10k, 1.5m"));
            return 0;
        }
        ToastRenderer.add(receive, v, "Teste");
        return 1;
    }

    private static void schedule(String raw) {
        MinecraftClient.getInstance().execute(() -> handle(raw));
    }

    // letras "ꜱᴍᴀʟʟ ᴄᴀᴘs" que muitos servidores usam -> letras normais
    private static final String SC_SRC = "\u1D00\u0299\u1D04\u1D05\u1D07\uA730\u0262\u029C\u026A\u1D0A\u1D0B\u029F\u1D0D\u0274\u1D0F\u1D18\u01EB\u0280\uA731\u1D1B\u1D1C\u1D20\u1D21\u028F\u1D22";
    private static final String SC_DST = "abcdefghijklmnopqrstuvwyz";
    private static final Pattern CANDIDATE = Pattern.compile("(?i)\\d.*(\\$|money|dinheiro|moeda|coin|receb|envi|pag|pay|transf)|(\\$|money|dinheiro|moeda|coin|receb|envi|pag|pay|transf).*\\d");

    static String normalize(String raw) {
        String in = Normalizer.normalize(raw, Normalizer.Form.NFKC).replaceAll("\\p{Cf}", "");
        StringBuilder sb = new StringBuilder(in.length());
        for (int i = 0; i < in.length(); i++) {
            char ch = in.charAt(i);
            int k = SC_SRC.indexOf(ch);
            if (k >= 0) sb.append(SC_DST.charAt(k));
            else if (ch == '\u00A0' || ch == '\u2007' || ch == '\u202F') sb.append(' ');
            else sb.append(ch);
        }
        return sb.toString().replaceAll("§.", "").replaceAll("\\s+", " ").trim();
    }

    private static void handle(String raw) {
        Config c = Config.get();
        String s = normalize(raw);
        boolean got = match(c.recv, s, true);
        boolean sent = !got && match(c.send, s, false);
        if (c.debug) {
            LOGGER.info("[MoneyNotify] msg: {} -> {}", s, got ? "RECEBER" : sent ? "ENVIAR" : "nao reconhecida");
            if (got || sent || CANDIDATE.matcher(s).find()) {
                MinecraftClient mc = MinecraftClient.getInstance();
                if (mc.inGameHud != null) {
                    String r = got ? "OK (recebeu)" : sent ? "OK (enviou)" : "NAO RECONHECIDA";
                    mc.inGameHud.getChatHud().addMessage(Text.literal("[MoneyNotify debug] " + r + " | " + s));
                }
            }
        }
    }

    private static boolean match(List<Pattern> patterns, String s, boolean receive) {
        for (Pattern p : patterns) {
            Matcher m = p.matcher(s);
            if (!m.find()) continue;
            double amount = MoneyParser.parse(group(m, "amount"));
            if (Double.isNaN(amount) || amount <= 0) continue;
            ToastRenderer.add(receive, amount, group(m, "player"));
            return true;
        }
        return false;
    }

    private static String group(Matcher m, String name) {
        try {
            String g = m.group(name);
            return g == null ? "" : g;
        } catch (IllegalArgumentException e) {
            return "";
        }
    }
}
