package net.irisshaders.iris.compat.customizer;

import org.junit.jupiter.api.Test;

import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;

class ShaderGuiSettingsTest {
	@Test
	void missingKeysKeepBackwardCompatibleDefaults() {
		assertEquals(ShaderGuiSettings.DEFAULT, ShaderGuiSettings.fromProperties(new Properties()));
	}

	@Test
	void roundTripAndPreserveUnrelatedProperties() {
		var properties = new Properties();
		properties.setProperty("enableShaders", "false");
		var expected = new ShaderGuiSettings(false, true, false, false, 17);
		expected.writeTo(properties);
		assertEquals(expected, ShaderGuiSettings.fromProperties(properties));
		assertEquals("false", properties.getProperty("enableShaders"));
	}

	@Test
	void malformedValuesFallbackAndLimitsAreBounded() {
		var properties = new Properties();
		properties.setProperty("customizerShaderGuiEnabled", "not-a-boolean");
		properties.setProperty("customizerShaderGuiProtectComposition", " FALSE ");
		properties.setProperty("customizerShaderGuiMaxDiagnosticEvents", "invalid");
		var settings = ShaderGuiSettings.fromProperties(properties);
		assertTrue(settings.enabled());
		assertFalse(settings.protectComposition());
		assertEquals(64, settings.maxDiagnosticEvents());
		properties.setProperty("customizerShaderGuiMaxDiagnosticEvents", "999");
		assertEquals(256, ShaderGuiSettings.fromProperties(properties).maxDiagnosticEvents());
		properties.setProperty("customizerShaderGuiMaxDiagnosticEvents", "-5");
		assertEquals(0, ShaderGuiSettings.fromProperties(properties).maxDiagnosticEvents());
	}

	@Test
	void jvmOverridesDoNotChangePersistedSettings() {
		var file = new ShaderGuiSettings(true, true, true, false, 42);
		var effective = file.withOverrides("false", "invalid", "false", "true");
		assertEquals(new ShaderGuiSettings(false, true, false, true, 42), effective);
		var properties = new Properties();
		file.writeTo(properties);
		assertEquals(file, ShaderGuiSettings.fromProperties(properties));
	}

	@Test
	void activationRequiresAllThreeConditions() {
		var settings = ShaderGuiSettings.DEFAULT;
		assertTrue(settings.shouldActivate(true, true));
		assertFalse(settings.shouldActivate(false, true));
		assertFalse(settings.shouldActivate(true, false));
		assertFalse(settings.withOverrides("false", null, null, null).shouldActivate(true, true));
	}
}
