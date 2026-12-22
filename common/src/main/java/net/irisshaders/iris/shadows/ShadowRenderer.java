package net.irisshaders.iris.shadows;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.textures.AddressMode;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.viewport.ViewportProvider;
import net.caffeinemc.mods.sodium.client.util.FogStorage;
import net.caffeinemc.mods.sodium.client.util.SodiumChunkSection;
import net.caffeinemc.mods.sodium.client.world.LevelRendererExtension;
import net.caffeinemc.mods.sodium.mixin.core.render.world.FrustumAccessor;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.compat.dh.DHCompat;
import net.irisshaders.iris.gl.GLDebug;
import net.irisshaders.iris.gl.IrisRenderSystem;
import net.irisshaders.iris.gui.option.IrisVideoSettings;
import net.irisshaders.iris.mixin.LevelRendererAccessor;
import net.irisshaders.iris.mixinterface.ShadowRenderListAccess;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.pipeline.WorldRenderingPhase;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.properties.PackDirectives;
import net.irisshaders.iris.shaderpack.properties.PackShadowDirectives;
import net.irisshaders.iris.shaderpack.properties.ShadowCascadeSettings;
import net.irisshaders.iris.shaderpack.properties.ShadowCullState;
import net.irisshaders.iris.shadows.frustum.BoxCuller;
import net.irisshaders.iris.shadows.frustum.CullEverythingFrustum;
import net.irisshaders.iris.shadows.frustum.FrustumHolder;
import net.irisshaders.iris.shadows.frustum.advanced.AdvancedShadowCullingFrustum;
import net.irisshaders.iris.shadows.frustum.advanced.SafeZoneCullingFrustum;
import net.irisshaders.iris.shadows.frustum.fallback.BoxCullingFrustum;
import net.irisshaders.iris.shadows.frustum.fallback.NonCullingFrustum;
import net.irisshaders.iris.uniforms.CameraUniforms;
import net.irisshaders.iris.uniforms.CapturedRenderingState;
import net.irisshaders.iris.uniforms.CelestialUniforms;
import net.irisshaders.iris.uniforms.custom.CustomUniforms;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderBuffers;
import net.minecraft.client.renderer.SubmitNodeStorage;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.chunk.ChunkSectionLayerGroup;
import net.minecraft.client.renderer.chunk.ChunkSectionsToRender;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.util.Mth;
import net.minecraft.util.profiling.Profiler;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.TickRateManager;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalDouble;

public class ShadowRenderer {
	public static int RESOLUTION;
	public static boolean ACTIVE = false;
	public static List<BlockEntity> visibleBlockEntities;
	public static int renderDistance;
	public static Matrix4f MODELVIEW;
	public static Matrix4f PROJECTION;

	public static Frustum FRUSTUM;
	private final float halfPlaneLength;
	private final float nearPlane;
	private final float farPlane;
	private final float voxelDistance;
	private final float renderDistanceMultiplier;
	private final float entityShadowDistanceMultiplier;
	private final int resolution;
	private final float intervalSize;
	private final Float fov;
	private final ShadowRenderTargets targets;
	private final ShadowCullState packCullingState;
	private final ShadowCascadeSettings cascades;
	private final ShadowCompositeRenderer compositeRenderer;
	private final boolean shouldRenderTerrain;
	private final boolean shouldRenderTranslucent;
	private final boolean shouldRenderEntities;
	private final boolean shouldRenderPlayer;
	private final boolean shouldRenderBlockEntities;
	private final boolean shouldRenderDH;
	private final float sunPathRotation;
	private final RenderBuffers buffers;
	private final String debugStringOverall;
	private final boolean separateHardwareSamplers;
	private final boolean shouldRenderLightBlockEntities;
	private final IrisRenderingPipeline pipeline;
	private final LevelRenderState levelRenderState;
	private final SubmitNodeStorage submitNodeStorage;
	private final FeatureRenderDispatcher featureRenderDispatcher;
	private boolean packHasVoxelization;
	private FrustumHolder terrainFrustumHolder;
	private FrustumHolder entityFrustumHolder;
	private String debugStringTerrain = "(unavailable)";
	private int renderedShadowEntities = 0;
	private int renderedShadowBlockEntities = 0;

