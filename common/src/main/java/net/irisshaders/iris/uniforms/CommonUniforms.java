package net.irisshaders.iris.uniforms;

import net.irisshaders.iris.compat.dh.DHCompat;
import net.irisshaders.iris.gl.uniform.UniformHolder;
import net.irisshaders.iris.gl.uniform.UniformType;
import net.irisshaders.iris.gl.uniform.UniformUpdateFrequency;
import net.irisshaders.iris.layer.GbufferPrograms;
import net.irisshaders.iris.mixin.texture.SpriteContentsAccessor;
import net.irisshaders.iris.mixin.texture.TextureAtlasAccessor;
import net.irisshaders.iris.mixinterface.LocalPlayerInterface;
import net.irisshaders.iris.pbr.TextureTracker;
import net.irisshaders.iris.shaderpack.IdMap;
import net.irisshaders.iris.shaderpack.properties.PackDirectives;
import net.irisshaders.iris.uniforms.buffer.DrawUniforms;
import net.irisshaders.iris.uniforms.transforms.SmoothedFloat;
import net.irisshaders.iris.uniforms.transforms.SmoothedVec2f;
import net.minecraft.client.Minecraft;
import net.minecraft.client.TextureFilteringMethod;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.data.AtlasIds;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.material.FogType;
import net.minecraft.world.phys.Vec3;
import org.joml.Math;
import org.joml.Vector2f;
import org.joml.Vector2i;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.joml.Vector4i;

public class CommonUniforms {
	private static final Minecraft client = Minecraft.getInstance();
	private static final Vector2i ZERO_VECTOR_2i = new Vector2i();
	private static final Vector4i ZERO_VECTOR_4i = new Vector4i(0, 0, 0, 0);
	private static final Vector3d ZERO_VECTOR_3d = new Vector3d();
	private static final Identifier WATER_STILL = Identifier.withDefaultNamespace("block/water_still");

	private static TextureAtlasSprite waterSprite;
	private static Vector3f waterAverageColor;

	static {
		GbufferPrograms.init();
	}

	public static void addDrawUniforms(DrawUniforms uniforms) {
		uniforms.drawUniform("atlasSize", UniformType.VEC2I);
		uniforms.drawUniform("entityId", UniformType.INT);
		uniforms.drawUniform("iris_currentAlphaTest", UniformType.FLOAT);
		uniforms.drawUniform("alphaTestRef", UniformType.FLOAT);
		uniforms.drawUniform("renderStage", UniformType.INT);
		uniforms.drawUniform("gtextureId", UniformType.INT);
		uniforms.drawUniform("gtextureSize", UniformType.VEC2I);
		uniforms.drawUniform("blendFunc", UniformType.VEC4I);
	}

	public static void writeDrawUniforms(DrawUniforms uniforms) {
		// Frame values come from FrameUniforms; only draw state is written here.
		var texture = TextureTracker.INSTANCE.getBoundTexture();
		var atlasSize = getAtlasSize();
		var blend = CapturedRenderingState.INSTANCE.getBlendFunction();
		float alphaTest = CapturedRenderingState.INSTANCE.getCurrentAlphaTest();
		uniforms.set2i("atlasSize", atlasSize.x, atlasSize.y);
		uniforms.set1i("entityId", CapturedRenderingState.INSTANCE.getCurrentRenderedEntity());
		uniforms.set1f("iris_currentAlphaTest", alphaTest);
		uniforms.set1f("alphaTestRef", alphaTest);
		uniforms.set1i("renderStage", GbufferPrograms.getCurrentPhase().ordinal());
		uniforms.set1i("gtextureId", TextureTracker.INSTANCE.identity(texture));
		uniforms.set2i("gtextureSize", texture == null ? 0 : texture.getWidth(0), texture == null ? 0 : texture.getHeight(0));
		uniforms.set4i("blendFunc", blend.x, blend.y, blend.z, blend.w);
	}

	private static Vector2i getAtlasSize() {
		var texture = TextureTracker.INSTANCE.getBoundTexture();
		if (texture != null && TextureTracker.INSTANCE.getTexture(texture) instanceof TextureAtlas atlas) {
			TextureAtlasAccessor accessor = (TextureAtlasAccessor) atlas;
			return new Vector2i(accessor.callGetWidth(), accessor.callGetHeight());
		}
		return ZERO_VECTOR_2i;
	}

	public static void addPassUniforms(DrawUniforms uniforms) {
		uniforms.drawUniform("fogMode", UniformType.INT);
		uniforms.drawUniform("fogShape", UniformType.INT);
		uniforms.uniform1i(UniformUpdateFrequency.ONCE, "fogMode", () -> 0);
		uniforms.uniform1i(UniformUpdateFrequency.ONCE, "fogShape", () -> -1);
	}

