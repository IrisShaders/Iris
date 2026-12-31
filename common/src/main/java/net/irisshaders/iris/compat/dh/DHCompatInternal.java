package net.irisshaders.iris.compat.dh;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import com.seibel.distanthorizons.api.DhApi;
import com.seibel.distanthorizons.api.enums.rendering.EDhApiTerrainRenderPass;
import com.seibel.distanthorizons.api.interfaces.render.IDhApiRenderableBoxGroup;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.objects.IDhApiTerrainBufferContainer;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeBufferRenderEvent;
import com.seibel.distanthorizons.api.methods.events.abstractEvents.DhApiBeforeRenderPassEvent;
import com.seibel.distanthorizons.api.methods.events.sharedParameterObjects.DhApiRenderParam;
import com.seibel.distanthorizons.api.objects.math.DhApiVec3f;
import com.seibel.distanthorizons.api.objects.util.IDhApiReadOnlyList;
import com.seibel.distanthorizons.coreapi.DependencyInjection.ApiEventInjector;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.layer.GbufferPrograms;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPhase;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.CloudSetting;
import net.irisshaders.iris.shadows.ShadowRenderingState;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.minecraft.client.Minecraft;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public class DHCompatInternal implements AutoCloseable {
	private final IrisRenderingPipeline pipeline;
	private final List<IrisDhProgram> programs = new ArrayList<>();
	private final Vector3f modelOffset = new Vector3f();
	private final DhApiBeforeBufferRenderEvent.EventParam bufferEvent = new DhApiBeforeBufferRenderEvent.EventParam();
	private IrisDhProgram terrain;
	private IrisDhProgram water;
	private IrisDhProgram generic;
	private IrisDhProgram shadow;
	private IrisDhProgram genericShadow;
	private GpuTexture depth;
	private GpuTexture opaqueDepth;
	private GpuTextureView depthView;
	private GpuTextureView opaqueDepthView;
	private int skyLight;
	private int blockLight;
	private int renderPass;
	private int detailLevel;
	private boolean closed;

	public DHCompatInternal(IrisRenderingPipeline pipeline, boolean renderShadows) {
		this.pipeline = pipeline;
		var terrain = pipeline.getDHTerrainShader();
		if (terrain.isEmpty()) {
			return;
		}

		try {
			this.resizeDepth();
			this.terrain = this.createProgram(terrain.get(), false, false, false);
			this.water = pipeline.getDHWaterShader().map(source -> this.createProgram(source, false, false, true)).orElse(this.terrain);
			this.generic = pipeline.getDHGenericShader().map(source -> this.createProgram(source, true, false, false)).orElse(null);
			if (renderShadows && pipeline.getDHShadowShader().isPresent()) {
				var source = pipeline.getDHShadowShader().get();
				this.shadow = this.createProgram(source, false, true, false);
				this.genericShadow = this.createProgram(source, true, true, false);
			}
		} catch (RuntimeException | Error failure) {
			this.close();
			throw failure;
		}
	}

	public static DHCompatInternal current() {
		var pipeline = Iris.getPipelineManager().getPipelineNullable();
		var compat = pipeline == null ? null : pipeline.getDHCompat();
		var internal = compat == null ? null : compat.getInstance();
		return internal == null || internal.closed ? null : internal;
	}

	public static boolean hasRenderingEnabled() {
		return DhApi.Delayed.configs != null && DhApi.Delayed.configs.graphics().renderingEnabled().getValue();
	}

	public static void clearRenderDataCache() {
		if (DhApi.Delayed.renderProxy != null) {
			DhApi.Delayed.renderProxy.clearRenderDataCache();
		}
	}

	public static int getRenderDistance() {
		return DhApi.Delayed.configs == null ? Minecraft.getInstance().options.getEffectiveRenderDistance() : DhApi.Delayed.configs.graphics()
			.chunkRenderDistance().getValue() * 16;
	}

	public static float getFarPlane() {
		return (float) ((getRenderDistance() + 512) * Math.sqrt(2));
	}

	public static float getNearPlane() {
		return DhApi.Delayed.renderProxy == null ? 0.01f
			: DhApi.Delayed.renderProxy.getNearClipPlaneDistanceInBlocks(CapturedRenderingState.INSTANCE.getRealTickDelta());
	}

	private IrisDhProgram createProgram(ProgramSource source, boolean generic, boolean shadow, boolean translucent) {
		var program = new IrisDhProgram(this, this.pipeline, source, generic, shadow, translucent);
		this.programs.add(program);
		return program;
	}

	public void prepare() {
		this.programs.forEach(IrisDhProgram::prepare);
	}

	public boolean incompatiblePack() {
		return this.terrain == null;
	}

	public boolean hasShadowShader() {
		return this.shadow != null;
	}

	public void setup() {
		if (this.incompatiblePack()) {
			return;
		}
		this.resizeDepth();
	}

	private void resizeDepth() {
		var main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
		if (this.depth != null && this.depthView.getWidth(0) == main.width && this.depthView.getHeight(0) == main.height) {
			return;
		}
		this.closeDepth();
		var device = RenderSystem.getDevice();
		int usage = GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING | GpuTexture.USAGE_COPY_SRC | GpuTexture.USAGE_COPY_DST;
		this.depth = device.createTexture("DH depth", usage, GpuFormat.D32_FLOAT, main.width, main.height, 1, 1);
		this.opaqueDepth = device.createTexture("DH depth / Opaque", usage, GpuFormat.D32_FLOAT, main.width, main.height, 1, 1);
		this.depthView = device.createTextureView(this.depth);
		this.opaqueDepthView = device.createTextureView(this.opaqueDepth);
		for (var program : this.programs) {
			if (program != this.shadow && program != this.genericShadow) {
				program.getFramebuffer().addDepthAttachment(this.depth);
			}
		}
		this.clearDepth();
	}

	public void clearDepth() {
		if (this.depth == null || ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
			return;
		}
		var encoder = RenderSystem.getDevice().createCommandEncoder();
		encoder.clearDepthTexture(this.depth, 0);
	}

	public void renderTerrain(DhApiRenderParam params, EDhApiTerrainRenderPass pass, IDhApiReadOnlyList<? extends IDhApiTerrainBufferContainer> buffers) {
		boolean shadow = ShadowRenderingState.areShadowsCurrentlyBeingRendered();
		boolean opaque = pass == EDhApiTerrainRenderPass.OPAQUE || pass == EDhApiTerrainRenderPass.OPAQUE_WITHOUT_SSAO;
		var program = shadow ? this.shadow : opaque ? this.terrain : this.water;
		if (program == null) {
			return;
		}
		this.renderPass = pass == EDhApiTerrainRenderPass.OPAQUE ? 0 : pass == EDhApiTerrainRenderPass.OPAQUE_WITHOUT_SSAO ? 1 : 2;
		if (!opaque && !shadow) {
			RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(this.depth, this.opaqueDepth, 0, 0, 0, 0, 0,
				this.depthView.getWidth(0), this.depthView.getHeight(0));
		}
		ApiEventInjector.INSTANCE.fireAllEvents(DhApiBeforeRenderPassEvent.class, params);
		// Grow shared index storage before retaining buffers for the batch.
		for (int i = 0; i < buffers.size(); i++) {
			var container = buffers.get(i);
			var vertices = opaque ? (pass == EDhApiTerrainRenderPass.OPAQUE_WITHOUT_SSAO ? container.getVboWithoutSsaoWrappers() : container.getVboOpaqueWrappers()) : container.getVboTransparentWrappers();
			for (var wrapper : vertices) {
				var buffer = (IrisDhVertexBuffer) wrapper;
				if (buffer.getVertexCount() != 0) {
					buffer.getIndexBuffer();
				}
			}
		}
		var camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
		try (var batch = program.beginBatch()) {
			for (int i = 0; i < buffers.size(); i++) {
				var container = buffers.get(opaque ? i : buffers.size() - 1 - i);
				this.detailLevel = container.getDetailLevel();
				var origin = container.getMinCornerBlockPos();
				this.modelOffset.set((float) (origin.x - camera.x), (float) (origin.y - camera.y),
					(float) (origin.z - camera.z));
				this.bufferEvent.update(params, new DhApiVec3f(this.modelOffset.x, this.modelOffset.y, this.modelOffset.z));
				ApiEventInjector.INSTANCE.fireAllEvents(DhApiBeforeBufferRenderEvent.class, this.bufferEvent);
				var vertices = opaque ? (pass == EDhApiTerrainRenderPass.OPAQUE_WITHOUT_SSAO ? container.getVboWithoutSsaoWrappers() : container.getVboOpaqueWrappers()) : container.getVboTransparentWrappers();
				for (var wrapper : vertices) {
					var buffer = (IrisDhTerrainBuffer) wrapper;
					if (buffer.getVertexCount() != 0) {
						batch.draw(null, buffer.getQuadRecords(), buffer.getIndexBuffer(), buffer.getIndexType(), buffer.getIndexCount());
					}
				}
			}
		}
		if (opaque && !shadow) {
			RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(this.depth, this.opaqueDepth, 0, 0, 0, 0, 0,
				this.depthView.getWidth(0), this.depthView.getHeight(0));
		}
	}

	public void renderGeneric(IDhApiRenderableBoxGroup group) {
		boolean shadow = ShadowRenderingState.areShadowsCurrentlyBeingRendered();
		var program = shadow ? this.genericShadow : this.generic;
		boolean cloud = group.getResourceLocationPath().equalsIgnoreCase("Clouds");
		if (program == null || cloud && this.avoidRenderingClouds()) {
			return;
		}
		var buffer = (IrisDhGenericBuffer) group.getRenderVertexBufferContainer();
		if (buffer.getVertexCount() == 0) {
			return;
		}
		var camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
		var origin = group.getOriginBlockPos();
		this.modelOffset.set((float) (origin.x - camera.x), (float) (origin.y - camera.y), (float) (origin.z - camera.z));
		this.skyLight = group.getSkyLight();
		this.blockLight = group.getBlockLight();
		this.renderPass = -1;
		this.detailLevel = -1;
		if (cloud) {
			GbufferPrograms.setOverridePhase(WorldRenderingPhase.CLOUDS);
		}
		program.draw(buffer.getVertexBuffer(), buffer.getIndexBuffer(), buffer.getIndexType(), buffer.getIndexCount());
		GbufferPrograms.setOverridePhase(null);
	}

	private boolean avoidRenderingClouds() {
		return this.pipeline.getDHCloudSetting() == CloudSetting.OFF || (this.pipeline.getDHCloudSetting() == CloudSetting.DEFAULT && this.pipeline.getCloudSetting() == CloudSetting.OFF);
	}

	public GpuTextureView getDepthTexture(boolean opaque) {
		return opaque ? this.opaqueDepthView : this.depthView;
	}

	public GpuTextureView getBlockAtlas() {
		var atlas = IrisBlockTextureAtlas.INSTANCE.getView();
		return atlas == null ? this.pipeline.getWhitePixel().getTextureView() : atlas;
	}

	public Vector3f getModelOffset() {
		return this.modelOffset;
	}

	public int getSkyLight() {
		return this.skyLight;
	}

	public int getBlockLight() {
		return this.blockLight;
	}

	public int getRenderPass() {
		return this.renderPass;
	}

	public int getDetailLevel() {
		return this.detailLevel;
	}

	private void closeDepth() {
		if (this.depth != null) {
			this.depthView.close();
			this.opaqueDepthView.close();
			this.depth.close();
			this.opaqueDepth.close();
		}
	}

	@Override
	public void close() {
		if (this.closed) {
			return;
		}
		this.closed = true;
		this.programs.forEach(IrisDhProgram::close);
		this.programs.clear();
		this.closeDepth();
	}
}