	public ShadowRenderer(IrisRenderingPipeline pipeline, ProgramSource shadow, PackDirectives directives,
		ShadowRenderTargets shadowRenderTargets, ShadowCompositeRenderer compositeRenderer, CustomUniforms customUniforms,
		boolean separateHardwareSamplers) {

		this.pipeline = pipeline;
		this.separateHardwareSamplers = separateHardwareSamplers;

		final PackShadowDirectives shadowDirectives = directives.getShadowDirectives();

		this.halfPlaneLength = shadowDirectives.getDistance();
		this.nearPlane = shadowDirectives.getNearPlane();
		this.farPlane = shadowDirectives.getFarPlane();

		this.voxelDistance = shadowDirectives.getVoxelDistance();
		this.renderDistanceMultiplier = shadowDirectives.getDistanceRenderMul();
		this.entityShadowDistanceMultiplier = shadowDirectives.getEntityShadowDistanceMul();
		this.resolution = shadowDirectives.getResolution();
		this.intervalSize = shadowDirectives.getIntervalSize();
		this.shouldRenderTerrain = shadowDirectives.shouldRenderTerrain();
		this.shouldRenderTranslucent = shadowDirectives.shouldRenderTranslucent();
		this.shouldRenderEntities = shadowDirectives.shouldRenderEntities();
		this.shouldRenderPlayer = shadowDirectives.shouldRenderPlayer();
		this.shouldRenderBlockEntities = shadowDirectives.shouldRenderBlockEntities();
		this.shouldRenderLightBlockEntities = shadowDirectives.shouldRenderLightBlockEntities();
		this.cascades = shadowDirectives.getCascades();
		this.shouldRenderDH = shadowDirectives.isDhShadowEnabled().orElse(false) && !this.cascades.enabled();

		this.compositeRenderer = compositeRenderer;

		debugStringOverall = "half plane = " + halfPlaneLength + " meters @ " + resolution + "x" + resolution;

		this.terrainFrustumHolder = new FrustumHolder();
		this.entityFrustumHolder = new FrustumHolder();

		this.fov = shadowDirectives.getFov();
		this.targets = shadowRenderTargets;

		if (shadow != null) {
			// Assume that the shader pack is doing voxelization if a geometry shader is detected.
			// Also assume voxelization if image load / store is detected.
			this.packHasVoxelization = shadow.getGeometrySource().isPresent();
			this.packCullingState = shadowDirectives.getCullingState();
		} else {
			this.packHasVoxelization = false;
			this.packCullingState = ShadowCullState.DEFAULT;
		}

		this.sunPathRotation = directives.getSunPathRotation();

		int processors = Runtime.getRuntime().availableProcessors();
		this.buffers = new RenderBuffers(processors);

		levelRenderState = new LevelRenderState();
		submitNodeStorage = new SubmitNodeStorage();
		featureRenderDispatcher = new FeatureRenderDispatcher(buffers, Minecraft.getInstance().getModelManager(),
			Minecraft.getInstance().getAtlasManager(), Minecraft.getInstance().font,
			Minecraft.getInstance().gameRenderer.gameRenderState());
	}

	public static Matrix4f createShadowProjection(float halfPlaneLength, float nearPlane, float farPlane, Float fov) {
		if (fov != null) {
			// Legacy packs can request a perspective shadow projection.
			return ShadowMatrices.createPerspectiveMatrix(fov);
		}
		return ShadowMatrices.createOrthoMatrix(halfPlaneLength,
			Mth.equal(nearPlane, -1.0f) ? -DHCompat.getRenderDistance() * 16 : nearPlane,
			Mth.equal(farPlane, -1.0f) ? DHCompat.getRenderDistance() * 16 : farPlane);
	}

	public static PoseStack createShadowModelView(float sunPathRotation, float intervalSize, float nearPlane, float farPlane) {
		// Determine the camera position
		Vector3d cameraPos = CameraUniforms.getUnshiftedCameraPosition();

		double cameraX = cameraPos.x;
		double cameraY = cameraPos.y;
		double cameraZ = cameraPos.z;

		// Set up our modelview matrix stack
		PoseStack modelView = new PoseStack();
		ShadowMatrices.createModelViewMatrix(modelView, getShadowAngle(), intervalSize, sunPathRotation, cameraX, cameraY, cameraZ,
			nearPlane, farPlane);

		return modelView;
	}

	private static ClientLevel getLevel() {
		return Objects.requireNonNull(Minecraft.getInstance().level);
	}

	public static float getSunAngle(boolean sun) {
		float currentAngle = Minecraft.getInstance().gameRenderer.mainCamera().attributeProbe()
			.getValue(sun ? EnvironmentAttributes.SUN_ANGLE : EnvironmentAttributes.MOON_ANGLE,
				CapturedRenderingState.INSTANCE.getTickDelta());

		float c = currentAngle + 90.0f;

		if (c < 0) {
			c += 360;
		} else if (c > 360) {
			c -= 360;
		}

		return c;
	}

	private static float getShadowAngle() {
		float shadowAngle = getSunAngle(CelestialUniforms.isDay());

		return shadowAngle / 360.0f;
	}

	/**
	 * Fits the cascades to this frame's camera. It runs before the frame's uniforms are evaluated, so the
	 * cascade uniforms and the shadow pass read the same boxes.
	 */
	public void fitCascades() {
		if (!this.cascades.enabled()) {
			return;
		}

		Matrix4f modelView = new Matrix4f(
			createShadowModelView(this.sunPathRotation, this.intervalSize, this.nearPlane, this.farPlane).last().pose());
		ShadowCascades.fit(this.cascades, this.halfPlaneLength, this.resolution, modelView,
			CapturedRenderingState.INSTANCE.getGbufferModelView(), CapturedRenderingState.INSTANCE.getGbufferProjection(),
			CameraUniforms.getUnshiftedCameraPosition());
	}