	public static void addNonDynamicUniforms(UniformHolder uniforms, IdMap idMap, PackDirectives directives,
		FrameUpdateNotifier updateNotifier) {
		CameraUniforms.addCameraUniforms(uniforms, updateNotifier);
		ViewportUniforms.addViewportUniforms(uniforms);
		WorldTimeUniforms.addWorldTimeUniforms(uniforms);
		SystemTimeUniforms.addSystemTimeUniforms(uniforms);
		BiomeUniforms.addBiomeUniforms(uniforms);
		new CelestialUniforms(directives.getSunPathRotation()).addCelestialUniforms(uniforms);
		IrisExclusiveUniforms.addIrisExclusiveUniforms(uniforms, updateNotifier);
		IrisTimeUniforms.addTimeUniforms(uniforms);
		MatrixUniforms.addMatrixUniforms(uniforms, directives);
		IdMapUniforms.addIdMapUniforms(updateNotifier, uniforms, idMap, directives.isOldHandLight());
		CommonUniforms.generalCommonUniforms(uniforms, updateNotifier, directives);
		FogUniforms.addFrameUniforms(uniforms);
		IrisInternalUniforms.addFrameUniforms(uniforms);
		IrisInternalUniforms.addOtherUniforms(uniforms, updateNotifier, directives);
		uniforms.uniform1i(UniformUpdateFrequency.PER_FRAME, "textureReloadCount", CapturedRenderingState.INSTANCE::getTextureReloadCount);
	}

	public static void generalCommonUniforms(UniformHolder uniforms, FrameUpdateNotifier updateNotifier, PackDirectives directives) {
		ExternallyManagedUniforms.addExternallyManagedUniforms117(uniforms);

		SmoothedVec2f eyeBrightnessSmooth = new SmoothedVec2f(directives.getEyeBrightnessHalfLife(), directives.getEyeBrightnessHalfLife(),
			CommonUniforms::getEyeBrightness, updateNotifier);

		uniforms.uniform1b(UniformUpdateFrequency.PER_FRAME, "hideGUI", client.gui.hud::isHidden)
			.uniform1b(UniformUpdateFrequency.PER_FRAME, "isRightHanded", () -> client.options.mainHand().get() == HumanoidArm.RIGHT)
			.uniform1i(UniformUpdateFrequency.PER_FRAME, "isEyeInWater", CommonUniforms::isEyeInWater)
			.uniform1f(UniformUpdateFrequency.PER_FRAME, "blindness", CommonUniforms::getBlindness)
			.uniform1f(UniformUpdateFrequency.PER_FRAME, "darknessFactor", CommonUniforms::getDarknessFactor)
			.uniform1f(UniformUpdateFrequency.PER_FRAME, "darknessLightFactor", CapturedRenderingState.INSTANCE::getDarknessLightFactor)
			.uniform1f(UniformUpdateFrequency.PER_FRAME, "nightVision", CommonUniforms::getNightVision)
			.uniform1b(UniformUpdateFrequency.PER_FRAME, "is_sneaking", CommonUniforms::isSneaking)
			.uniform1b(UniformUpdateFrequency.PER_FRAME, "is_sprinting", CommonUniforms::isSprinting)
			.uniform1b(UniformUpdateFrequency.PER_FRAME, "is_hurt", CommonUniforms::isHurt)
			.uniform1b(UniformUpdateFrequency.PER_FRAME, "is_invisible", CommonUniforms::isInvisible)
			.uniform1b(UniformUpdateFrequency.PER_FRAME, "is_burning", CommonUniforms::isBurning)
			.uniform1b(UniformUpdateFrequency.PER_FRAME, "is_on_ground", CommonUniforms::isOnGround)
			// TODO: Do we need to clamp this to avoid fullbright breaking shaders? Or should shaders be able to detect
			//       that the player is trying to turn on fullbright?
			.uniform1f(UniformUpdateFrequency.PER_FRAME, "screenBrightness", () -> client.options.gamma().get())
			// just a dummy value for shaders where entityColor isn't supplied through a vertex attribute (and thus is
			// not available) - suppresses warnings. See AttributeShaderTransformer for the actual entityColor code.
			.uniform4f(UniformUpdateFrequency.ONCE, "entityColor", () -> new Vector4f(0, 0, 0, 0))
			.uniform1i(UniformUpdateFrequency.ONCE, "blockEntityId", () -> -1)
			.uniform1i(UniformUpdateFrequency.ONCE, "currentRenderedItemId", () -> -1)
			.uniform1i(UniformUpdateFrequency.PER_FRAME, "anisotropicFiltering", () -> {
				if (Minecraft.getInstance().options.textureFiltering().get() == TextureFilteringMethod.ANISOTROPIC) {
					return Minecraft.getInstance().options.maxAnisotropyValue();
				} else {
					return 0;
				}
			}).uniform1f(UniformUpdateFrequency.ONCE, "pi", () -> Math.PI)
			.uniform1f(UniformUpdateFrequency.PER_TICK, "playerMood", CommonUniforms::getPlayerMood)
			.uniform1f(UniformUpdateFrequency.PER_TICK, "constantMood", CommonUniforms::getConstantMood)
			.uniform2i(UniformUpdateFrequency.PER_FRAME, "eyeBrightness", CommonUniforms::getEyeBrightness)
			.uniform2i(UniformUpdateFrequency.PER_FRAME, "eyeBrightnessSmooth", () -> {
				Vector2f smoothed = eyeBrightnessSmooth.get();
				return new Vector2i((int) smoothed.x(), (int) smoothed.y());
			}).uniform1f(UniformUpdateFrequency.PER_TICK, "rainStrength", CommonUniforms::getRainStrength)
			.uniform1f(UniformUpdateFrequency.PER_TICK, "wetness",
				new SmoothedFloat(directives.getWetnessHalfLife(), directives.getDrynessHalfLife(), CommonUniforms::getRainStrength,
					updateNotifier)).uniform3d(UniformUpdateFrequency.PER_FRAME, "skyColor", CommonUniforms::getSkyColor)
			.uniform1f(UniformUpdateFrequency.PER_FRAME, "dhFarPlane", DHCompat::getFarPlane)
			.uniform1f(UniformUpdateFrequency.PER_FRAME, "dhNearPlane", DHCompat::getNearPlane)
			.uniform1i(UniformUpdateFrequency.PER_FRAME, "dhRenderDistance", DHCompat::getRenderDistance)
			.uniform3f(UniformUpdateFrequency.PER_FRAME, "dhWaterAverageColor", CommonUniforms::getWaterAverageColor);
	}

