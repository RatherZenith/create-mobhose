package io.github.ratherzenith.mobhose.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.annotation.Nullable;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.registries.ForgeRegistries;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server side configuration stored in {@code config/mobhose.tmol} using the TMOL format:
 *
 * <pre>
 * enabled = true
 *
 * [rules.minecraft:cow]
 * fluid=minecraft:milk
 * dinnerbone=true
 * </pre>
 *
 * Top level keys live before the first section. Every {@code [rules.<mob id>]} section is one
 * mapping from a mob id to a fluid plus the {@code dinnerbone} flag. The file is created with
 * defaults when missing and hot-reloaded when it changes on disk. The same file is rewritten by the
 * {@code /mobhose} commands.
 */
public final class MobHoseConfig {

    private static final Logger LOGGER = LoggerFactory.getLogger("mobhose");
    public static final String FILE_NAME = "mobhose.tmol";

    private static final String DEFAULT_CONTENT = """
            enabled = true

            [rules.minecraft:cow]
            fluid=minecraft:milk
            dinnerbone=true
            """;

    private record Snapshot(boolean enabled, Map<ResourceLocation, Rule> rules) {}

    /** One entry of the {@code rules} table. */
    public record Rule(ResourceLocation mob, ResourceLocation fluidId, Fluid fluid, boolean dinnerbone) {}

    private static volatile Snapshot snapshot = new Snapshot(true, Map.of());
    @Nullable
    private static volatile Runnable changeListener;
    private static long lastModified = Long.MIN_VALUE;
    private static long lastSize = Long.MIN_VALUE;
    private static long lastCheckMillis = 0L;

    private MobHoseConfig() {}

    /**
     * Registers a callback run on the server thread whenever the effective configuration changes
     * (file hot reload, {@code /mobhose} commands). Used to push the new rules to connected clients.
     */
    public static void setChangeListener(@Nullable Runnable listener) {
        changeListener = listener;
    }

    private static void notifyChanged() {
        Runnable listener = changeListener;
        if (listener == null)
            return;
        try {
            listener.run();
        } catch (Exception e) {
            LOGGER.error("mobhose: configuration change listener failed", e);
        }
    }

    public static boolean isEnabled() {
        return snapshot.enabled();
    }

    /** All configured rules, in file order. */
    public static List<Rule> rules() {
        return new ArrayList<>(snapshot.rules().values());
    }

    @Nullable
    public static Rule findRule(Entity entity) {
        ResourceLocation id = ForgeRegistries.ENTITY_TYPES.getKey(entity.getType());
        if (id == null)
            return null;
        return snapshot.rules().get(id);
    }

    /** Loads (or creates) the configuration file. Never throws; keeps the previous snapshot on failure. */
    public static synchronized void load() {
        Path path = configPath();
        try {
            if (!Files.exists(path)) {
                if (path.getParent() != null)
                    Files.createDirectories(path.getParent());
                Files.writeString(path, DEFAULT_CONTENT, StandardCharsets.UTF_8);
                LOGGER.info("mobhose: created default config at {}", path);
            }
            String text = Files.readString(path, StandardCharsets.UTF_8);
            Snapshot previous = snapshot;
            Snapshot next = parse(text);
            snapshot = next;
            lastModified = Files.getLastModifiedTime(path).toMillis();
            lastSize = Files.size(path);
            lastCheckMillis = System.currentTimeMillis();
            if (!next.equals(previous))
                notifyChanged();
        } catch (Exception e) {
            lastCheckMillis = System.currentTimeMillis();
            LOGGER.error("mobhose: failed to load config {}", path, e);
        }
    }

    /** Cheap poll meant to be called from server ticks; reloads when the file changed on disk. */
    public static synchronized void pollReload() {
        long now = System.currentTimeMillis();
        if (now - lastCheckMillis < 1000L)
            return;
        lastCheckMillis = now;

        Path path = configPath();
        try {
            if (!Files.exists(path)) {
                load();
                return;
            }
            long modified = Files.getLastModifiedTime(path).toMillis();
            long size = Files.size(path);
            if (modified != lastModified || size != lastSize)
                load();
        } catch (IOException e) {
            // File is being written or locked right now; keep the previous snapshot and retry later.
        }
    }

