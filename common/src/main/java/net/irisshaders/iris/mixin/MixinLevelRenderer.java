package net.irisshaders.iris.mixin;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.framegraph.FrameGraphBuilder;
import com.mojang.blaze3d.framegraph.FramePass;
import com.mojang.blaze3d.resource.GraphicsResourceAllocator;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.caffeinemc.mods.sodium.client.util.GameRendererStorage;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.MojLambdas;
import net.irisshaders.iris.NeoLambdas;
import net.irisshaders.iris.compat.dh.DHCompat;
import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.helpers.MatrixUtils;
import net.irisshaders.iris.layer.IsOutlineRenderStateShard;
import net.irisshaders.iris.layer.OuterWrappedRenderType;
import net.irisshaders.iris.pathways.HandRenderer;
import net.irisshaders.iris.pathways.ResourcePackTextRenderer;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPhase;
import net.irisshaders.iris.pipeline.WorldRenderingPipeline;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.irisshaders.iris.uniforms.IrisTimeUniforms;
import net.irisshaders.iris.uniforms.SystemTimeUniforms;
import net.irisshaders.iris.vulkan.IrisVKProtection;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPassLayouts;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LevelTargetBundle;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.state.OptionsRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.util.profiling.Profiler;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.jspecify.annotations.Nullable;
import org.lwjgl.opengl.GL43C;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Group;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

import java.util.Optional;
import java.util.OptionalDouble;

@Mixin(LevelRenderer.class)
public abstract class MixinLevelRenderer {
	private static final String CLEAR = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(IZ)V";
	private static final String RENDER_SKY = "Lnet/minecraft/client/renderer/LevelRenderer;renderSky(Lcom/mojang/blaze3d/vertex/PoseStack;" + "Lorg/joml/Matrix4f;FLnet/minecraft/client/Camera;ZLjava/lang/Runnable;)V";
	private static final String RENDER_CLOUDS = "Lnet/minecraft/client/renderer/LevelRenderer;renderClouds" + "(Lcom/mojang/blaze3d/vertex/PoseStack;Lorg/joml/Matrix4f;FDDD)V";
	private static final String RENDER_WEATHER = "Lnet/minecraft/client/renderer/LevelRenderer;renderSnowAndRain" + "(Lnet/minecraft/client/renderer/LightTexture;FDDD)V";
	@Unique
	private final Matrix4f iris$modelMatrix = new Matrix4f();
	@Unique
	private WorldRenderingPipeline pipeline;
	@Shadow
	private RenderBuffers renderBuffers;
	@Shadow
	@Final
	private LevelTargetBundle targets;
	@Shadow
	@Final
	private LevelRenderState levelRenderState;
	@Shadow
	@Final
	private OptionsRenderState optionsRenderState;
	@Shadow
	@Final
	private CloudRenderer cloudRenderer;
	@Shadow
	@Final
	private SubmitNodeStorage submitNodeStorage;

	@Shadow
	protected abstract boolean shouldRenderSky();

	@Shadow
	private @Nullable SkyRenderer skyRenderer;
	@Unique
	private boolean warned;
	@Unique
	private boolean disableFrustumCulling;

	@Inject(method = {MojLambdas.RENDER_SKY, NeoLambdas.NEO_RENDER_SKY}, require = 1, at = @At(value = "HEAD"))
	private static void iris$beginSky(CallbackInfo ci) {
		// Use CUSTOM_SKY until levelFogColor is called as a heuristic to catch FabricSkyboxes.
		Iris.getPipelineManager().getPipeline().ifPresent(p -> p.setPhase(WorldRenderingPhase.CUSTOM_SKY));

		// We've changed the phase, but vanilla doesn't update the shader program at this point before rendering stuff,
		// so we need to manually refresh the shader program so that the correct shader override gets applied.
		// TODO: Move the injection instead
	}

	@Inject(method = {MojLambdas.RENDER_SKY, NeoLambdas.NEO_RENDER_SKY}, require = 1, at = @At(value = "RETURN"))
	private static void iris$endSky(CallbackInfo ci) {
		Iris.getPipelineManager().getPipeline().ifPresent(p -> p.setPhase(WorldRenderingPhase.NONE));
	}

