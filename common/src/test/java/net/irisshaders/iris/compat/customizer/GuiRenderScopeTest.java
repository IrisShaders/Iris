package net.irisshaders.iris.compat.customizer;

import net.irisshaders.iris.vertices.ImmediateState;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GuiRenderScopeTest {
	private boolean oldSkip;
	private boolean oldExtend;

	@BeforeEach
	void saveState() {
		oldSkip = ImmediateState.skipExtension.get();
		oldExtend = ImmediateState.renderWithExtendedVertexFormat;
		ImmediateState.skipExtension.set(false);
		ImmediateState.renderWithExtendedVertexFormat = true;
	}

	@AfterEach
	void restoreState() {
		ImmediateState.skipExtension.set(oldSkip);
		ImmediateState.renderWithExtendedVertexFormat = oldExtend;
	}

	@Test
	void disabledScopeLeavesStateUntouched() {
		GuiRenderScope.withVanillaFormats(false, () -> {
			assertFalse(ImmediateState.skipExtension.get());
			assertTrue(ImmediateState.renderWithExtendedVertexFormat);
		});
	}

	@Test
	void enabledScopeSuppressesBothExtensionPathsAndRestores() {
		GuiRenderScope.withVanillaFormats(true, () -> {
			assertTrue(ImmediateState.skipExtension.get());
			assertFalse(ImmediateState.renderWithExtendedVertexFormat);
		});
		assertFalse(ImmediateState.skipExtension.get());
		assertTrue(ImmediateState.renderWithExtendedVertexFormat);
	}

	@Test
	void nestedScopesRestoreOuterState() {
		GuiRenderScope.withVanillaFormats(true, () -> {
			GuiRenderScope.withVanillaFormats(true, () -> {
				assertTrue(ImmediateState.skipExtension.get());
				assertFalse(ImmediateState.renderWithExtendedVertexFormat);
			});
			assertTrue(ImmediateState.skipExtension.get());
			assertFalse(ImmediateState.renderWithExtendedVertexFormat);
		});
		assertFalse(ImmediateState.skipExtension.get());
		assertTrue(ImmediateState.renderWithExtendedVertexFormat);
	}

	@Test
	void exceptionRestoresPriorNonDefaultState() {
		ImmediateState.skipExtension.set(true);
		ImmediateState.renderWithExtendedVertexFormat = true;
		assertThrows(IllegalStateException.class, () -> GuiRenderScope.withVanillaFormats(true, () -> {
			assertTrue(ImmediateState.skipExtension.get());
			assertFalse(ImmediateState.renderWithExtendedVertexFormat);
			throw new IllegalStateException("test");
		}));
		assertTrue(ImmediateState.skipExtension.get());
		assertTrue(ImmediateState.renderWithExtendedVertexFormat);
	}
}
