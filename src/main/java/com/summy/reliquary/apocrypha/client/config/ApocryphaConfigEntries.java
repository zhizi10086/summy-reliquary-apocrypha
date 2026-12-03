package com.summy.reliquary.apocrypha.client.config;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.summy.reliquary.apocrypha.config.ApocryphaConfig;
import net.minecraftforge.common.ForgeConfigSpec;

import net.minecraft.locale.Language;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

final class ApocryphaConfigEntries {
	private static final ForgeConfigSpec SPEC = ApocryphaConfig.SPEC;

	private static final int MAX_DECIMAL_PLACES = 2;
	private static final Pattern INTEGER_INPUT = Pattern.compile("[+-]?[0-9]*");
	private static final Pattern DECIMAL_INPUT = Pattern.compile("[+-]?[0-9]*(?:\\.[0-9]{0,"
			+ MAX_DECIMAL_PLACES + "})?");

	record Group(List<String> path, String translation, List<Entry> entries, List<Group> children) {
	}

	record Entry(List<String> path, ForgeConfigSpec.ConfigValue<?> value, ForgeConfigSpec.ValueSpec spec) {
		String key() {
			return String.join(".", path);
		}

		Object currentValue() {
			if (!SPEC.isLoaded()) return spec.getDefault();
			return value.get();
		}

		boolean accepts(Object candidate) {
			return candidate != null && spec.test(candidate);
		}

		boolean allowsNumberInput(String text) {
			Pattern input = spec.getDefault() instanceof Integer ? INTEGER_INPUT : DECIMAL_INPUT;
			return input.matcher(text).matches();
		}

		Object parseNumber(String text) {
			try {
				Object number;
				if (spec.getDefault() instanceof Integer) {
					number = Integer.valueOf(text);
				} else {
					double parsed = Double.parseDouble(text);
					if (!Double.isFinite(parsed)) return null;
					number = parsed;
				}
				return accepts(number) ? number : null;
			} catch (NumberFormatException invalid) {
				return null;
			}
		}

		String range() {
			var range = spec.getRange();
			return range == null ? "" : range.getMin() + " – " + range.getMax();
		}

		@SuppressWarnings("unchecked")
		void set(Object candidate) {
			// 上层按原值类型解析，这里仍用规范复核提交值。
			if (!accepts(candidate)) throw new IllegalArgumentException(key());
			((ForgeConfigSpec.ConfigValue<Object>) value).set(candidate);
		}
	}

	static String formatNumber(Number value) {
		if (value instanceof Double decimal) {
			return BigDecimal.valueOf(decimal).setScale(MAX_DECIMAL_PLACES, RoundingMode.HALF_UP)
					.stripTrailingZeros().toPlainString();
		}
		return value.toString();
	}

	static List<Group> groups() {
		return loadGroup(List.of(), SPEC.getValues()).children();
	}

	private static Group loadGroup(List<String> path, UnmodifiableConfig values) {
		List<Group> children = new ArrayList<>();
		List<Entry> entries = new ArrayList<>();
		values.valueMap().forEach((key, node) -> {
			List<String> next = new ArrayList<>(path);
			next.add(key);
			List<String> elementPath = List.copyOf(next);
			if (node instanceof UnmodifiableConfig folder) {
				children.add(loadGroup(elementPath, folder));
			} else if (node instanceof ForgeConfigSpec.ConfigValue<?> value) {
				ForgeConfigSpec.ValueSpec spec = SPEC.getSpec().get(elementPath);
				entries.add(new Entry(elementPath, value, spec));
			}
		});
		children.sort(Comparator.comparing(group -> Language.getInstance().getOrDefault(group.translation())));
		return new Group(path, SPEC.getLevelTranslationKey(path),
				List.copyOf(entries), List.copyOf(children));
	}

	static boolean loaded() {
		return SPEC.isLoaded();
	}

	static void save(Map<Entry, Object> updates) {
		if (!loaded()) throw new IllegalStateException("SRA 配置尚未加载");
		Map<Entry, Object> previous = new LinkedHashMap<>();
		for (var update : updates.entrySet()) {
			Entry entry = update.getKey();
			if (!entry.accepts(update.getValue())) throw new IllegalArgumentException(entry.key());
			previous.put(entry, entry.currentValue());
		}
		try {
			updates.forEach(Entry::set);
			SPEC.save();
		} catch (RuntimeException failure) {
			// 保留编辑页中的草稿，并尽量还原内存与磁盘中的原值。
			try {
				previous.forEach(Entry::set);
				SPEC.save();
			} catch (RuntimeException rollbackFailure) {
				failure.addSuppressed(rollbackFailure);
			}
			throw failure;
		}
	}
}
