package net.irisshaders.iris.pathways;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PerspectiveProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.feature.NameTagFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionfc;

import java.util.List;

/**
 * Draws the text in the world with the text shaders of the server's resource pack, if it has any.
 * <p>
 * Servers use custom text shaders for things like animated text and screen overlays. With a shader pack these are missing, because the
 * shader pack draws the world with its own programs. The server's shaders can't just take their place either: they output a finished color,
 * and only the shader pack knows what has to end up in its buffers.
 * <p>
 * So the text is taken out of the level, and drawn on top of the shader pack's final image in the same way that vanilla would draw it.
 */
public class ResourcePackTextRenderer {
	private static ResourcePackTextRenderer instance;
	private static boolean hasServerTextShader;

	private final RenderBuffers buffers = Minecraft.getInstance().renderBuffers();
	private final SubmitNodeStorage submits = new SubmitNodeStorage();
	private final FeatureRenderDispatcher dispatcher = new FeatureRenderDispatcher(submits, Minecraft.getInstance().getBlockRenderer(),
		buffers.bufferSource(), Minecraft.getInstance().getAtlasManager(), buffers.outlineBufferSource(), buffers.crumblingBufferSource(),
		Minecraft.getInstance().font);
	private final PerspectiveProjectionMatrixBuffer projectionBuffer = new PerspectiveProjectionMatrixBuffer("resource pack text (Iris)");
	private final Matrix4f projection = new Matrix4f();
	private final Matrix4f modelView = new Matrix4f();
	private boolean active;

	public static ResourcePackTextRenderer getInstance() {
		if (instance == null) {
			instance = new ResourcePackTextRenderer();
		}

		return instance;
	}

	public static void onCoreShadersLoaded(ResourceManager resourceManager) {
		hasServerTextShader = resourceManager
			.listResources("shaders/core", id -> id.toString().startsWith("minecraft:shaders/core/rendertype_text"))
			.values().stream().anyMatch(ResourcePackTextRenderer::isFromServer);
	}

	/**
	 * This leaves out the packs that players pick themselves: many of those replace the text shaders, but only to recolor text in menus.
	 */
	private static boolean isFromServer(Resource resource) {
		PackSource source = resource.source().location().source();

		return source == PackSource.SERVER || source == PackSource.WORLD;
	}

	/**
	 * @param bobbing the part of the projection matrix that is moved to the model view matrix for shader packs
	 */
	public void beginLevel(Matrix4fc projection, Matrix4fc bobbing, Quaternionfc cameraRotation) {
		active = hasServerTextShader;

		if (active) {
			projection.mul(bobbing, this.projection);
			modelView.rotation(cameraRotation);
		}
	}

	public void takeText(SubmitNodeStorage level) {
		if (!active) {
			return;
		}

		for (int order : level.getSubmitsPerOrder().keySet()) {
			SubmitNodeCollection from = level.order(order);
			SubmitNodeCollection to = submits.order(order);
			NameTagFeatureRenderer.Storage nameTags = from.getNameTagSubmits();

			move(nameTags.nameTagSubmitsSeethrough, to.getNameTagSubmits().nameTagSubmitsSeethrough);
			move(nameTags.nameTagSubmitsNormal, to.getNameTagSubmits().nameTagSubmitsNormal);
			move(from.getTextSubmits(), to.getTextSubmits());
			moveBackgrounds(RenderTypes.textBackground(), from.getCustomGeometrySubmits(), to.getCustomGeometrySubmits());
			moveBackgrounds(RenderTypes.textBackgroundSeeThrough(), from.getCustomGeometrySubmits(), to.getCustomGeometrySubmits());
		}
	}

	private static <T> void move(List<T> from, List<T> to) {
		to.addAll(from);
		from.clear();
	}

	private static void moveBackgrounds(RenderType type, CustomFeatureRenderer.Storage from, CustomFeatureRenderer.Storage to) {
		List<SubmitNodeStorage.CustomGeometrySubmit> backgrounds = from.customGeometrySubmits.remove(type);

		if (backgrounds != null) {
			to.customGeometrySubmits.put(type, backgrounds);
		}
	}

	public void endLevel() {
		if (!active) {
			return;
		}

		active = false;

		if (!(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline)) {
			return;
		}

		RenderTarget main = Minecraft.getInstance().getMainRenderTarget();

		// Vanilla draws text before water and glass, so these can't hide it
		RenderSystem.getDevice().createCommandEncoder()
			.copyTextureToTexture(pipeline.getOpaqueDepthTexture(), main.getDepthTexture(), 0, 0, 0, 0, 0, main.width, main.height);

		RenderSystem.backupProjectionMatrix();
		RenderSystem.setProjectionMatrix(projectionBuffer.getBuffer(projection), ProjectionType.PERSPECTIVE);
		RenderSystem.getModelViewStack().pushMatrix().mul(modelView);

		dispatcher.renderAllFeatures();
		buffers.bufferSource().endBatch();

		RenderSystem.getModelViewStack().popMatrix();
		RenderSystem.restoreProjectionMatrix();
	}
}