    // ------------------------------------------------------------------------------------------
    // Mutations (used by the /mobhose commands); always rewrite the file on disk.
    // ------------------------------------------------------------------------------------------

    /** Adds or replaces the rule for {@code mobId}. */
    public static synchronized void addRule(ResourceLocation mobId, Fluid fluid, boolean dinnerbone) {
        ResourceLocation fluidId = ForgeRegistries.FLUIDS.getKey(fluid);
        if (fluidId == null)
            return;
        Map<ResourceLocation, Rule> rules = new LinkedHashMap<>(snapshot.rules());
        rules.put(mobId, new Rule(mobId, fluidId, fluid, dinnerbone));
        Snapshot next = new Snapshot(snapshot.enabled(), Collections.unmodifiableMap(rules));
        boolean changed = !next.equals(snapshot);
        snapshot = next;
        save();
        if (changed)
            notifyChanged();
    }

    /**
     * Removes the rule for {@code mobId}.
     *
     * @return true when a rule existed and was removed
     */
    public static synchronized boolean removeRule(ResourceLocation mobId) {
        Map<ResourceLocation, Rule> rules = new LinkedHashMap<>(snapshot.rules());
        if (rules.remove(mobId) == null)
            return false;
        snapshot = new Snapshot(snapshot.enabled(), Collections.unmodifiableMap(rules));
        save();
        notifyChanged();
        return true;
    }

    /** Flips the global switch and persists it as the top level {@code enabled} key. */
    public static synchronized void setEnabled(boolean enabled) {
        boolean changed = snapshot.enabled() != enabled;
        snapshot = new Snapshot(enabled, snapshot.rules());
        save();
        if (changed)
            notifyChanged();
    }

    private static void save() {
        Path path = configPath();
        try {
            if (path.getParent() != null)
                Files.createDirectories(path.getParent());
            Files.writeString(path, serialize(snapshot), StandardCharsets.UTF_8);
            lastModified = Files.getLastModifiedTime(path).toMillis();
            lastSize = Files.size(path);
            lastCheckMillis = System.currentTimeMillis();
        } catch (IOException e) {
            LOGGER.error("mobhose: failed to save config {}", path, e);
        }
    }

    public static Path configPath() {
        return FMLPaths.CONFIGDIR.get().resolve(FILE_NAME);
    }

    // ------------------------------------------------------------------------------------------
    // TMOL parsing / writing
    // ------------------------------------------------------------------------------------------

    private static String serialize(Snapshot snapshot) {
        StringBuilder sb = new StringBuilder();
        sb.append("enabled = ").append(snapshot.enabled()).append('\n');
        for (Rule rule : snapshot.rules().values()) {
            sb.append('\n');
            sb.append("[rules.").append(rule.mob()).append("]\n");
            sb.append("fluid=").append(rule.fluidId()).append('\n');
            sb.append("dinnerbone=").append(rule.dinnerbone()).append('\n');
        }
        return sb.toString();
    }