	// Points the shadow pass at one cascade: the passes made from here draw into its tile with its projection.
	private void beginCascade(LevelRendererAccessor levelRenderer, int cascade, double cameraX, double cameraY, double cameraZ) {
		Matrix4f projection = ShadowCascades.projection(cascade);
		Frustum box = null;

		// The last and widest cascade draws the whole render list, so a pack can gather the world round the camera
		// there (shadow.culling decides what that list holds). Each other cascade draws the sections its box reaches.
		if (cascade != cascades.count() - 1) {
			box = new Frustum(MODELVIEW, new Matrix4f(ShadowCascades.uniformProjection(cascade)));
			box.prepare(cameraX, cameraY, cameraZ);
		}

		ShadowCascades.begin(cascade, box);
		IrisRenderSystem.replaceShadowProjection(projection);
		((LevelRendererExtension) levelRenderer).sodium$setMatrices(new ChunkRenderMatrices(projection, MODELVIEW));
	}

	public void setUsesImages(boolean usesImages) {
		this.packHasVoxelization = packHasVoxelization || usesImages;
	}

	private void generateMipmaps() {
		this.targets.generateMipmaps();
	}

	private FrustumHolder createShadowFrustum(float renderMultiplier, FrustumHolder holder) {
		// TODO: Cull entities / block entities with Advanced Frustum Culling even if voxelization is detected.
		String distanceInfo;
		String cullingInfo;
		if ((packCullingState == ShadowCullState.DEFAULT && packHasVoxelization) || packCullingState == ShadowCullState.DISTANCE) {
			double distance = halfPlaneLength * renderMultiplier;

			String reason;

			if (packCullingState == ShadowCullState.DISTANCE) {
				reason = "(set by shader pack)";
			} else /*if (packHasVoxelization)*/ {
				reason = "(voxelization detected)";
			}

			if (distance <= 0 || distance > Minecraft.getInstance().options.getEffectiveRenderDistance() * 16) {
				distanceInfo = "render distance = " + Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 + " blocks ";
				distanceInfo += Minecraft.getInstance()
					.isLocalServer() ? "(capped by normal render distance)" : "(capped by normal/server render distance)";
				cullingInfo = "disabled " + reason;
				return holder.setInfo(new NonCullingFrustum(), distanceInfo, cullingInfo);
			} else {
				distanceInfo = distance + " blocks (set by shader pack)";
				cullingInfo = "distance only " + reason;
				BoxCuller boxCuller = new BoxCuller(distance);
				holder.setInfo(new BoxCullingFrustum(boxCuller), distanceInfo, cullingInfo);
			}
		} else {
			BoxCuller boxCuller;

			boolean hasSafeZone = packCullingState == ShadowCullState.SAFE_ZONE;

			// Assume render multiplier is meant to be 1 if safe zone culling is on
			if (hasSafeZone && renderMultiplier < 0) {
				renderMultiplier = 1.0f;
			}

			double distance = (hasSafeZone ? voxelDistance : halfPlaneLength) * renderMultiplier;
			String setter = "(set by shader pack)";

			if (renderMultiplier < 0) {
				distance = IrisVideoSettings.shadowDistance * 16;
				setter = "(set by user)";
			}

			if (distance >= Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 && !hasSafeZone) {
				distanceInfo = "render distance = " + Minecraft.getInstance().options.getEffectiveRenderDistance() * 16 + " blocks ";
				distanceInfo += Minecraft.getInstance()
					.isLocalServer() ? "(capped by normal render distance)" : "(capped by normal/server render distance)";
				boxCuller = null;
			} else {
				distanceInfo = distance + " blocks " + setter;

				if (distance == 0.0 && !hasSafeZone) {
					cullingInfo = "no shadows rendered";
					holder.setInfo(new CullEverythingFrustum(), distanceInfo, cullingInfo);
				}

				boxCuller = new BoxCuller(distance);
			}

			cullingInfo = (hasSafeZone ? "Safe Zone" : "Advanced") + " Frustum Culling enabled";

			Vector4f shadowLightPosition = new CelestialUniforms(sunPathRotation).getShadowLightPositionInWorldSpace();

			Vector3f shadowLightVectorFromOrigin = new Vector3f(shadowLightPosition.x(), shadowLightPosition.y(), shadowLightPosition.z());

			shadowLightVectorFromOrigin.normalize();

			Matrix4f projView = ((shouldRenderDH && DHCompat.hasRenderingEnabled()) ? DHCompat.getProjection() : CapturedRenderingState.INSTANCE.getGbufferProjection()).mul(
				CapturedRenderingState.INSTANCE.getGbufferModelView(), new Matrix4f());

			if (hasSafeZone) {
				return holder.setInfo(new SafeZoneCullingFrustum(projView, PROJECTION, shadowLightVectorFromOrigin, boxCuller,
					new BoxCuller(halfPlaneLength * renderMultiplier)), distanceInfo, cullingInfo);
			} else {
				return holder.setInfo(new AdvancedShadowCullingFrustum(projView, PROJECTION, shadowLightVectorFromOrigin, boxCuller),
					distanceInfo, cullingInfo);
			}
		}

		return holder;
	}

