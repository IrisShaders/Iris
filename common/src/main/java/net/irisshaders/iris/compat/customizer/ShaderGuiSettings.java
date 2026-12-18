package net.irisshaders.iris.compat.customizer;

import java.util.Properties;

/** Immutable file settings; JVM overrides are applied separately and never persisted. */
public record ShaderGuiSettings(boolean enabled, boolean preserveGuiFormats, boolean protectComposition,
								boolean diagnostics, int maxDiagnosticEvents) {
	public static final ShaderGuiSettings DEFAULT = new ShaderGuiSettings(true, true, true, true, 64);
	public static final int MAX_EVENTS = 256;

	public ShaderGuiSettings {
		maxDiagnosticEvents = Math.max(0, Math.min(MAX_EVENTS, maxDiagnosticEvents));
	}

	public static ShaderGuiSettings fromProperties(Properties properties) {
		return new ShaderGuiSettings(
			readBoolean(properties, "customizerShaderGuiEnabled", DEFAULT.enabled),
			readBoolean(properties, "customizerShaderGuiPreserveFormats", DEFAULT.preserveGuiFormats),
			readBoolean(properties, "customizerShaderGuiProtectComposition", DEFAULT.protectComposition),
			readBoolean(properties, "customizerShaderGuiDiagnostics", DEFAULT.diagnostics),
			readLimit(properties.getProperty("customizerShaderGuiMaxDiagnosticEvents")));
	}

	public void writeTo(Properties properties) {
		properties.setProperty("customizerShaderGuiEnabled", Boolean.toString(enabled));
		properties.setProperty("customizerShaderGuiPreserveFormats", Boolean.toString(preserveGuiFormats));
		properties.setProperty("customizerShaderGuiProtectComposition", Boolean.toString(protectComposition));
		properties.setProperty("customizerShaderGuiDiagnostics", Boolean.toString(diagnostics));
		properties.setProperty("customizerShaderGuiMaxDiagnosticEvents", Integer.toString(maxDiagnosticEvents));
	}

	public ShaderGuiSettings withOverrides(String enabledOverride, String formatsOverride,
										   String compositionOverride, String diagnosticsOverride) {
		return new ShaderGuiSettings(
			parseBoolean(enabledOverride, enabled),
			parseBoolean(formatsOverride, preserveGuiFormats),
			parseBoolean(compositionOverride, protectComposition),
			parseBoolean(diagnosticsOverride, diagnostics),
			maxDiagnosticEvents);
	}

	public boolean shouldActivate(boolean detected, boolean shadersActive) {
		return enabled && detected && shadersActive;
	}

	private static boolean readBoolean(Properties properties, String key, boolean fallback) {
		return parseBoolean(properties.getProperty(key), fallback);
	}

	private static boolean parseBoolean(String value, boolean fallback) {
		if (value == null) return fallback;
		if ("true".equalsIgnoreCase(value.trim())) return true;
		if ("false".equalsIgnoreCase(value.trim())) return false;
		return fallback;
	}

	private static int readLimit(String value) {
		if (value == null) return DEFAULT.maxDiagnosticEvents;
		try {
			return Integer.parseInt(value.trim());
		} catch (NumberFormatException ignored) {
			return DEFAULT.maxDiagnosticEvents;
		}
	}
}