    private static Snapshot parse(String rawText) {
        String text = rawText;
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF')
            text = text.substring(1);

        boolean enabled = true;
        Map<String, RuleBuilder> builders = new LinkedHashMap<>();
        RuleBuilder current = null;
        boolean inUnknownSection = false;
        int lineNo = 0;

        for (String rawLine : text.split("\\R")) {
            lineNo++;
            String line = stripComment(rawLine).trim();
            if (line.isEmpty())
                continue;

            if (line.startsWith("[") && line.endsWith("]")) {
                String header = line.substring(1, line.length() - 1).trim();
                if (header.startsWith("rules.")) {
                    String mob = unquote(header.substring("rules.".length()).trim());
                    inUnknownSection = false;
                    RuleBuilder builder = builders.get(mob);
                    if (builder == null) {
                        builder = new RuleBuilder(mob);
                        builders.put(mob, builder);
                    }
                    current = builder;
                } else {
                    LOGGER.warn("mobhose.tmol:{}: unknown section [{}], ignored", lineNo, header);
                    inUnknownSection = true;
                    current = null;
                }
                continue;
            }

            int eq = line.indexOf('=');
            if (eq <= 0) {
                LOGGER.warn("mobhose.tmol:{}: malformed line '{}', ignored", lineNo, line);
                continue;
            }
            String key = line.substring(0, eq).trim();
            String value = unquote(line.substring(eq + 1).trim());

            if (inUnknownSection)
                continue;

            if (current == null) {
                if (key.equalsIgnoreCase("enabled")) {
                    Boolean parsed = parseBoolean(value);
                    if (parsed != null)
                        enabled = parsed;
                    else
                        LOGGER.warn("mobhose.tmol:{}: invalid boolean '{}' for enabled, keeping true", lineNo, value);
                } else {
                    LOGGER.warn("mobhose.tmol:{}: unknown top-level key '{}', ignored", lineNo, key);
                }
                continue;
            }

            String normalizedKey = key.toLowerCase(Locale.ROOT);
            if (normalizedKey.equals("fluid")) {
                current.fluidId = value;
            } else if (normalizedKey.equals("dinnerbone")) {
                Boolean parsed = parseBoolean(value);
                if (parsed != null)
                    current.dinnerbone = parsed;
                else
                    LOGGER.warn("mobhose.tmol:{}: invalid boolean '{}' for dinnerbone, keeping false", lineNo, value);
            } else {
                LOGGER.warn("mobhose.tmol:{}: unknown rule key '{}', ignored", lineNo, key);
            }
        }

        Map<ResourceLocation, Rule> rules = new LinkedHashMap<>();
        for (RuleBuilder builder : builders.values()) {
            Rule rule = builder.build();
            if (rule == null)
                continue;
            if (rules.put(rule.mob(), rule) != null)
                LOGGER.warn("mobhose.tmol: duplicate rule for {}, the later one wins", rule.mob());
        }
        return new Snapshot(enabled, Collections.unmodifiableMap(rules));
    }

    private static String stripComment(String line) {
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"' || c == '\'')
                quoted = !quoted;
            else if (c == '#' && !quoted)
                return line.substring(0, i);
        }
        return line;
    }

    private static String unquote(String value) {
        if (value.length() >= 2) {
            char first = value.charAt(0);
            char last = value.charAt(value.length() - 1);
            if ((first == '"' && last == '"') || (first == '\'' && last == '\''))
                return value.substring(1, value.length() - 1).trim();
        }
        return value;
    }

    @Nullable
    private static Boolean parseBoolean(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "true", "yes", "on", "1" -> Boolean.TRUE;
            case "false", "no", "off", "0" -> Boolean.FALSE;
            default -> null;
        };
    }

    private static final class RuleBuilder {
        private final String rawMob;
        private String fluidId;
        private boolean dinnerbone;

        private RuleBuilder(String rawMob) {
            this.rawMob = rawMob;
        }

        @Nullable
        private Rule build() {
            ResourceLocation mobId = ResourceLocation.tryParse(rawMob);
            if (mobId == null) {
                LOGGER.warn("mobhose.tmol: invalid mob id '{}', rule skipped", rawMob);
                return null;
            }
            if (fluidId == null || fluidId.isEmpty()) {
                LOGGER.warn("mobhose.tmol: rule [rules.{}] has no fluid, rule skipped", rawMob);
                return null;
            }
            ResourceLocation fluidRl = ResourceLocation.tryParse(fluidId);
            if (fluidRl == null) {
                LOGGER.warn("mobhose.tmol: invalid fluid id '{}' for [rules.{}], rule skipped", fluidId, rawMob);
                return null;
            }
            Fluid fluid = ForgeRegistries.FLUIDS.getValue(fluidRl);
            if (fluid == null || fluid == Fluids.EMPTY) {
                LOGGER.warn("mobhose.tmol: unknown fluid '{}' for [rules.{}], rule skipped", fluidId, rawMob);
                return null;
            }
            return new Rule(mobId, ForgeRegistries.FLUIDS.getKey(fluid), fluid, dinnerbone);
        }
    }
}
