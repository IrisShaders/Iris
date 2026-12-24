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
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.CustomFeatureRenderer;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.feature.NameTagFeatureRenderer;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;
import net.minecraft.client.renderer.feature.phase.FeatureRenderPhase;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector4f;

import java.util.ArrayList;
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

	private final SubmitNodeStorage text = new SubmitNodeStorage();
	private final SubmitNodeStorage models = new SubmitNodeStorage();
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

	public static void onCoreShadersLoaded(ResourceManager resourceManager) {
		hasServerTextShader = resourceManager
			.listResources("shaders/core", id -> id.toString().startsWith("minecraft:shaders/core/text"))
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
			SubmitNodeCollection to = text.order(order);
			boolean hasText = moveText(from.nameTags, to.nameTags);
			hasText |= moveText(from.seeThroughNameTags, to.seeThroughNameTags);
			hasText |= moveText(from.texts, to.texts);
			hasText |= moveText(from.translucentCustomGeometry, to.translucentCustomGeometry);

			if (hasText) {
				// Vanilla draws these before the text, so they can hide it
				copy(from.translucentModels, models.order(order).translucentModels);
				active = true;
			}
		}
	}

	private static <T extends SubmitNode> boolean moveText(FeatureRenderPhase<T> from, FeatureRenderPhase<T> to) {
		for (T submit : drain(from)) {
			if (isText(submit)) {
				to.submit(submit);
			} else {
				from.submit(submit);
			}
		}

		return !to.isEmpty();
	}

	private static boolean isText(SubmitNode submit) {
		if (submit instanceof CustomFeatureRenderer.Submit custom) {
			return custom.renderType() == RenderTypes.textBackground() || custom.renderType() == RenderTypes.textBackgroundSeeThrough();
		}

		return submit instanceof TextFeatureRenderer.Submit || submit instanceof NameTagFeatureRenderer.Submit;
	}

	private static <T extends SubmitNode> void copy(FeatureRenderPhase<T> from, FeatureRenderPhase<T> to) {
		for (T submit : drain(from)) {
			from.submit(submit);
			to.submit(submit);
		}
	}

	@SuppressWarnings("unchecked")
	private static <T extends SubmitNode> List<T> drain(FeatureRenderPhase<T> phase) {
		List<T> submits = new ArrayList<>();

		// This also empties the phase
		phase.sortInto((submit, strictlyOrdered) -> submits.add((T) submit));

		return submits;
	}

	public void endLevel(GraphicsResourceAllocator resourceAllocator) {
		if (!active) {
			return;
		}

		active = false;

		if (!(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline)) {
			return;
		}

		FeatureRenderDispatcher dispatcher = Minecraft.getInstance().gameRenderer.featureRenderDispatcher();
		RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		var descriptor = new RenderTargetDescriptor(main.width, main.height, false, new Vector4f(), main.getColorTexture().getFormat());
		RenderTarget unusedColor = resourceAllocator.acquire(descriptor);

		// Vanilla draws text before water and glass, so these can't hide it
		RenderSystem.getDevice().createCommandEncoder()
			.copyTextureToTexture(pipeline.getOpaqueDepthTexture(), main.getDepthTexture(), 0, 0, 0, 0, 0, main.width, main.height);

		RenderSystem.backupProjectionMatrix();
		RenderSystem.setProjectionMatrix(projectionBuffer.getBuffer(projection), ProjectionType.PERSPECTIVE);
		RenderSystem.getModelViewStack().pushMatrix().mul(modelView);

		// The shader pack has already drawn these, only their depth is missing
		RenderSystem.outputColorTextureOverride = unusedColor.getColorTextureView();
		dispatcher.renderAllFeatures(models);
		RenderSystem.outputColorTextureOverride = null;

		dispatcher.renderAllFeatures(text);

		RenderSystem.getModelViewStack().popMatrix();
		RenderSystem.restoreProjectionMatrix();
		resourceAllocator.release(descriptor, unusedColor);
	}
}