	private static Vector3f getWaterAverageColor() {
		var sprite = client.getAtlasManager().getAtlasOrThrow(AtlasIds.BLOCKS).getSprite(WATER_STILL);
		if (sprite != waterSprite) {
			waterSprite = sprite;
			waterAverageColor = getAverageColor(sprite.contents());
		}
		return waterAverageColor;
	}

	private static Vector3f getAverageColor(SpriteContents sprite) {
		var image = ((SpriteContentsAccessor) sprite).getOriginalImage();
		var sum = new Vector3f();
		int visiblePixels = 0;
		for (int y = 0; y < sprite.height(); y++) {
			for (int x = 0; x < sprite.width(); x++) {
				int color = image.getPixel(x, y);
				if (ARGB.alpha(color) != 0) {
					sum.add(ARGB.redFloat(color), ARGB.greenFloat(color), ARGB.blueFloat(color));
					visiblePixels++;
				}
			}
		}
		return sum.div(Math.max(visiblePixels, 1));
	}

	private static boolean isOnGround() {
		return client.player != null && client.player.onGround();
	}

	private static boolean isHurt() {
		if (client.player != null) {
			return client.player.hurtTime > 0; // Do not use isHurt, that's not what we want!
		} else {
			return false;
		}
	}

	private static boolean isInvisible() {
		if (client.player != null) {
			return client.player.isInvisible();
		} else {
			return false;
		}
	}

	private static boolean isBurning() {
		if (client.player != null) {
			return client.player.isOnFire();
		} else {
			return false;
		}
	}

	private static boolean isSneaking() {
		if (client.player != null) {
			return client.player.isCrouching();
		} else {
			return false;
		}
	}

	private static boolean isSprinting() {
		if (client.player != null) {
			return client.player.isSprinting();
		} else {
			return false;
		}
	}

	private static Vector3d getSkyColor() {
		if (client.level == null || client.getCameraEntity() == null) {
			return ZERO_VECTOR_3d;
		}

		var skyColor = client.gameRenderer.mainCamera().attributeProbe()
			.getValue(EnvironmentAttributes.SKY_COLOR, CapturedRenderingState.INSTANCE.getTickDelta());

		return new Vector3d(skyColor.x(), skyColor.y(), skyColor.z());
	}

	static float getBlindness() {
		Entity cameraEntity = client.getCameraEntity();

		if (cameraEntity instanceof LivingEntity) {
			MobEffectInstance blindness = ((LivingEntity) cameraEntity).getEffect(MobEffects.BLINDNESS);

			if (blindness != null) {
				// Guessing that this is what OF uses, based on how vanilla calculates the fog value in FogRenderer
				// TODO: Add this to ShaderDoc
				if (blindness.isInfiniteDuration()) {
					return 1.0f;
				} else {
					return Math.clamp(0.0F, 1.0F, blindness.getDuration() / 20.0F);
				}
			}
		}

		return 0.0F;
	}