	@Inject(method = "lambda$addMainPass$0", at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/Optional;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/OptionalDouble;)Lcom/mojang/renderpearl/api/commands/RenderPass;"))
	private void iris$drawDHSolid(GpuBufferSlice fogBuffer, FeatureRenderDispatcher.PreparedFrame featureFrame,
		boolean useImprovedTransparency, ChunkSectionsToRender chunkSectionsToRender, boolean hasAlwaysOnTopGizmos,
		boolean consistentDepthRequired, CallbackInfo ci) {
		boolean shouldRenderSky = this.shouldRenderSky();
		boolean shouldRenderSkyInMainPass = !this.optionsRenderState.improvedFog && shouldRenderSky;
		GpuSampler nearestSampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
		Vector4f fogColor = this.levelRenderState.cameraRenderState.fogData.color;

		if (Iris.isPackInUseQuick() && DHCompat.hasRenderingEnabled()) {
			try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "DH Solid + Sky", RenderPassLayouts.COLOR_DEPTH, this.targets.main.get().getColorTextureView(),
				Optional.of(fogColor), this.targets.main.get().getDepthTextureView(), OptionalDouble.of(0.0f)
			)) {
			if (shouldRenderSkyInMainPass) {
					RenderSystem.bindDefaultUniforms(renderPass);
					renderPass.setUniform("WaterMaskSampler", this.targets.waterMask.get().getColorTextureView(), nearestSampler);
					if (shouldRenderSkyInMainPass) {
						this.skyRenderer.render(this.levelRenderState.skyRenderState, renderPass, fogColor);
					}
				}
			}

