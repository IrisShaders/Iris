package net.irisshaders.iris.compat.customizer;

import net.irisshaders.iris.vertices.ImmediateState;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class ShaderGuiCompatibilityMatrixTest {
	record Scenario(boolean enabled, boolean detected, boolean shadersActive, boolean formats,
					boolean composition, boolean priorSkip, boolean priorExtend, boolean priorBypass) {}

	static Stream<Scenario> scenarios() {
		return IntStream.range(0, 256).mapToObj(bits -> new Scenario(
			(bits & 1) != 0, (bits & 2) != 0, (bits & 4) != 0, (bits & 8) != 0,
			(bits & 16) != 0, (bits & 32) != 0, (bits & 64) != 0, (bits & 128) != 0));
	}

	@ParameterizedTest
	@MethodSource("scenarios")
	void compositionAndFormatScopesRespectActivationAndRestore(Scenario s) {
		boolean oldSkip = ImmediateState.skipExtension.get();
		boolean oldExtend = ImmediateState.renderWithExtendedVertexFormat;
		boolean oldBypass = ImmediateState.bypass;
		ImmediateState.skipExtension.set(s.priorSkip());
		ImmediateState.renderWithExtendedVertexFormat = s.priorExtend();
		ImmediateState.bypass = s.priorBypass();
		try {
			var settings = new ShaderGuiSettings(s.enabled(), s.formats(), s.composition(), true, 64);
			boolean active = settings.shouldActivate(s.detected(), s.shadersActive());
			assertEquals(s.enabled() && s.detected() && s.shadersActive(), active);
			boolean formatGuard = active && s.formats();
			boolean compositionGuard = active && s.composition();
			Runnable draw = () -> GuiRenderScope.withVanillaFormats(formatGuard, () -> {
				assertEquals(formatGuard || s.priorSkip(), ImmediateState.skipExtension.get());
				assertEquals(!formatGuard && s.priorExtend(), ImmediateState.renderWithExtendedVertexFormat);
				assertEquals(compositionGuard || s.priorBypass(), ImmediateState.bypass);
				assertEquals(active, GuiCompositionScope.isActive());
			});
			if (active) {
				GuiCompositionScope.run(compositionGuard, draw);
			} else {
				draw.run();
			}
			assertFalse(GuiCompositionScope.isActive());
			assertEquals(s.priorSkip(), ImmediateState.skipExtension.get());
			assertEquals(s.priorExtend(), ImmediateState.renderWithExtendedVertexFormat);
			assertEquals(s.priorBypass(), ImmediateState.bypass);
		} finally {
			ImmediateState.skipExtension.set(oldSkip);
			ImmediateState.renderWithExtendedVertexFormat = oldExtend;
			ImmediateState.bypass = oldBypass;
		}
	}
}
