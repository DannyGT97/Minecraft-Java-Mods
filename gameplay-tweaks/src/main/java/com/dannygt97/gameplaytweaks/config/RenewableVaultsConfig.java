package com.dannygt97.gameplaytweaks.config;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Server-side settings for renewable Trial Chamber vaults, kept in {@code config/gameplaytweaks-server.properties}.
 *
 * <p>Lives in the common source set (the client-only {@code GameplayTweaksConfig} is not loadable on a
 * dedicated server) and in its own file, so the client settings and the server settings never overwrite
 * each other when both run in the same process (singleplayer, LAN).
 *
 * <p>The values are cached in volatile fields: the vault mixins read them from hot paths (every vault's
 * activation scan, every key use), so they must not touch the {@link Properties} object or the disk.
 * On a dedicated server the file in the server's own config folder is the one that counts.
 */
public final class RenewableVaultsConfig {
	/** Vanilla-equivalent default: 48000 ticks = 2 in-game days = 40 real minutes. */
	public static final int DEFAULT_COOLDOWN_TICKS = 48000;
	public static final int MIN_COOLDOWN_TICKS = 20;
	public static final int MAX_COOLDOWN_TICKS = 24000 * 365;

	private static final String ENABLED_KEY = "renewableVaults";
	private static final String COOLDOWN_TICKS_KEY = "renewableVaultsCooldownTicks";
	// Keys of the standalone Renewable Trial Chambers mod, whose settings are adopted on first launch.
	private static final String STANDALONE_ENABLED_KEY = "enabled";
	private static final String STANDALONE_COOLDOWN_TICKS_KEY = "cooldownTicks";

	private static final Path CONFIG_DIR = FabricLoader.getInstance().getConfigDir();
	private static final Path FILE = CONFIG_DIR.resolve("gameplaytweaks-server.properties");
	private static final Path STANDALONE_FILE = CONFIG_DIR.resolve("renewabletrialchambers.properties");

	private static volatile boolean enabled;
	private static volatile int cooldownTicks = DEFAULT_COOLDOWN_TICKS;
	private static boolean loaded;

	private RenewableVaultsConfig() {}

	public static synchronized void load() {
		if (loaded) return;
		Properties values = new Properties();
		String enabledKey = ENABLED_KEY;
		String cooldownKey = COOLDOWN_TICKS_KEY;
		try {
			if (Files.exists(FILE)) {
				try (InputStream input = Files.newInputStream(FILE)) {
					values.load(input);
				}
			} else if (Files.exists(STANDALONE_FILE)) {
				// First launch after moving from the standalone mod: keep what the owner had configured.
				try (InputStream input = Files.newInputStream(STANDALONE_FILE)) {
					values.load(input);
				}
				enabledKey = STANDALONE_ENABLED_KEY;
				cooldownKey = STANDALONE_COOLDOWN_TICKS_KEY;
			}
		} catch (IOException exception) {
			throw new IllegalStateException("Could not load Gameplay Tweaks server settings from " + FILE, exception);
		}
		// A hand-edited typo falls back to the default instead of crashing the server.
		enabled = parseBoolean(values.getProperty(enabledKey), false);
		cooldownTicks = parseCooldown(values.getProperty(cooldownKey));
		loaded = true;
		// Rewritten on every load so a file from an older version gets any new key backfilled.
		save();
	}

	/** Master switch: when off, vaults behave exactly like vanilla (one reward per player, forever). */
	public static boolean isEnabled() {
		return enabled;
	}

	/** Ticks a player has to wait before the same vault rewards them again. */
	public static int getCooldownTicks() {
		return cooldownTicks;
	}

	public static synchronized void setEnabled(boolean value) {
		ensureLoaded();
		enabled = value;
		save();
	}

	public static synchronized void setCooldownTicks(int ticks) {
		ensureLoaded();
		cooldownTicks = Math.max(MIN_COOLDOWN_TICKS, Math.min(MAX_COOLDOWN_TICKS, ticks));
		save();
	}

	/** Restores every setting to its fresh-install default. */
	public static synchronized void resetToDefaults() {
		ensureLoaded();
		enabled = false;
		cooldownTicks = DEFAULT_COOLDOWN_TICKS;
		save();
	}

	private static boolean parseBoolean(String raw, boolean fallback) {
		if (raw == null) return fallback;
		String value = raw.trim();
		if (value.equalsIgnoreCase("true")) return true;
		if (value.equalsIgnoreCase("false")) return false;
		return fallback;
	}

	private static int parseCooldown(String raw) {
		if (raw == null) return DEFAULT_COOLDOWN_TICKS;
		try {
			int ticks = Integer.parseInt(raw.trim());
			return Math.max(MIN_COOLDOWN_TICKS, Math.min(MAX_COOLDOWN_TICKS, ticks));
		} catch (NumberFormatException exception) {
			return DEFAULT_COOLDOWN_TICKS;
		}
	}

	private static void ensureLoaded() {
		if (!loaded) load();
	}

	private static void save() {
		Properties values = new Properties();
		values.setProperty(ENABLED_KEY, Boolean.toString(enabled));
		values.setProperty(COOLDOWN_TICKS_KEY, Integer.toString(cooldownTicks));
		try {
			Files.createDirectories(FILE.getParent());
			try (OutputStream output = Files.newOutputStream(FILE)) {
				values.store(output, "Gameplay Tweaks server settings (renewableVaultsCooldownTicks: 20 ticks = 1 second, 48000 = 2 in-game days)");
			}
		} catch (IOException exception) {
			throw new IllegalStateException("Could not save Gameplay Tweaks server settings to " + FILE, exception);
		}
	}
}