	// i do not feel like wrapping everything right now...
	public void renderShadows(LevelRendererAccessor levelRenderer, Camera playerCamera, CameraRenderState renderState) {
		boolean wasRenderingShadows = ACTIVE;
		try {
			this.renderShadowPass(levelRenderer, playerCamera, renderState, wasRenderingShadows);
		} finally {
			ACTIVE = wasRenderingShadows;
		}
	}

	private void renderShadowPass(LevelRendererAccessor levelRenderer, Camera playerCamera, CameraRenderState renderState,
		boolean wasRenderingShadows) {
		if (IrisVideoSettings.getOverriddenShadowDistance(IrisVideoSettings.shadowDistance) == 0) {
			return;
		}

		GpuSampler theSampler = RenderSystem.getSamplerCache()
			.getSampler(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.NEAREST, FilterMode.NEAREST, true);
		playerCamera.extractRenderState(levelRenderState.cameraRenderState, Minecraft.getInstance().getDeltaTracker());
		Minecraft client = Minecraft.getInstance();

		ProfilerFiller profiler = Profiler.get();

		profiler.popPush("shadows");
		ACTIVE = true;
		RESOLUTION = resolution;

		renderDistance = (int) ((halfPlaneLength * renderDistanceMultiplier) / 16);

		if (renderDistanceMultiplier < 0) {
			renderDistance = IrisVideoSettings.shadowDistance;
		}


		visibleBlockEntities = new ArrayList<>();

		// NB: We store the previous player buffers in order to be able to allow mods rendering entities in the shadow pass (Flywheel) to
		// use the shadow buffers instead.
		RenderBuffers playerBuffers = levelRenderer.getRenderBuffers();
		levelRenderer.setRenderBuffers(buffers);

		visibleBlockEntities = new ArrayList<>();

		// Create our camera
		PoseStack modelView = createShadowModelView(this.sunPathRotation, this.intervalSize, nearPlane, farPlane);
		MODELVIEW = new Matrix4f(modelView.last().pose());
		Matrix4f cameraViewRotation = new Matrix4f(levelRenderState.cameraRenderState.viewRotationMatrix);
		Matrix4f cameraProjection = new Matrix4f(levelRenderState.cameraRenderState.projectionMatrix);
		levelRenderState.cameraRenderState.viewRotationMatrix = MODELVIEW;

		RenderSystem.getModelViewStack().pushMatrix();
		RenderSystem.getModelViewStack().set(MODELVIEW);

		Matrix4f shadowProjection = this.cascades.enabled() ? new Matrix4f(ShadowCascades.enclosing())
			: createShadowProjection(this.halfPlaneLength, this.nearPlane, this.farPlane, this.fov);
		levelRenderState.cameraRenderState.projectionMatrix = shadowProjection;

		IrisRenderSystem.setShadowProjection(shadowProjection);

		PROJECTION = shadowProjection;

		profiler.push("terrain_setup");

		if (levelRenderer instanceof CullingDataCache) {
			((CullingDataCache) levelRenderer).saveState();
		}

		profiler.push("initialize frustum");

		terrainFrustumHolder = createShadowFrustum(renderDistanceMultiplier, terrainFrustumHolder);

		FRUSTUM = terrainFrustumHolder.getFrustum();

		// Determine the player camera position
		Vector3d cameraPos = CameraUniforms.getUnshiftedCameraPosition();

		double cameraX = cameraPos.x();
		double cameraY = cameraPos.y();
		double cameraZ = cameraPos.z();

		// Center the frustum on the player camera position
		terrainFrustumHolder.getFrustum().prepare(cameraX, cameraY, cameraZ);

		profiler.pop();

		// Disable chunk occlusion culling - it's a bit complex to get this properly working with shadow rendering
		// as-is, however in the future it will be good to work on restoring it for a nice performance boost.
		//
		// TODO: Get chunk occlusion working with shadows
		boolean wasChunkCullingEnabled = client.smartCull;
		client.smartCull = false;

		ChunkRenderMatrices playerMatrices = ((LevelRendererExtension) levelRenderer).sodium$getMatrices();
		((LevelRendererExtension) levelRenderer).sodium$setMatrices(new ChunkRenderMatrices(shadowProjection, MODELVIEW));

		// Always schedule a terrain update
		// TODO: Only schedule a terrain update if the sun / moon is moving, or the shadow map camera moved.
		// We have to ensure that we don't regenerate clouds every frame, since that's what needsUpdate ends up doing.
		// This took up to 10% of the frame time before we applied this fix! That's really bad!
		SodiumWorldRenderer sodiumWorldRenderer = ((LevelRendererExtension) levelRenderer).sodium$getWorldRenderer();
		if (sodiumWorldRenderer instanceof ShadowRenderListAccess shadowRenderListAccess) {
			shadowRenderListAccess.iris$beginShadowRenderListScope();
		}
		try {
			sodiumWorldRenderer.scheduleTerrainUpdate();

			// Sodium replaces LevelExtractor's frustum path with SodiumWorldRenderer.setupTerrain().
			Frustum shadowFrustum = terrainFrustumHolder.getFrustum();
			sodiumWorldRenderer.setupTerrain(playerCamera, ((ViewportProvider) shadowFrustum).sodium$createViewport(),
				((FogStorage) client.gameRenderer).sodium$getFogParameters(),
				playerCamera.entity() != null && playerCamera.entity().isSpectator(), false,
				((FrustumAccessor) shadowFrustum).sodium$getMatrix());

			// Don't forget to increment the frame counter! This variable is arbitrary and only used in terrain setup,
			// and if it's not incremented, the vanilla culling code will get confused and think that it's already seen
			// chunks during traversal, and break rendering in concerning ways.
			//worldRenderer.setFrameId(worldRenderer.getFrameId() + 1);

			client.smartCull = wasChunkCullingEnabled;

			profiler.popPush("terrain");

			// Disable backface culling
			// This partially works around an issue where if the front face of a mountain isn't visible, it casts no
			// shadow.
			//
			// However, it only partially resolves issues of light leaking into caves.
			//
			// TODO: Better way of preventing light from leaking into places where it shouldn't

			SodiumWorldRenderer.instance().prepareChunkRendering(((LevelRendererExtension) levelRenderer).sodium$getMatrices(),
				this.levelRenderState.cameraRenderState.pos.x, this.levelRenderState.cameraRenderState.pos.y,
				this.levelRenderState.cameraRenderState.pos.z);

			var atlas = Minecraft.getInstance().getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getTextureView();
			if (this.shouldRenderDH) {
				DHCompat.renderLodPass(false);
			}
			int passes = cascades.count();

			for (int cascade = 0; cascade < passes; cascade++) {
				if (cascades.enabled()) {
					beginCascade(levelRenderer, cascade, cameraX, cameraY, cameraZ);
				}

				// Fills this cascade's own batches, which its translucent terrain is drawn from as well.
				if (ShadowCascades.cullsTerrain()) {
					SodiumWorldRenderer.instance().prepareChunkRendering(((LevelRendererExtension) levelRenderer).sodium$getMatrices(),
						this.levelRenderState.cameraRenderState.pos.x, this.levelRenderState.cameraRenderState.pos.y,
						this.levelRenderState.cameraRenderState.pos.z);
				}

				ChunkSectionsToRender sections = new SodiumChunkSection(((LevelRendererExtension) levelRenderer).sodium$getWorldRenderer(),
					((LevelRendererExtension) levelRenderer).sodium$getMatrices(), cameraX, cameraY, cameraZ);

				// Render all opaque terrain unless pack requests not to
				if (shouldRenderTerrain) {
					pipeline.setPhase(WorldRenderingPhase.TERRAIN_SOLID);
					try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder()
						.createRenderPass(() -> "Terrain", Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView(),
							Optional.empty(), Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTextureView(),
							OptionalDouble.empty())) {
						sections.renderGroup(ChunkSectionLayerGroup.OPAQUE, renderPass, theSampler, atlas, false);
					}
					pipeline.setPhase(WorldRenderingPhase.NONE);

				}
				if (!ShadowRenderCallbacks.isEmpty()) {
					profiler.popPush("iris_shadow_callbacks");
					pipeline.setPhase(WorldRenderingPhase.TERRAIN_CUTOUT);
					ShadowRenderCallbacks.invoke(MODELVIEW, cascades.enabled() ? ShadowCascades.projection(cascade) : PROJECTION,
						cameraX, cameraY, cameraZ, CapturedRenderingState.INSTANCE.getTickDelta());
					pipeline.setPhase(WorldRenderingPhase.NONE);
				}
			}

			pipeline.setPhase(WorldRenderingPhase.ENTITIES);

			// Reset our viewport in case Sodium overrode it

			profiler.popPush("entities");

			// Get the current tick delta. Normally this is the same as client.getTickDelta(), but when the game is paused,
			// it is set to a fixed value.
			final float tickDelta = CapturedRenderingState.INSTANCE.getTickDelta();

			// Create a constrained shadow frustum for entities to avoid rendering faraway entities in the shadow pass,
			// if the shader pack has requested it. Otherwise, use the same frustum as for terrain.
			boolean hasEntityFrustum = false;

			if (entityShadowDistanceMultiplier == 1.0F || entityShadowDistanceMultiplier < 0.0F) {
				entityFrustumHolder.setInfo(terrainFrustumHolder.getFrustum(), terrainFrustumHolder.getDistanceInfo(),
					terrainFrustumHolder.getCullingInfo());
			} else {
				hasEntityFrustum = true;
				entityFrustumHolder = createShadowFrustum(renderDistanceMultiplier * entityShadowDistanceMultiplier, entityFrustumHolder);
			}

			Frustum entityShadowFrustum = entityFrustumHolder.getFrustum();
			entityShadowFrustum.prepare(cameraX, cameraY, cameraZ);
			this.levelRenderState.reset();


			if (shouldRenderEntities) {
				extractVisibleEntities(playerCamera, entityFrustumHolder.getFrustum(), Minecraft.getInstance().getDeltaTracker(),
					levelRenderState);
			} else if (shouldRenderPlayer) {
				Player player = Minecraft.getInstance().player;

				float g = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
				if (!player.isSpectator() && !player.isInvisible()) {
					levelRenderState.entityRenderStates.add(Minecraft.getInstance().getEntityRenderDispatcher().extractEntity(player, g));
				}

				if (player.getVehicle() != null) {
					levelRenderState.entityRenderStates.add(
						Minecraft.getInstance().getEntityRenderDispatcher().extractEntity(player.getVehicle(), g));
				}
			}

			// Render nearby entities
			//
			// Note: We must use a separate BuilderBufferStorage object here, or else very weird things will happen during
			// rendering.

			EntityRenderDispatcher dispatcher = levelRenderer.getEntityRenderDispatcher();
			RenderSystem.getModelViewStack().identity();

			renderedShadowEntities = renderEntities(levelRenderer, dispatcher, modelView, tickDelta, entityShadowFrustum, cameraX, cameraY,
				cameraZ);

			profiler.popPush("build blockentities");

			if (shouldRenderBlockEntities || shouldRenderLightBlockEntities) {
				extractVisibleBlockEntities(sodiumWorldRenderer, tickDelta, playerCamera, levelRenderState,
					!shouldRenderBlockEntities && shouldRenderLightBlockEntities);
			}

			renderedShadowBlockEntities = renderBlockEntities(levelRenderer, modelView, submitNodeStorage, levelRenderState, playerCamera);

			profiler.popPush("draw entities");

			var frame = featureRenderDispatcher.prepareFrame(submitNodeStorage);
			for (int cascade = 0; cascade < passes; cascade++) {
				if (cascades.enabled()) {
					beginCascade(levelRenderer, cascade, cameraX, cameraY, cameraZ);
				}

				try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder()
					.createRenderPass(() -> "Terrain", Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView(),
						Optional.empty(), Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTextureView(),
						OptionalDouble.empty())) {
					FeatureRenderDispatcher.renderAllFeatures(renderPass, frame);
				}
			}
			frame.close();
			buffers.endFrame();

