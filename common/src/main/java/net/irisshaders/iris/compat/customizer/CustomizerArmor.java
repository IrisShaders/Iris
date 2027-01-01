package net.irisshaders.iris.compat.customizer;

import net.irisshaders.iris.Iris;
import net.irisshaders.iris.gl.IrisRenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;

/**
 * Tracks whether the loaded resource packs use CustomiZer's 3D armor shader.
 */
public final class CustomizerArmor {
	private static final Identifier ENTITY_SHADER = Identifier.withDefaultNamespace("shaders/core/entity.vsh");
	private static final String MESH_INCLUDE = "#include <minecraft:customizer/mesh.glsl>";
	private static boolean active;

	private CustomizerArmor() {
	}

	public static boolean isActive() {
		return active;
	}

	/**
	 * Called on the render thread after the resource packs changed.
	 */
	public static void reload(ResourceManager resources) {
		boolean found = usesMeshShader(resources);
		boolean supported = found && IrisRenderSystem.supportsVertexSubgroupVote();

		if (found && !supported) {
			Iris.logger.warn("CustomiZer 3D armor can't be drawn with a shader pack: no subgroup votes in vertex shaders.");
		}

		if (active == supported) {
			return;
		}

		active = supported;

		// The entity programs of the current pipelines were patched for the previous resource packs.
		if (Iris.getPipelineManager().getPipelineNullable() != null) {
			Iris.getPipelineManager().destroyPipeline();

			if (Minecraft.getInstance().level != null) {
				Iris.getPipelineManager().preparePipeline(Iris.getCurrentDimension());
			}
		}
	}

	private static boolean usesMeshShader(ResourceManager resources) {
		var shader = resources.getResource(ENTITY_SHADER);

		if (shader.isEmpty()) {
			return false;
		}

		try (var reader = shader.get().openAsReader()) {
			return reader.lines().anyMatch(line -> line.trim().equals(MESH_INCLUDE));
		} catch (IOException e) {
			Iris.logger.warn("Failed to read the core entity shader", e);
			return false;
		}
	}
}