			DHCompat.renderLodPass(false);
		}
	}

	@ModifyArg(method = "lambda$addMainPass$0", index = 5, at = @At(value = "INVOKE", target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/Optional;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/OptionalDouble;)Lcom/mojang/renderpearl/api/commands/RenderPass;"))
	private OptionalDouble iris$removeDepth(OptionalDouble clearDepth) {
		if (Iris.isPackInUseQuick() && DHCompat.hasRenderingEnabled()) return OptionalDouble.empty();
		return clearDepth;
	}

	@WrapWithCondition(method = "lambda$addMainPass$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/SkyRenderer;render(Lnet/minecraft/client/renderer/state/level/SkyRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lorg/joml/Vector4f;)V"))
	private boolean iris$skipSkyWithDH(SkyRenderer instance, SkyRenderState state, RenderPass renderPass, Vector4f fogColor) {
		if (DHCompat.hasRenderingEnabled() && Iris.isPackInUseQuick()) return false;
		return true;
	}

	// Begin shader rendering after buffers have been cleared.
	// At this point we've ensured that Minecraft's main framebuffer is cleared.
	// This is important or else very odd issues will happen with shaders that have a final pass that doesn't write to
	// all pixels.
	@Inject(method = "render", at = @At("HEAD"))
	private void iris$setupPipeline(GraphicsResourceAllocator resourceAllocator, boolean renderOutline, CameraRenderState cameraState,
		GpuBufferSlice fogBuffer, boolean consistentDepthRequired, CallbackInfo ci) {
		DHCompat.checkFrame();

		iris$modelMatrix.set(cameraState.viewRotationMatrix);

		IrisTimeUniforms.updateTime();
		CapturedRenderingState.INSTANCE.setGbufferModelView(cameraState.viewRotationMatrix);
		CapturedRenderingState.INSTANCE.setGbufferProjection(
			MatrixUtils.undoRevZ(new Matrix4f(((GameRendererStorage) Minecraft.getInstance().gameRenderer).sodium$getProjectionMatrix())));
		float fakeTickDelta = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		CapturedRenderingState.INSTANCE.setTickDelta(fakeTickDelta);
		if (((CloudRendererAccessor) this.cloudRenderer).getTexture() != null) {
			CapturedRenderingState.INSTANCE.setCloudTime(
				(this.levelRenderState.gameTime % (((CloudRendererAccessor) this.cloudRenderer).getTexture()
					.width() * 400) + fakeTickDelta) * 0.03F);
		} else {
			CapturedRenderingState.INSTANCE.setCloudTime(0);
		}

		pipeline = Iris.getPipelineManager().preparePipeline(Iris.getCurrentDimension());
		if (pipeline instanceof IrisRenderingPipeline) {
			this.optionsRenderState.improvedFog = false;
		}

		this.disableFrustumCulling = pipeline.shouldDisableFrustumCulling();

		this.pipeline.beginLevelRendering();
		pipeline.setPhase(WorldRenderingPhase.NONE);
		IrisRenderSystem.backupAndDisableCullingState(pipeline.shouldDisableOcclusionCulling());

		if (Iris.shouldActivateWireframe() && Minecraft.getInstance().isLocalServer()) {
			IrisRenderSystem.setPolygonMode(GL43C.GL_LINE);
		}
	}

	@Inject(method = "render", at = @At(value = "FIELD",
		target = "Lnet/minecraft/client/renderer/LevelTargetBundle;main:Lcom/mojang/blaze3d/resource/ResourceHandle;",
		opcode = Opcodes.PUTFIELD, shift = At.Shift.AFTER))
	private void iris$beginLevelRender(GraphicsResourceAllocator resourceAllocator, boolean renderOutline, CameraRenderState cameraState,
		GpuBufferSlice fogBuffer, boolean consistentDepthRequired, CallbackInfo ci, @Local FrameGraphBuilder frameGraphBuilder) {
		if (!(pipeline instanceof IrisRenderingPipeline)) {
			return;
		}

		FramePass framePass = frameGraphBuilder.addPass("iris_setup");
		this.targets.main = framePass.readsAndWrites(this.targets.main);
		framePass.executes(() -> {
			var main = this.targets.main.get();
			RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
				main.getColorTexture(), cameraState.fogData.color, main.getDepthTexture(), 0.0);

			GpuBufferSlice params = RenderSystem.getShaderFog();
			pipeline.onBeginClear();
			RenderSystem.setShaderFog(params);
		});
	}

	@ModifyArgs(method = MojLambdas.RENDER_MAIN_PASS, at = @At(value = "INVOKE",
		target = "Lcom/mojang/renderpearl/api/commands/CommandEncoder;createRenderPass(Ljava/util/function/Supplier;"
			+ "Lcom/mojang/renderpearl/api/pipeline/RenderPassLayout;Lcom/mojang/renderpearl/api/textures/GpuTextureView;"
			+ "Ljava/util/Optional;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Ljava/util/OptionalDouble;)Lcom/mojang/renderpearl/api/commands/RenderPass;"))
	private void iris$loadMainAttachments(Args args) {
		if (pipeline instanceof IrisRenderingPipeline) {
			args.set(3, Optional.empty());
			args.set(5, OptionalDouble.empty());
		}
	}

	@WrapWithCondition(method = "executeSolid", require = 1, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/textures/GpuSampler;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender$ImprovedFogTextures;ZZ)V"))
	private boolean skipRenderChunks(ChunkSectionsToRender instance, ChunkSectionLayerGroup chunkSectionLayerGroup, RenderPass renderPass,
		GpuSampler gpuSampler, GpuTextureView gpuTextureView, ChunkSectionsToRender.ImprovedFogTextures improvedFogTextures, boolean b,
		boolean b1) {
		if (Iris.getPipelineManager().getPipelineNullable() instanceof IrisRenderingPipeline pipeline) {
			return !pipeline.skipAllRendering();
		} else {
			return true;
		}
	}

	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher;prepareFrame(Lnet/minecraft/client/renderer/SubmitNodeStorage;)Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;"))
	private void iris$takeText(CallbackInfo ci) {
		if (pipeline instanceof IrisRenderingPipeline) {
			ResourcePackTextRenderer.getInstance().takeText(this.submitNodeStorage);
		}
	}

	// Inject a bit early so that we can end our rendering before mods like VoxelMap (which inject at RETURN)
	// render their waypoint beams.
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4fStack;popMatrix()Lorg/joml/Matrix4fStack;"))
	private void iris$endLevelRender(GraphicsResourceAllocator resourceAllocator, boolean renderOutline, CameraRenderState cameraState,
		GpuBufferSlice fogBuffer, boolean consistentDepthRequired, CallbackInfo ci) {
		HandRenderer.getInstance().renderTranslucent(cameraState.viewRotationMatrix, cameraState.cameraEntityPartialTicks,
			Minecraft.getInstance().gameRenderer.mainCamera(), this.levelRenderState.cameraRenderState,
			Minecraft.getInstance().gameRenderer, this.pipeline);
		Profiler.get().popPush("iris_final");

		if (Iris.shouldActivateWireframe() && Minecraft.getInstance().isLocalServer()) {
			IrisRenderSystem.setPolygonMode(GL43C.GL_FILL);
		}
		pipeline.finalizeLevelRendering();
		pipeline = null;

		if (!warned) {
			warned = true;
			Iris.getUpdateChecker().getBetaInfo().ifPresent(info -> Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(
				Component.literal("A new beta is out for Iris " + info.betaTag + ". Please redownload it.")
					.withStyle(ChatFormatting.BOLD, ChatFormatting.RED)));
		}

		IrisRenderSystem.restoreCullingState();

		if (SystemTimeUniforms.COUNTER.getAsInt() == 3) IrisVKProtection.weAreSafeNow();
	}

	// Do this before main pass submission so shadow maps are ready before terrain draws.
	@Group(name = "that", min = 1, max = 1)
	@Inject(require = 0, method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;" + "addMainPass" + "(Lcom/mojang/blaze3d/framegraph/FrameGraphBuilder;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;" + "Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Z)V"))
	private void iris$renderTerrainShadows(GraphicsResourceAllocator resourceAllocator, boolean renderOutline,
		CameraRenderState cameraState, GpuBufferSlice fogBuffer, boolean consistentDepthRequired, CallbackInfo ci) {
		if (Iris.isPackInUseQuick()) {
			pipeline.renderShadows((LevelRendererAccessor) this, Minecraft.getInstance().gameRenderer.mainCamera(),
				this.levelRenderState.cameraRenderState);
		}
	}

	// TODO IMS 1.21.2
	//@ModifyVariable(method = "renderSky", at = @At(value = "HEAD"), index = 5, argsOnly = true)
	private boolean iris$alwaysRenderSky(boolean value) {
		return false;
	}

	@Inject(method = "executeOutline", at = @At("HEAD"))
	private void iris$renderDhTranslucentWithoutShaders(CallbackInfo ci) {
		if (!(this.pipeline instanceof IrisRenderingPipeline)) {
			DHCompat.renderLodPass(true);
		}
	}

	@WrapOperation(method = {"executeSolid", "executeClassicTransparency"}, require = 2, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;renderGroup(Lnet/minecraft/client/renderer/chunk/ChunkSectionLayerGroup;Lcom/mojang/renderpearl/api/commands/RenderPass;Lcom/mojang/renderpearl/api/textures/GpuSampler;Lcom/mojang/renderpearl/api/textures/GpuTextureView;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender$ImprovedFogTextures;ZZ)V"))
	private void iris$beginTerrainLayer(ChunkSectionsToRender instance, ChunkSectionLayerGroup group,
		RenderPass renderPass, GpuSampler gpuSampler, GpuTextureView gpuTextureView,
		ChunkSectionsToRender.ImprovedFogTextures improvedFogTextures, boolean b, boolean b1, Operation<Void> original) {
		pipeline.setPhase(WorldRenderingPhase.fromTerrainRenderType(group));
		original.call(instance, group, renderPass, gpuSampler, gpuTextureView, improvedFogTextures, b, b1);
		pipeline.setPhase(WorldRenderingPhase.NONE);
	}

	// Fixes depth being messed up with chunk borders with shaders
	@WrapOperation(method = "executeAlwaysOnTop", require = 1, at = @At(value = "INVOKE", target = "Ljava/util/OptionalDouble;of(D)Ljava/util/OptionalDouble;"))
	private OptionalDouble iris$keepMainDepth(double clearDepth, Operation<OptionalDouble> original, @Local(argsOnly = true) boolean consistentDepthRequired) {
		if (Iris.isPackInUseQuick() && !consistentDepthRequired) {
			return OptionalDouble.empty();
		}

		return original.call(clearDepth);
	}

	// hate you neoforge

	@Inject(method = "executeClassicTransparency", at = {
		@At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/CloudRenderer;render(Lnet/minecraft/client/CloudStatus;Lcom/mojang/renderpearl/api/commands/RenderPass;)V"),
		@At(value = "INVOKE", target = "Lnet/neoforged/neoforge/client/CustomCloudsRenderer;renderClouds(Lnet/minecraft/client/renderer/state/level/LevelRenderState;Lnet/minecraft/client/CloudStatus;Lorg/joml/Matrix4fc;Lcom/mojang/renderpearl/api/commands/RenderPass;)Z", remap = false)
	})
	private void iris$beginClouds(CallbackInfo ci) {
		pipeline.setPhase(WorldRenderingPhase.CLOUDS);
	}

	@Inject(method = "executeClassicTransparency", require = 1, at = {
		@At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/WeatherEffectRenderer;render(Lnet/minecraft/client/renderer/state/level/WeatherRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/client/renderer/oit/OitStage;)V"),
		@At(value = "INVOKE", target = "Lnet/neoforged/neoforge/client/CustomWeatherEffectRenderer;renderSnowAndRain(Lnet/minecraft/client/renderer/state/level/LevelRenderState;Lnet/minecraft/client/renderer/state/level/WeatherRenderState;Lnet/minecraft/world/phys/Vec3;Lcom/mojang/renderpearl/api/commands/RenderPass;)Z", remap = false)
	})
	private void iris$beginWeather(CallbackInfo ci) {
		pipeline.setPhase(WorldRenderingPhase.RAIN_SNOW);
	}


	@Inject(method = "executeClassicTransparency", require = 1, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/WorldBorderRenderer;render(Lnet/minecraft/client/renderer/state/level/WorldBorderRenderState;Lcom/mojang/renderpearl/api/commands/RenderPass;Lnet/minecraft/world/phys/Vec3;DLnet/minecraft/client/renderer/oit/OitStage;)V"))
	private void iris$beginWorldBorder(CallbackInfo ci) {
		pipeline.setPhase(WorldRenderingPhase.WORLD_BORDER);
	}

	@Inject(method = "executeClassicTransparency", require = 1, at = @At(value = "RETURN"))
	private void iris$endWeather(CallbackInfo ci) {
		pipeline.setPhase(WorldRenderingPhase.NONE);
	}

	//	@Inject(method = { MojLambdas.RENDER_MAIN_PASS, NeoLambdas.NEO_RENDER_MAIN_PASS }, require = 1, at = @At(value = "INVOKE", target
	//	= "deb"))
	private void iris$setDebugRenderStage(CallbackInfo ci) {
		pipeline.setPhase(WorldRenderingPhase.DEBUG);
	}

	//	@Inject(method = { MojLambdas.RENDER_MAIN_PASS, NeoLambdas.NEO_RENDER_MAIN_PASS }, require = 1, at = @At(value = "INVOKE", target
	//	= "Lnet/minecraft/client/renderer/debug/DebugRenderer;render(Lcom/mojang/blaze3d/vertex/PoseStack;
	//	Lnet/minecraft/client/renderer/culling/Frustum;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;DDDZ)V", shift = At
	//	.Shift.AFTER))
	private void iris$resetDebugRenderStage(CallbackInfo ci) {
		pipeline.setPhase(WorldRenderingPhase.NONE);
	}

	@ModifyArg(method = "submitBlockOutline", index = 2, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer" + "/LevelRenderer;submitHitOutline(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;" + "Lnet/minecraft/client/renderer/rendertype/RenderType;Lnet/minecraft/client/renderer/state/level/BlockOutlineRenderState;IFZ)V"))
	private RenderType iris$beginBlockOutline(RenderType type) {
		return new OuterWrappedRenderType("iris:is_outline", type, IsOutlineRenderStateShard.INSTANCE);
	}

	@WrapOperation(method = MojLambdas.RENDER_MAIN_PASS, require = 1, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/LevelRenderer;executeClassicTransparency(Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender;Lnet/minecraft/client/renderer/chunk/ChunkSectionsToRender$ImprovedFogTextures;Lnet/minecraft/client/renderer/feature/FeatureRenderDispatcher$PreparedFrame;Lcom/mojang/renderpearl/api/commands/RenderPass;Z)V"))
	private void iris$beginTranslucents(LevelRenderer instance, ChunkSectionsToRender chunkSectionsToRender,
		ChunkSectionsToRender.ImprovedFogTextures improvedFogTextures, FeatureRenderDispatcher.PreparedFrame preparedFrame,
		RenderPass renderPass, boolean b, Operation<Void> original) {
		if (!(pipeline instanceof IrisRenderingPipeline)) {
			original.call(instance, chunkSectionsToRender, improvedFogTextures, preparedFrame, renderPass, b);
			return;
		}

		renderPass.close();

		pipeline.beginHand();
		HandRenderer.getInstance()
			.renderSolid(this.iris$modelMatrix, Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(true),
				Minecraft.getInstance().gameRenderer.mainCamera(), this.levelRenderState.cameraRenderState,
				Minecraft.getInstance().gameRenderer, this.pipeline);
		Profiler.get().popPush("iris_pre_translucent");
		pipeline.beginTranslucents();

		try (var newPass = RenderSystem.getDevice().createCommandEncoder()
			.createRenderPass(() -> "Terrain", RenderPassLayouts.COLOR_DEPTH,
				Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView(),
				Optional.empty(), Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTextureView(), OptionalDouble.empty())) {
			original.call(instance, chunkSectionsToRender, improvedFogTextures, preparedFrame, newPass, b);
		}
	}
}
