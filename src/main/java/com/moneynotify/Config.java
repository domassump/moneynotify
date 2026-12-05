package com.moneynotify;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Config em .minecraft/config/moneynotify.json */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Config INSTANCE = new Config();

    // ---- opções ----
    public String currencySymbol = "$";
    public boolean playSounds = true;
    public int configVersion = 2;
    public boolean animateOnSend = true;       // animação grande também ao ENVIAR?
    public boolean listenPlayerChat = false;   // true = também lê o chat de jogadores (pode ser falsificado por outros!)
    public boolean debug = false;              // true = escreve toda mensagem recebida no log (latest.log)
    public int maxToasts = 5;
    public float normalDuration = 4.0f;
    public float bigDuration = 6.5f;
    /** Tier 1..7 = 1k, 10k, 100k, 1m, 10m, 100m, 1b */
    public double[] tierThresholds = {1_000, 10_000, 100_000, 1_000_000, 10_000_000, 100_000_000, 1_000_000_000};

    private static final String CUR  = "(?:r\\$|\\$|usd|brl)?\\s?";   // símbolo opcional
    private static final String CURR = "(?:r\\$|\\$)\\s?";              // símbolo obrigatório
    private static final String AMT  = "(?<amount>\\d[\\d.,]*(?:\\s?(?:mil|mi|bi|k|m|b|t)(?![a-z]))?)";
    private static final String PL   = "(?<player>\\.?\\w+)";

    public List<String> receivePatterns = new ArrayList<>(List.of(
        "(?i)(?:you(?: have)? received|voc[eê] recebeu)\\s*:?\\s*" + CUR + AMT + "(?:\\s+(?:from|de|da)\\s+" + PL + ")?",
        "(?i)" + CUR + AMT + "\\s*has been received from\\s*" + PL,
        "(?i)" + PL + "\\s*(?:sent you|paid you|te enviou|te mandou|te pagou|te transferiu)\\s*:?\\s*" + CUR + AMT,
        "(?i)" + PL + "\\s+(?:enviou|mandou|pagou|transferiu)\\s+(?:para|pra|a)\\s+voc\\S{1,3}\\s*:?\\s*" + CUR + AMT,
        "(?i)recebid[oa]s?\\s*:?\\s*" + CURR + AMT + "(?:\\s+(?:de|from)\\s+" + PL + ")?",
        "(?i)" + CURR + AMT + "\\s*(?:foi|foram)\\s*recebid\\w+\\s*(?:de|por)\\s*" + PL
    ));
    public List<String> sendPatterns = new ArrayList<>(List.of(
        "(?i)(?:you(?: have)? sent|you paid|voc[eê] enviou|voc[eê] mandou|voc[eê] pagou|voc[eê] transferiu)\\s*:?\\s*" + CUR + AMT + "(?:\\s+(?:to|para|pra|a)\\s+" + PL + ")?",
        "(?i)" + CUR + AMT + "\\s*has been sent to\\s*" + PL,
        "(?i)enviad[oa]s?\\s*:?\\s*" + CURR + AMT + "(?:\\s+(?:para|to)\\s+" + PL + ")?"
    ));

    public transient List<Pattern> recv = new ArrayList<>();
    public transient List<Pattern> send = new ArrayList<>();

    public static Config get() { return INSTANCE; }

    public static int tierOf(double amount) {
        int t = 0;
        for (double th : INSTANCE.tierThresholds) if (amount >= th) t++;
        return t;
    }

    public static void load() {
        Path p = FabricLoader.getInstance().getConfigDir().resolve("moneynotify.json");
        Config c = new Config();
        try {
            if (Files.exists(p)) {
                try (Reader r = Files.newBufferedReader(p)) {
                    Config loaded = GSON.fromJson(r, Config.class);
                    if (loaded != null) c = loaded;
                }
            }
            if (c.tierThresholds == null || c.tierThresholds.length != 7) c.tierThresholds = new Config().tierThresholds;
            if (c.configVersion < 2) { c.animateOnSend = true; c.configVersion = 2; }
            Config defaults = new Config();
            if (c.receivePatterns == null) c.receivePatterns = new ArrayList<>();
            if (c.sendPatterns == null) c.sendPatterns = new ArrayList<>();
            for (String d : defaults.receivePatterns) if (!c.receivePatterns.contains(d)) c.receivePatterns.add(d);
            for (String d : defaults.sendPatterns) if (!c.sendPatterns.contains(d)) c.sendPatterns.add(d);
            try (Writer w = Files.newBufferedWriter(p)) { GSON.toJson(c, w); }
        } catch (Exception e) {
            MoneyNotifyClient.LOGGER.error("Erro lendo config", e);
        }
        c.recv = compile(c.receivePatterns);
        c.send = compile(c.sendPatterns);
        INSTANCE = c;
    }

    private static List<Pattern> compile(List<String> src) {
        List<Pattern> out = new ArrayList<>();
        if (src == null) return out;
        for (String s : src) {
            try { out.add(Pattern.compile(s)); }
            catch (Exception e) { MoneyNotifyClient.LOGGER.warn("Regex inválida na config: {}", s); }
        }
        return out;
    }
}
