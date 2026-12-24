package net.irisshaders.iris.pathways;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.resource.RenderTargetDescriptor;
import com.mojang.blaze3d.systems.RenderSystem;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.feature.NameTagFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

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

	private final FeatureRenderDispatcher text = createDispatcher();
	private final FeatureRenderDispatcher models = createDispatcher();
	private final ProjectionMatrixBuffer projectionBuffer = new ProjectionMatrixBuffer("resource pack text (Iris)");
	private final Matrix4f projection = new Matrix4f();
	private final Matrix4f modelView = new Matrix4f();
	private boolean active;

	public static ResourcePackTextRenderer getInstance() {
		if (instance == null) {
			instance = new ResourcePackTextRenderer();
		}

		return instance;
	}

	private static FeatureRenderDispatcher createDispatcher() {
		Minecraft minecraft = Minecraft.getInstance();
		RenderBuffers buffers = minecraft.renderBuffers();

		return new FeatureRenderDispatcher(new SubmitNodeStorage(), minecraft.getModelManager(), buffers.bufferSource(),
			minecraft.getAtlasManager(), buffers.outlineBufferSource(), buffers.crumblingBufferSource(), minecraft.font,
			minecraft.gameRenderer.getGameRenderState());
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
	public void beginLevel(CameraRenderState camera, Matrix4fc bobbing) {
		active = hasServerTextShader;

		if (active) {
			camera.projectionMatrix.mul(bobbing, projection);
			modelView.set(camera.viewRotationMatrix);
		}
	}

	public void takeText(SubmitNodeStorage level) {
		if (!active) {
			return;
		}

		active = false;

		for (int order : level.getSubmitsPerOrder().keySet()) {
			SubmitNodeCollection from = level.order(order);
			SubmitNodeCollection to = text.getSubmitNodeStorage().order(order);
			NameTagFeatureRenderer.Storage nameTags = from.getNameTagSubmits();
			boolean hasText = move(nameTags.nameTagSubmitsSeethrough, to.getNameTagSubmits().nameTagSubmitsSeethrough);
			hasText |= move(nameTags.nameTagSubmitsNormal, to.getNameTagSubmits().nameTagSubmitsNormal);
			hasText |= move(from.getTextSubmits(), to.getTextSubmits());
			hasText |= moveBackgrounds(RenderTypes.textBackground(), from.getCustomGeometrySubmits(), to.getCustomGeometrySubmits());
			hasText |= moveBackgrounds(RenderTypes.textBackgroundSeeThrough(), from.getCustomGeometrySubmits(),
				to.getCustomGeometrySubmits());

			if (hasText) {
				// Vanilla draws these before the text, so they can hide it
				copyModels(from.getModelSubmits(), models.getSubmitNodeStorage().order(order).getModelSubmits());
				active = true;
			}
		}
	}

	private static <T> boolean move(List<T> from, List<T> to) {
		to.addAll(from);
		from.clear();

		return !to.isEmpty();
	}

	private static boolean moveBackgrounds(RenderType type, CustomFeatureRenderer.Storage from, CustomFeatureRenderer.Storage to) {
		List<SubmitNodeStorage.CustomGeometrySubmit> backgrounds = from.translucentCustomGeometrySubmits.remove(type);

		if (backgrounds == null) {
			return false;
		}

		to.translucentCustomGeometrySubmits.put(type, backgrounds);

		return !backgrounds.isEmpty();
	}

	private static void copyModels(ModelFeatureRenderer.Storage from, ModelFeatureRenderer.Storage to) {
		for (SubmitNodeStorage.TranslucentModelSubmit<?> submit : from.translucentModelSubmits) {
			to.add(submit.renderType(), withoutOutline(submit.modelSubmit()));
		}
	}

	/**
	 * The outline and the breaking animation are drawn along with a model, but the level has these already.
	 */
	private static <S> SubmitNodeStorage.ModelSubmit<S> withoutOutline(SubmitNodeStorage.ModelSubmit<S> model) {
		return new SubmitNodeStorage.ModelSubmit<>(model.pose(), model.model(), model.state(), model.lightCoords(), model.overlayCoords(),
			model.tintedColor(), model.sprite(), 0, null);
	}

	public void endLevel(GraphicsResourceAllocator resourceAllocator) {
		if (!active) {
			return;
		}

		active = false;

		if (!(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline)) {
			return;
		}

		RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
		var descriptor = new RenderTargetDescriptor(main.width, main.height, false, 0);
		RenderTarget unusedColor = resourceAllocator.acquire(descriptor);

		// Vanilla draws text before water and glass, so these can't hide it
		RenderSystem.getDevice().createCommandEncoder()
			.copyTextureToTexture(pipeline.getOpaqueDepthTexture(), main.getDepthTexture(), 0, 0, 0, 0, 0, main.width, main.height);

		RenderSystem.backupProjectionMatrix();
		RenderSystem.setProjectionMatrix(projectionBuffer.getBuffer(projection), ProjectionType.PERSPECTIVE);
		RenderSystem.getModelViewStack().pushMatrix().mul(modelView);

		// The shader pack has already drawn these, only their depth is missing
		RenderSystem.outputColorTextureOverride = unusedColor.getColorTextureView();
		draw(models);
		RenderSystem.outputColorTextureOverride = null;

		draw(text);

		RenderSystem.getModelViewStack().popMatrix();
		RenderSystem.restoreProjectionMatrix();
		resourceAllocator.release(descriptor, unusedColor);
	}

	private static void draw(FeatureRenderDispatcher dispatcher) {
		dispatcher.renderAllFeatures();
		Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
	}
}
