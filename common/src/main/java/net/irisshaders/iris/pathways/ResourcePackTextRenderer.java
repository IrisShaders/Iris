package net.irisshaders.iris.pathways;

import com.mojang.blaze3d.ProjectionType;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.resource.RenderTargetDescriptor;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import net.minecraft.client.renderer.SubmitNodeCollection;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.feature.TextFeatureRenderer;
import net.minecraft.client.renderer.feature.phase.FeatureRenderPhase;
import net.minecraft.client.renderer.feature.submit.SubmitNode;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.repository.PackSource;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalDouble;

/**
 * Draws the text in the world with the text shader of the server's resource pack, if it has one.
 * <p>
 * Servers use custom text shaders for things like animated text and screen overlays. With a shader pack these are missing, because the
 * shader pack draws the world with its own programs. The server's shader can't just take their place either: it outputs a finished color,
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

	public static void closeInstance() {
		if (instance == null) {
			return;
		}

		instance.projectionBuffer.close();
		instance = null;
	}

	public static void onCoreShadersLoaded() {
		hasServerTextShader = isFromServer("shaders/core/text.vsh") || isFromServer("shaders/core/text.fsh");
	}

	/**
	 * This leaves out the packs that players pick themselves: many of those replace the text shader, but only to recolor text in menus.
	 */
	private static boolean isFromServer(String path) {
		return Minecraft.getInstance().getResourceManager().getResource(Identifier.withDefaultNamespace(path))
			.map(resource -> resource.source().location().source())
			.filter(source -> source == PackSource.SERVER || source == PackSource.WORLD)
			.isPresent();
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

		active = moveText(level.seeThrough(), text.seeThrough());

		for (int order : level.getSubmitsPerOrder().keySet()) {
			SubmitNodeCollection from = level.order(order);
			SubmitNodeCollection to = text.order(order);
			boolean hasText = moveText(from.solid, to.solid);
			hasText |= moveText(from.nameTags, to.nameTags);
			hasText |= moveText(from.texts, to.texts);

			if (hasText) {
				// Vanilla draws these before the text, so they can hide it
				copyModels(from.translucentModels, models.order(order).translucentModels);
				active = true;
			}
		}
	}

	private static <T extends SubmitNode> boolean moveText(FeatureRenderPhase<T> from,
		FeatureRenderPhase<? super TextFeatureRenderer.Submit> to) {
		for (T submit : drain(from)) {
			if (submit instanceof TextFeatureRenderer.Submit text) {
				to.submit(text);
			} else {
				from.submit(submit);
			}
		}

		return !to.isEmpty();
	}

	private static <T extends SubmitNode> void copyModels(FeatureRenderPhase<T> from,
		FeatureRenderPhase<? super ModelFeatureRenderer.Submit<?>> to) {
		for (T submit : drain(from)) {
			from.submit(submit);

			if (submit instanceof ModelFeatureRenderer.Submit<?> model) {
				to.submit(model);
			}
		}
	}

	@SuppressWarnings("unchecked")
	private static <T extends SubmitNode> List<T> drain(FeatureRenderPhase<T> phase) {
		List<T> submits = new ArrayList<>();

		// This also empties the phase
		phase.sortInto((submit, strictlyOrdered) -> submits.add((T) submit));

		return submits;
	}

	/**
	 * @param consistentDepthRequired whether there are post effects, which can read the depth of the level
	 */
	public void endLevel(GraphicsResourceAllocator resourceAllocator, boolean consistentDepthRequired) {
		if (!active) {
			return;
		}

		active = false;

		if (!(Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline)) {
			return;
		}

		RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		GpuTexture opaqueDepth = pipeline.getOpaqueDepthTexture();
		var descriptor = new RenderTargetDescriptor(main.width, main.height,
			new RenderTargetDescriptor.TextureProperties(null, main.getColorTexture().getFormat()),
			new RenderTargetDescriptor.TextureProperties(null, opaqueDepth.getFormat()));
		RenderTarget target = resourceAllocator.acquire(descriptor);

		// Vanilla draws text before water and glass, so these can't hide it. This has to be a copy, because text writes depth as well, and
		// shader packs may still read the original in the next frame.
		RenderSystem.getDevice().createCommandEncoder()
			.copyTextureToTexture(opaqueDepth, target.getDepthTexture(), 0, 0, 0, 0, 0, main.width, main.height);

		RenderSystem.backupProjectionMatrix();
		RenderSystem.setProjectionMatrix(projectionBuffer.getBuffer(projection), ProjectionType.PERSPECTIVE);
		RenderSystem.getModelViewStack().pushMatrix().mul(modelView);

		FeatureRenderDispatcher dispatcher = Minecraft.getInstance().gameRenderer.featureRenderDispatcher();

		// The shader pack has already drawn these, only their depth is missing
		try (FeatureRenderDispatcher.PreparedFrame frame = dispatcher.prepareFrame(models)) {
			draw(frame, target.getColorTextureView(), target.getDepthTextureView());
		}

		try (FeatureRenderDispatcher.PreparedFrame frame = dispatcher.prepareFrame(text)) {
			draw(frame, main.getColorTextureView(), target.getDepthTextureView());

			if (consistentDepthRequired) {
				// In vanilla, the depth that post effects get includes the text. Its color is already there.
				draw(frame, target.getColorTextureView(), main.getDepthTextureView());
			}
		}

		RenderSystem.getModelViewStack().popMatrix();
		RenderSystem.restoreProjectionMatrix();
		resourceAllocator.release(descriptor, target);
	}

	private static void draw(FeatureRenderDispatcher.PreparedFrame frame, GpuTextureView color, GpuTextureView depth) {
		try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder()
			.createRenderPass(() -> "Resource pack text", color, Optional.empty(), depth, OptionalDouble.empty())) {
			RenderSystem.bindDefaultUniforms(renderPass);
			FeatureRenderDispatcher.renderAllFeatures(renderPass, frame);
		}
	}
}
