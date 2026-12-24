package net.irisshaders.iris.pathways;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.irisshaders.batchedentityrendering.impl.FullyBufferedMultiBufferSource;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.vertices.ImmediateState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Quaternionfc;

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
	public static final ResourcePackTextRenderer INSTANCE = new ResourcePackTextRenderer();

	private final FullyBufferedMultiBufferSource bufferSource = new FullyBufferedMultiBufferSource();
	private final Matrix4f projection = new Matrix4f();
	private final Matrix4f modelView = new Matrix4f();
	private float fogStart;
	private boolean hasServerTextShader;
	private @Nullable IrisRenderingPipeline pipeline;

	public void onCoreShadersLoaded(ResourceManager resourceManager) {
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
		if (hasServerTextShader) {
			projection.mul(bobbing, this.projection);
			modelView.rotation(cameraRotation);
		}
	}

	public void takeText(FullyBufferedMultiBufferSource level, WorldRenderingPipeline pipeline) {
		this.pipeline = hasServerTextShader && pipeline instanceof IrisRenderingPipeline irisPipeline ? irisPipeline : null;
		fogStart = RenderSystem.getShaderFogStart();

		level.setTextBufferSource(this.pipeline != null ? bufferSource : null);
	}

	/**
	 * Called right before water and glass are drawn. Vanilla draws text before these, so they can't hide it.
	 */
	public void copyDepth() {
		if (pipeline != null) {
			pipeline.copyTextDepth();
		}
	}

	public void endLevel() {
		if (pipeline == null) {
			return;
		}

		pipeline.restoreTextDepth();
		pipeline = null;

		Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
		// Vanilla turns the fog off at the end of the level, and only changes this for it
		RenderSystem.setShaderFogStart(fogStart);
		RenderSystem.backupProjectionMatrix();
		RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
		RenderSystem.getModelViewStack().pushMatrix().mul(modelView);
		RenderSystem.applyModelViewMatrix();

		ImmediateState.renderWithExtendedVertexFormat = false;

		// RenderTypes rely on these defaults, but the shader pack's final pass has changed them
		RenderSystem.depthMask(true);
		RenderSystem.disableDepthTest();

		bufferSource.endBatch();

		ImmediateState.renderWithExtendedVertexFormat = true;
		RenderSystem.getModelViewStack().popMatrix();
		RenderSystem.applyModelViewMatrix();
		RenderSystem.restoreProjectionMatrix();
		FogRenderer.setupNoFog();
	}
}
