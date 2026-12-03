package com.summy.reliquary.apocrypha.config;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;
import net.minecraftforge.fml.loading.FMLConfig;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public final class ApocryphaConfigMigration {
	public static final String FILE_NAME = "summy_reliquary_apocrypha-common.toml";

	private ApocryphaConfigMigration() {
	}

	public static void migrate() {
		Path file = FMLPaths.CONFIGDIR.get().resolve(FILE_NAME);
		Path template = FMLPaths.GAMEDIR.get().resolve(FMLConfig.defaultConfigPath()).resolve(FILE_NAME);
		try {
			migrate(file, template);
		} catch (IOException e) {
			throw new IllegalStateException("无法迁移 SRA 配置：" + file, e);
		}
	}

	static void migrate(Path file, Path template) throws IOException {
		boolean firstLoad = Files.notExists(file);
		Path source = firstLoad ? template : file;
		if (Files.notExists(source)) {
			return;
		}

		String original = Files.readString(source);
		CommentedConfig config = new TomlParser().parse(new StringReader(original));
		if (!moveLegacyValues(config)) {
			return;
		}

		Path directory = file.getParent();
		Files.createDirectories(directory);
		Path temporary = Files.createTempFile(directory, "." + FILE_NAME, ".tmp");
		try {
			try (var writer = Files.newBufferedWriter(temporary)) {
				new TomlWriter().write(config, writer);
			}
			// 默认模板留在原处。已有配置另存原件，供核对或回退。
			if (!firstLoad) {
				Path backup = Files.createTempFile(directory, FILE_NAME + ".before-configured-layout-", ".bak");
				Files.writeString(backup, original);
			}
			try {
				Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temporary);
		}
	}

	private static boolean moveLegacyValues(CommentedConfig config) {
		// 逐项保留旧版键名。在已有子目录的文件中，仍只搬旧位置上的值。
		boolean changed = move(config, "new_testament", "new_testament", "base",
				"heal_amount", "scatter_chance_percent", "scatter_arrow_min", "scatter_arrow_max",
				"scatter_spawn_height", "scatter_angle_max_degrees", "scatter_initial_speed", "arrow_damage");
		changed |= move(config, "swift_feather_covenant", "new_testament", "swift_feather_covenant",
				"chance_percent", "speed_bonus_percent", "damage_ratio_percent");
		changed |= move(config, "wing_feather_sacrament", "new_testament", "wing_feather_sacrament",
				"decay_delay_seconds", "decay_interval_seconds", "damage_bonus_percent", "arrow_count");
		changed |= move(config, "inverse_feather_hover", "new_testament", "inverse_feather_hover",
				"falling_damage_bonus_percent", "falling_chance_percent", "glide_reduction_percent", "air_jumps",
				"air_jump_velocity");
		changed |= move(config, "paired_wings", "new_testament", "paired_wings",
				"holy_arrow_chance_percent", "holy_arrow_damage_ratio_percent");
		changed |= move(config, "apoptosis", "apoptosis", "fallen_heaven",
				"bar_max", "push_per_hit_base", "burst_damage", "extra_damage_percent", "heal_reduction_percent",
				"injured_seconds", "resistance_seconds", "idle_clear_seconds");
		changed |= move(config, "apoptosis", "apoptosis", "fallen_plume",
				"push_per_hit_with_second", "burst_ratio_with_second_percent", "extra_damage_percent_with_second",
				"wing_seconds");
		changed |= move(config, "apoptosis", "apoptosis", "scourged_heart",
				"execute_threshold_percent", "execute_damage_percent_of_max", "burst_multiplier_with_third",
				"extra_multiplier_with_third");
		changed |= move(config, "apoptosis", "apoptosis", "withered_brush",
				"resistance_cut_seconds_with_fourth", "fear_seconds_with_fourth", "fear_affects_players");
		changed |= move(config, "apoptosis", "apoptosis", "final_song",
				"burst_percent_per_second_with_fifth", "heal_reduction_percent_with_fifth",
				"damage_taken_bonus_percent_with_fifth");
		return changed;
	}

	private static boolean move(CommentedConfig root, String oldGroup, String series, String relic, String... keys) {
		if (!(root.getRaw(oldGroup) instanceof CommentedConfig oldSection)) {
			return false;
		}
		boolean changed = false;
		for (String key : keys) {
			if (!oldSection.contains(key)) {
				continue;
			}
			CommentedConfig destination = section(section(root, series), relic);
			// 新旧键共存时，新位置优先，包括 false 和 0。
			if (!destination.contains(key)) {
				destination.set(key, oldSection.getRaw(key));
				destination.setComment(key, oldSection.getComment(key));
			}
			oldSection.remove(key);
			oldSection.removeComment(key);
			changed = true;
		}
		if (changed && !oldGroup.equals(series) && oldSection.isEmpty()) {
			root.remove(oldGroup);
			root.removeComment(oldGroup);
		}
		return changed;
	}

	private static CommentedConfig section(CommentedConfig parent, String key) {
		if (parent.getRaw(key) instanceof CommentedConfig section) {
			return section;
		}
		CommentedConfig section = parent.createSubConfig();
		parent.set(key, section);
		return section;
	}
}