			copyPreTranslucentDepth(levelRenderer);

			RenderSystem.getModelViewStack().set(MODELVIEW);

			profiler.popPush("translucent terrain");
			pipeline.setPhase(WorldRenderingPhase.NONE);

			// TODO: Prevent these calls from scheduling translucent sorting...
			// It doesn't matter a ton, since this just means that they won't be sorted in the normal rendering pass.
			// Just something to watch out for, however...
			if (shouldRenderTranslucent) {
				pipeline.setPhase(WorldRenderingPhase.TERRAIN_TRANSLUCENT);
				if (this.shouldRenderDH) {
					DHCompat.renderLodPass(true);
				}
				for (int cascade = 0; cascade < passes; cascade++) {
					if (cascades.enabled()) {
						beginCascade(levelRenderer, cascade, cameraX, cameraY, cameraZ);
					}

					ChunkSectionsToRender sections = new SodiumChunkSection(
						((LevelRendererExtension) levelRenderer).sodium$getWorldRenderer(),
						((LevelRendererExtension) levelRenderer).sodium$getMatrices(), cameraX, cameraY, cameraZ);
					try (RenderPass renderPass = RenderSystem.getDevice().createCommandEncoder()
						.createRenderPass(() -> "Terrain", Minecraft.getInstance().gameRenderer.mainRenderTarget().getColorTextureView(),
							Optional.empty(), Minecraft.getInstance().gameRenderer.mainRenderTarget().getDepthTextureView(),
							OptionalDouble.empty())) {
						sections.renderGroup(ChunkSectionLayerGroup.TRANSLUCENT, renderPass, theSampler, atlas, false);
					}
				}
				pipeline.setPhase(WorldRenderingPhase.NONE);
			}
		} finally {
			ShadowCascades.end();
			if (sodiumWorldRenderer instanceof ShadowRenderListAccess shadowRenderListAccess) {
				shadowRenderListAccess.iris$endShadowRenderListScope();
			}
		}

		IrisRenderSystem.restorePlayerProjection();

		debugStringTerrain = Minecraft.getInstance().levelExtractor.sectionStatistics();

		profiler.popPush("generate mipmaps");

		generateMipmaps();

		profiler.popPush("restore gl state");

		// Restore backface culling
		((LevelRendererExtension) levelRenderer).sodium$setMatrices(playerMatrices);

		// Restore the old viewport

		if (levelRenderer instanceof CullingDataCache) {
			((CullingDataCache) levelRenderer).restoreState();
		}

		pipeline.removePhaseIfNeeded();

		GLDebug.pushGroup(901, "shadowcomp");
		compositeRenderer.renderAll();
		GLDebug.popGroup();

		levelRenderer.setRenderBuffers(playerBuffers);

		visibleBlockEntities = null;
		ACTIVE = wasRenderingShadows;

		levelRenderState.cameraRenderState.viewRotationMatrix = cameraViewRotation;
		levelRenderState.cameraRenderState.projectionMatrix = cameraProjection;

		RenderSystem.getModelViewStack().popMatrix();

		profiler.pop();
		profiler.popPush("updatechunks");
	}

	private int renderBlockEntities(LevelRendererAccessor levelRenderer, PoseStack modelView, SubmitNodeStorage submitNodeStorage,
		LevelRenderState levelRenderState, Camera camera) {
		Vec3 vec3 = camera.position();
		PoseStack poseStack = modelView;
		double d = vec3.x();
		double e = vec3.y();
		double f = vec3.z();

		int i = 0;

		for (BlockEntityRenderState blockEntityRenderState : levelRenderState.blockEntityRenderStates) {
			BlockPos blockPos = blockEntityRenderState.blockPos;
			poseStack.pushPose();
			poseStack.translate(blockPos.getX() - d, blockPos.getY() - e, blockPos.getZ() - f);
			Minecraft.getInstance().getBlockEntityRenderDispatcher()
				.submit(blockEntityRenderState, poseStack, submitNodeStorage, levelRenderState.cameraRenderState);
			poseStack.popPose();
			i++;
		}

		return i;
	}

	private void extractVisibleBlockEntities(SodiumWorldRenderer worldRenderer, float tickDelta, Camera camera,
		LevelRenderState levelRenderState, boolean lightsOnly) {
		worldRenderer.extractBlockEntities(camera, tickDelta, Minecraft.getInstance().level.destructionProgress(), levelRenderState);

		if (lightsOnly) {
			Iterator<BlockEntityRenderState> state = levelRenderState.blockEntityRenderStates.iterator();

			while (state.hasNext()) {
				BlockEntityRenderState blockEntityRenderState = state.next();
				if (blockEntityRenderState.blockState.getLightEmission() == 0) {
					state.remove();
				}
			}
		}
	}

	private int renderEntities(LevelRendererAccessor levelRenderer, EntityRenderDispatcher dispatcher, PoseStack modelView, float tickDelta,
		Frustum frustum, double cameraX, double cameraY, double cameraZ) {
		Profiler.get().push("cull");

		for (EntityRenderState entityRenderState : levelRenderState.entityRenderStates) {
			Minecraft.getInstance().getEntityRenderDispatcher()
				.submit(entityRenderState, levelRenderState.cameraRenderState, entityRenderState.x - cameraX, entityRenderState.y - cameraY,
					entityRenderState.z - cameraZ, modelView, submitNodeStorage);
		}

		Profiler.get().pop();

		return levelRenderState.entityRenderStates.size();
	}

	private void extractVisibleEntities(Camera camera, Frustum frustum, DeltaTracker deltaTracker, LevelRenderState levelRenderState) {
		Vec3 vec3 = camera.position();
		double d = vec3.x();
		double e = vec3.y();
		double f = vec3.z();
		TickRateManager tickRateManager = Minecraft.getInstance().level.tickRateManager();
		Entity.setViewScale(Mth.clamp((double) Minecraft.getInstance().options.getEffectiveRenderDistance() / (double) 8.0F, 1.0F,
			2.5F) * Minecraft.getInstance().options.entityDistanceScaling().get());

		for (Entity entity : Minecraft.getInstance().level.entitiesForRendering()) {
			if (entity instanceof AbstractClientPlayer acp && acp.isSpectator()) {
				continue;
			}

			float partialTicks = deltaTracker.getGameTimeDeltaPartialTick(!tickRateManager.isEntityFrozen(entity));
			if (Minecraft.getInstance().getEntityRenderDispatcher()
				.shouldRender(entity, frustum, d, e, f, partialTicks) || entity.hasIndirectPassenger(
				Minecraft.getInstance().player)) {
				BlockPos blockPos = entity.blockPosition();
				if ((Minecraft.getInstance().level.isOutsideBuildHeight(
					blockPos.getY()) || Minecraft.getInstance().levelRenderer.isSectionCompiledAndVisible(blockPos, 0))) {
					if (entity.tickCount == 0) {
						entity.xOld = entity.getX();
						entity.yOld = entity.getY();
						entity.zOld = entity.getZ();
					}

					EntityRenderState entityRenderState = Minecraft.getInstance().getEntityRenderDispatcher().extractEntity(entity, partialTicks);
					levelRenderState.entityRenderStates.add(entityRenderState);
				}
			}
		}

	}

	private int renderPlayerEntity(LevelRendererAccessor levelRenderer, EntityRenderDispatcher dispatcher, PoseStack modelView,
		float tickDelta, Frustum frustum, double cameraX, double cameraY, double cameraZ) {
		Profiler.get().push("cull");

		Entity player = Minecraft.getInstance().player;

		int shadowEntities = 0;

		if (!dispatcher.shouldRender(player, frustum, cameraX, cameraY, cameraZ, tickDelta) || player.isSpectator()) {
			Profiler.get().pop();
			return 0;
		}

		Profiler.get().popPush("build geometry");

		if (!player.getPassengers().isEmpty()) {
			for (int i = 0; i < player.getPassengers().size(); i++) {
				float realTickDelta = Minecraft.getInstance().level.tickRateManager()
					.isEntityFrozen(player.getPassengers().get(i)) ? tickDelta : CapturedRenderingState.INSTANCE.getRealTickDelta();
				//levelRenderer.invokeRenderEntity(player.getPassengers().get(i), cameraX, cameraY, cameraZ, realTickDelta, modelView,
				// bufferSource);
				shadowEntities++;
			}
		}

		if (player.getVehicle() != null) {
			float realTickDelta = Minecraft.getInstance().level.tickRateManager()
				.isEntityFrozen(player.getVehicle()) ? tickDelta : CapturedRenderingState.INSTANCE.getRealTickDelta();
			//levelRenderer.invokeRenderEntity(player.getVehicle(), cameraX, cameraY, cameraZ, realTickDelta, modelView, bufferSource);
			shadowEntities++;
		}

		float realTickDelta = Minecraft.getInstance().level.tickRateManager()
			.isEntityFrozen(player) ? tickDelta : CapturedRenderingState.INSTANCE.getRealTickDelta();
		//levelRenderer.invokeRenderEntity(player, cameraX, cameraY, cameraZ, realTickDelta, modelView, bufferSource);

		shadowEntities++;

		Profiler.get().pop();

		return shadowEntities;
	}

	private void copyPreTranslucentDepth(LevelRendererAccessor levelRenderer) {
		Profiler.get().popPush("translucent depth copy");

		// A pack reads nothing outside the cascades' tiles, and copying them one at a time is faster than copying
		// the whole map.
		if (cascades.enabled()) {
			for (int cascade = 0; cascade < cascades.count(); cascade++) {
				targets.copyPreTranslucentDepth(ShadowCascades.viewport(cascade));
			}
		} else {
			targets.copyPreTranslucentDepth();
		}
	}

	public void addDebugText(DebugScreenDisplayer messages) {
		if (IrisVideoSettings.getOverriddenShadowDistance(IrisVideoSettings.shadowDistance) == 0) {
			messages.addLine("[" + Iris.MODNAME + "] Shadow Maps: off, shadow distance 0");
			return;
		}

		if (Iris.getIrisConfig().areDebugOptionsEnabled()) {
			messages.addLine("[" + Iris.MODNAME + "] Shadow Maps: " + debugStringOverall);
			messages.addLine(
				"[" + Iris.MODNAME + "] Shadow Distance Terrain: " + terrainFrustumHolder.getDistanceInfo() + " Entity: " + entityFrustumHolder.getDistanceInfo());
			messages.addLine(
				"[" + Iris.MODNAME + "] Shadow Culling Terrain: " + terrainFrustumHolder.getCullingInfo() + " Entity: " + entityFrustumHolder.getCullingInfo());
			messages.addLine("[" + Iris.MODNAME + "] Shadow Projection: " + getProjectionInfo());
			messages.addLine(
				"[" + Iris.MODNAME + "] Shadow Terrain: " + debugStringTerrain + (shouldRenderTerrain ? "" : " (no terrain) ") + (shouldRenderTranslucent ? "" : "(no translucent)"));
			messages.addLine("[" + Iris.MODNAME + "] Shadow Entities: " + getEntitiesDebugString());
			messages.addLine("[" + Iris.MODNAME + "] Shadow Block Entities: " + getBlockEntitiesDebugString());
		} else {
			messages.addLine("[" + Iris.MODNAME + "] Shadow info: " + debugStringTerrain);
			messages.addLine("[" + Iris.MODNAME + "] E: " + renderedShadowEntities);
			messages.addLine("[" + Iris.MODNAME + "] BE: " + renderedShadowBlockEntities);
		}
	}

	private String getProjectionInfo() {
		return "Near: " + nearPlane + " Far: " + farPlane + " distance " + halfPlaneLength;
	}

	private String getEntitiesDebugString() {
		return (shouldRenderEntities || shouldRenderPlayer) ? (renderedShadowEntities + "/" + (Minecraft.getInstance().level == null ? 0 : Minecraft.getInstance().level.getEntityCount())) : "disabled by pack";
	}

	private String getBlockEntitiesDebugString() {
		return (shouldRenderBlockEntities || shouldRenderLightBlockEntities) ? renderedShadowBlockEntities + "" : "disabled by pack"; // TODO: + "/" + MinecraftClient.getInstance().world.blockEntities.size();
	}

	public void destroy() {
		this.featureRenderDispatcher.close();
		this.buffers.close();
	}

	private record MipmapPass(int texture, int targetFilteringMode) {


	}
}