	static float getDarknessFactor() {
		Entity cameraEntity = client.getCameraEntity();

		if (cameraEntity instanceof LivingEntity) {
			MobEffectInstance darkness = ((LivingEntity) cameraEntity).getEffect(MobEffects.DARKNESS);

			if (darkness != null) {
				return darkness.getBlendFactor((LivingEntity) cameraEntity, CapturedRenderingState.INSTANCE.getTickDelta());
			}
		}

		return 0.0F;
	}

	private static float getPlayerMood() {
		if (!(client.getCameraEntity() instanceof LocalPlayer)) {
			return 0.0F;
		}

		// This should always be 0 to 1 anyways but just making sure
		return Math.clamp(0.0F, 1.0F, ((LocalPlayer) client.getCameraEntity()).getCurrentMood());
	}

	private static float getConstantMood() {
		if (!(client.getCameraEntity() instanceof LocalPlayer)) {
			return 0.0F;
		}

		// This should always be 0 to 1 anyways but just making sure
		return Math.clamp(0.0F, 1.0F, ((LocalPlayerInterface) client.getCameraEntity()).getCurrentConstantMood());
	}

	static float getRainStrength() {
		if (client.level == null) {
			return 0f;
		}

		// Note: Ensure this is in the range of 0 to 1 - some custom servers send out of range values.
		return Math.clamp(0.0F, 1.0F, client.level.getRainLevel(CapturedRenderingState.INSTANCE.getTickDelta()));
	}

	private static Vector2i getEyeBrightness() {
		if (client.getCameraEntity() == null || client.level == null) {
			return ZERO_VECTOR_2i;
		}

		Vec3 feet = client.getCameraEntity().position();
		Vec3 eyes = new Vec3(feet.x, client.getCameraEntity().getEyeY(), feet.z);
		BlockPos eyeBlockPos = BlockPos.containing(eyes);

		int blockLight = client.level.getBrightness(LightLayer.BLOCK, eyeBlockPos);
		int skyLight = client.level.getBrightness(LightLayer.SKY, eyeBlockPos);

		return new Vector2i(blockLight * 16, skyLight * 16);
	}

	private static float getNightVision() {
		Entity cameraEntity = client.getCameraEntity();

		if (cameraEntity instanceof LivingEntity livingEntity) {

			try {
				// See MixinGameRenderer#iris$safecheckNightvisionStrength.
				//
				// We modify the behavior of getNightVisionScale so that it's safe for us to call it even on entities
				// that don't have the effect, allowing us to pick up modified night vision strength values from mods
				// like Origins.
				//
				// See: https://github.com/apace100/apoli/blob/320b0ef547fbbf703de7154f60909d30366f6500/src/main/java/io/github/apace100/apoli/mixin/GameRendererMixin.java#L153
				float nightVisionStrength = GameRenderer.nightVisionScale(livingEntity, CapturedRenderingState.INSTANCE.getTickDelta());

				if (nightVisionStrength > 0) {
					// Just protecting against potential weird mod behavior
					return Math.clamp(0.0F, 1.0F, nightVisionStrength);
				}
			} catch (NullPointerException e) {
				// If our injection didn't get applied, a NullPointerException will occur from calling that method if
				// the entity doesn't currently have night vision. This isn't pretty but it's functional.
				return 0.0F;
			}
		}

		// Conduit power gives the player a sort-of night vision effect when underwater.
		// This lets existing shaderpacks be compatible with conduit power automatically.
		//
		// Yes, this should be the player entity, to match LightTexture.
		if (client.player != null && client.player.hasEffect(MobEffects.CONDUIT_POWER)) {
			float underwaterVisibility = client.player.getWaterVision();

			if (underwaterVisibility > 0.0f) {
				// Just protecting against potential weird mod behavior
				return Math.clamp(0.0F, 1.0F, underwaterVisibility);
			}
		}

		return 0.0F;
	}

	static int isEyeInWater() {
		// Note: With certain utility / cheat mods, this method will return air even when the player is submerged when
		// the "No Overlay" feature is enabled.
		//
		// I'm not sure what the best way to deal with this is, but the current approach seems to be an acceptable one -
		// after all, disabling the overlay results in the intended effect of it not really looking like you're
		// underwater on most shaderpacks. For now, I will leave this as-is, but it is something to keep in mind.
		FogType submersionType = client.gameRenderer.mainCamera().getFluidInCamera();
		boolean isSpectator = client.player != null && client.player.isSpectator();
		if (submersionType == FogType.WATER) {
			return 1;
		} else if (!isSpectator && submersionType == FogType.LAVA) {
			return 2;
		} else if (submersionType == FogType.POWDER_SNOW) {
			return 3;
		} else {
			return 0;
		}
	}
}
