package net.irisshaders.iris.pipeline;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import it.unimi.dsi.fastutil.Function;
import it.unimi.dsi.fastutil.objects.Object2BooleanMap;
import it.unimi.dsi.fastutil.objects.Object2BooleanMaps;
import it.unimi.dsi.fastutil.objects.Object2BooleanOpenHashMap;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.pathways.HandRenderer;
import net.irisshaders.iris.pipeline.programs.ShaderKey;
import net.irisshaders.iris.pipeline.programs.ShaderMap;
import net.irisshaders.iris.pipeline.programs.ShaderOverrides;
import net.irisshaders.iris.shadows.ShadowRenderingState;
import net.irisshaders.iris.targets.WorldRenderTargets;
import net.irisshaders.iris.vertices.ImmediateState;
import net.irisshaders.iris.vertices.IrisVertexFormats;
import net.minecraft.client.renderer.SkyRenderer.SkyElement;
import net.minecraft.client.renderer.pipeline.RenderPipelines;
import net.minecraft.client.renderer.pipeline.RenderPipelines.AdditiveVisualEffectParameters;
import net.minecraft.client.renderer.pipeline.RenderPipelines.BeaconBeamParameters;
import net.minecraft.client.renderer.pipeline.RenderPipelines.BlockParameters;
import net.minecraft.client.renderer.pipeline.RenderPipelines.CloudParameters;
import net.minecraft.client.renderer.pipeline.RenderPipelines.DebugPrimitiveParameters;
import net.minecraft.client.renderer.pipeline.RenderPipelines.EndPortalParameters;
import net.minecraft.client.renderer.pipeline.RenderPipelines.EntityParameters;
import net.minecraft.client.renderer.pipeline.RenderPipelines.ItemParameters;
import net.minecraft.client.renderer.pipeline.RenderPipelines.LinesParameters;
import net.minecraft.client.renderer.pipeline.RenderPipelines.ParticleParameters;
import net.minecraft.client.renderer.pipeline.RenderPipelines.SkyParameters;
import net.minecraft.client.renderer.pipeline.RenderPipelines.TextParameters;
import net.minecraft.client.renderer.pipeline.variant.BlockRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.DebugPrimitiveRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.EntityRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.ItemRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.LineRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.ParticleRenderPipelineVariant;
import net.minecraft.client.renderer.pipeline.variant.TextRenderPipelineVariant;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;

public class IrisPipelines {
	private static final Map<RenderPipeline, Function<IrisRenderingPipeline, ShaderKey>> coreShaderMap = new ConcurrentHashMap<>();
	private static final Map<RenderPipeline, Function<IrisRenderingPipeline, ShaderKey>> coreShaderMapShadow = new ConcurrentHashMap<>();
	private static final Map<RenderPipeline, List<ShaderKey>> coreShaderVariants = new ConcurrentHashMap<>();
	private static final Object2BooleanMap<RenderPipeline> sodiumPipelines = Object2BooleanMaps.synchronize(new Object2BooleanOpenHashMap<>());
	private static final AtomicInteger version = new AtomicInteger();
	private static final Function<IrisRenderingPipeline, ShaderKey> FAKE_FUNCTION = p -> null;

	static {
		assignToMain(RenderPipelines.block(new BlockParameters(BlockRenderPipelineVariant.SOLID, null)), p -> ShaderKey.TERRAIN_SOLID);
		assignToMain(RenderPipelines.block(new BlockParameters(BlockRenderPipelineVariant.CUTOUT, null)), p -> ShaderKey.TERRAIN_CUTOUT);
		assignToMain(RenderPipelines.block(new BlockParameters(BlockRenderPipelineVariant.TRANSLUCENT, null)), p -> ShaderKey.MOVING_BLOCK);
		assignToMain(RenderPipelines.worldBorder(null), p -> ShaderKey.TEXTURED);
		assignToMain(entityPipeline(EntityRenderPipelineVariant.CUTOUT),
			p -> ImmediateState.entityCutoutZOffset.get() ? ShaderKey.ENTITIES_CUTOUT : getCutout(p),
			ShaderKey.BLOCK_ENTITY_DIFFUSE, ShaderKey.HAND_CUTOUT_DIFFUSE, ShaderKey.HAND_WATER_DIFFUSE, ShaderKey.ENTITIES_CUTOUT);
		assignToMain(entityPipeline(EntityRenderPipelineVariant.CUTOUT_CULL), p -> getCutout(p), ShaderKey.BLOCK_ENTITY_DIFFUSE, ShaderKey.HAND_CUTOUT_DIFFUSE, ShaderKey.HAND_WATER_DIFFUSE);
		assignToMain(entityPipeline(EntityRenderPipelineVariant.CUTOUT_DISSOLVE), p -> getCutout(p), ShaderKey.BLOCK_ENTITY_DIFFUSE, ShaderKey.HAND_CUTOUT_DIFFUSE, ShaderKey.HAND_WATER_DIFFUSE);
		assignToMain(entityPipeline(EntityRenderPipelineVariant.TRANSLUCENT_CULL), p -> getTranslucent(p), ShaderKey.BE_TRANSLUCENT, ShaderKey.HAND_CUTOUT_DIFFUSE, ShaderKey.HAND_WATER_DIFFUSE);
		assignToMain(RenderPipelines.item(new ItemParameters(ItemRenderPipelineVariant.TRANSLUCENT, null)), p -> getTranslucent(p), ShaderKey.BE_TRANSLUCENT, ShaderKey.HAND_CUTOUT_DIFFUSE, ShaderKey.HAND_WATER_DIFFUSE);
		assignToMain(RenderPipelines.item(new ItemParameters(ItemRenderPipelineVariant.CUTOUT, null)), p -> getCutout(p), ShaderKey.BLOCK_ENTITY_DIFFUSE, ShaderKey.HAND_CUTOUT_DIFFUSE, ShaderKey.HAND_WATER_DIFFUSE);
		assignGlint(RenderPipelines.item(new ItemParameters(ItemRenderPipelineVariant.CUTOUT_GLINT, null)), ShaderKey.ENTITIES_CUTOUT_GLINT);
		assignGlint(entityPipeline(EntityRenderPipelineVariant.SOLID_GLINT), ShaderKey.ENTITIES_SOLID_GLINT);
		assignGlint(RenderPipelines.item(new ItemParameters(ItemRenderPipelineVariant.TRANSLUCENT_GLINT, null)), ShaderKey.ENTITIES_TRANSLUCENT_GLINT);
		assignGlint(RenderPipelines.item(new ItemParameters(ItemRenderPipelineVariant.TRANSLUCENT_GLINT_SPECIAL, null)), ShaderKey.ENTITIES_TRANSLUCENT_GLINT_SPECIAL);
		assignGlint(RenderPipelines.item(new ItemParameters(ItemRenderPipelineVariant.CUTOUT_GLINT_SPECIAL, null)), ShaderKey.ENTITIES_CUTOUT_GLINT_SPECIAL);
		assignToMain(entityPipeline(EntityRenderPipelineVariant.TRANSLUCENT), p -> getTranslucent(p), ShaderKey.BE_TRANSLUCENT, ShaderKey.HAND_CUTOUT_DIFFUSE, ShaderKey.HAND_WATER_DIFFUSE);
		assignToMain(RenderPipelines.entityShadow(null), p -> getTranslucent(p), ShaderKey.BE_TRANSLUCENT, ShaderKey.HAND_CUTOUT_DIFFUSE, ShaderKey.HAND_WATER_DIFFUSE);
		assignToMain(RenderPipelines.lines(new LinesParameters(LineRenderPipelineVariant.SOLID, null)), p -> ShaderKey.LINES);
		assignToMain(RenderPipelines.lines(new LinesParameters(LineRenderPipelineVariant.TRANSLUCENT, null)), p -> ShaderKey.LINES);
		assignToMain(RenderPipelines.lines(new LinesParameters(LineRenderPipelineVariant.TRANSLUCENT_NO_DEPTH_WRITE, null)), p -> ShaderKey.LINES);
		assignToMain(RenderPipelines.lines(new LinesParameters(LineRenderPipelineVariant.SOLID_WITH_DEPTH_BIAS, null)), p -> ShaderKey.LINES);
		assignToMain(RenderPipelines.debugPrimitive(new DebugPrimitiveParameters(DebugPrimitiveRenderPipelineVariant.POINTS, null)), p -> ShaderKey.POINTS);
		assignToMain(RenderPipelines.debugPrimitive(new DebugPrimitiveParameters(DebugPrimitiveRenderPipelineVariant.QUADS, null)), p -> ShaderKey.BASIC_COLOR);
		assignToMain(RenderPipelines.debugPrimitive(new DebugPrimitiveParameters(DebugPrimitiveRenderPipelineVariant.TRIANGLE_FAN, null)), p -> ShaderKey.BASIC_COLOR);
		assignToMain(RenderPipelines.sky(new SkyParameters(SkyElement.STARS)), p -> ShaderKey.SKY_BASIC);
		assignToMain(RenderPipelines.sky(new SkyParameters(SkyElement.SUNRISE_SUNSET)), p -> ShaderKey.SKY_BASIC_COLOR);
		assignToMain(RenderPipelines.sky(new SkyParameters(SkyElement.SKY_DISC)), p -> ShaderKey.SKY_BASIC);
		assignToMain(RenderPipelines.sky(new SkyParameters(SkyElement.CELESTIAL)), p -> ShaderKey.SKY_TEXTURED);
		assignToMain(RenderPipelines.particle(new ParticleParameters(ParticleRenderPipelineVariant.OPAQUE, null)), p -> ShaderKey.PARTICLES);
		assignToMain(RenderPipelines.particle(new ParticleParameters(ParticleRenderPipelineVariant.TRANSLUCENT, null)), p -> ShaderKey.PARTICLES_TRANS);
		assignToMain(RenderPipelines.GLINT, p -> ShaderKey.GLINT);
		assignToMain(entityPipeline(EntityRenderPipelineVariant.ARMOR_CUTOUT_NO_CULL), p -> getCutout(p), ShaderKey.BLOCK_ENTITY_DIFFUSE, ShaderKey.HAND_CUTOUT_DIFFUSE, ShaderKey.HAND_WATER_DIFFUSE);
		assignGlint(entityPipeline(EntityRenderPipelineVariant.ARMOR_CUTOUT_NO_CULL_GLINT), ShaderKey.ENTITIES_CUTOUT_GLINT_ARMOR);
		assignToMain(entityPipeline(EntityRenderPipelineVariant.WOLF_ARMOR_CRACKS), p -> getCutout(p), ShaderKey.BLOCK_ENTITY_DIFFUSE, ShaderKey.HAND_CUTOUT_DIFFUSE, ShaderKey.HAND_WATER_DIFFUSE);
		assignToMain(entityPipeline(EntityRenderPipelineVariant.EYES), p -> ShaderKey.ENTITIES_EYES);
		assignToMain(entityPipeline(EntityRenderPipelineVariant.TRANSLUCENT_EMISSIVE), p -> ShaderKey.ENTITIES_EYES_TRANS);
		assignToMain(entityPipeline(EntityRenderPipelineVariant.ARMOR_DECAL_CUTOUT_NO_CULL), p -> getCutout(p), ShaderKey.BLOCK_ENTITY_DIFFUSE, ShaderKey.HAND_CUTOUT_DIFFUSE, ShaderKey.HAND_WATER_DIFFUSE);
		assignToMain(entityPipeline(EntityRenderPipelineVariant.BREEZE_WIND), p -> getTranslucent(p), ShaderKey.BE_TRANSLUCENT, ShaderKey.HAND_CUTOUT_DIFFUSE, ShaderKey.HAND_WATER_DIFFUSE);
		assignToMain(entityPipeline(EntityRenderPipelineVariant.SOLID), p -> getSolid(p), ShaderKey.BLOCK_ENTITY, ShaderKey.HAND_CUTOUT, ShaderKey.HAND_TRANSLUCENT);
		assignToMain(RenderPipelines.endPortal(new EndPortalParameters(true, false)), p -> ShaderKey.BLOCK_ENTITY);
		assignToMain(entityPipeline(EntityRenderPipelineVariant.ENERGY_SWIRL), p -> ShaderKey.ENTITIES_CUTOUT);
		assignToMain(entityPipeline(EntityRenderPipelineVariant.END_CRYSTAL_BEAM), p -> ShaderKey.ENTITIES_CUTOUT);
		assignToMain(RenderPipelines.additiveVisualEffect(new AdditiveVisualEffectParameters(PrimitiveTopology.QUADS, null)), p -> ShaderKey.LIGHTNING);
		assignToMain(RenderPipelines.additiveVisualEffect(new AdditiveVisualEffectParameters(PrimitiveTopology.TRIANGLES, null)), p -> ShaderKey.LIGHTNING);
		assignToMain(RenderPipelines.beaconBeam(new BeaconBeamParameters(false, null)), p -> ShaderKey.BEACON);
		assignToMain(RenderPipelines.beaconBeam(new BeaconBeamParameters(true, null)), p -> ShaderKey.BEACON);
		assignToMain(RenderPipelines.endPortal(new EndPortalParameters(false, false)), p -> ShaderKey.BLOCK_ENTITY);
		assignToMain(RenderPipelines.sky(new SkyParameters(SkyElement.END_SKY)), p -> ShaderKey.SKY_TEXTURED);
		assignToMain(RenderPipelines.text(new TextParameters(TextRenderPipelineVariant.WORLD, null)), p -> getText(p), ShaderKey.TEXT_BE, ShaderKey.HAND_TEXT, ShaderKey.HAND_TEXT_TRANSLUCENT);
		assignToMain(RenderPipelines.text(new TextParameters(TextRenderPipelineVariant.WORLD_POLYGON_OFFSET, null)), p -> getText(p), ShaderKey.TEXT_BE, ShaderKey.HAND_TEXT, ShaderKey.HAND_TEXT_TRANSLUCENT);
		assignToMain(RenderPipelines.text(new TextParameters(TextRenderPipelineVariant.WORLD_SEE_THROUGH, null)), p -> getText(p), ShaderKey.TEXT_BE, ShaderKey.HAND_TEXT, ShaderKey.HAND_TEXT_TRANSLUCENT);
		assignToMain(RenderPipelines.text(new TextParameters(TextRenderPipelineVariant.WORLD_GRAYSCALE_SEE_THROUGH, null)), p -> getTextIntensity(p), ShaderKey.TEXT_INTENSITY_BE);
		assignToMain(RenderPipelines.text(new TextParameters(TextRenderPipelineVariant.WORLD_GRAYSCALE, null)), p -> getTextIntensity(p), ShaderKey.TEXT_INTENSITY_BE);
		assignToMain(RenderPipelines.text(new TextParameters(TextRenderPipelineVariant.WORLD_GRAYSCALE_POLYGON_OFFSET, null)), p -> getTextIntensity(p), ShaderKey.TEXT_INTENSITY_BE);
		assignToMain(RenderPipelines.crumbling(null), p -> ShaderKey.CRUMBLING);
		assignToMain(RenderPipelines.LEASH, p -> ShaderKey.LEASH);
		assignToMain(RenderPipelines.clouds(new CloudParameters(true)), p -> ShaderKey.CLOUDS);
		assignToMain(RenderPipelines.clouds(new CloudParameters(false)), p -> ShaderKey.CLOUDS);
		assignToMain(entityPipeline(EntityRenderPipelineVariant.BANNER_PATTERN), p -> getTranslucent(p), ShaderKey.BE_TRANSLUCENT, ShaderKey.HAND_CUTOUT_DIFFUSE, ShaderKey.HAND_WATER_DIFFUSE);
		assignToMain(RenderPipelines.particle(new ParticleParameters(ParticleRenderPipelineVariant.WEATHER, null)), p -> ShaderKey.WEATHER);

		assignToShadow(RenderPipelines.block(new BlockParameters(BlockRenderPipelineVariant.SOLID, null)), p -> ShaderKey.SHADOW_TERRAIN_CUTOUT);
		assignToShadow(RenderPipelines.block(new BlockParameters(BlockRenderPipelineVariant.CUTOUT, null)), p -> ShaderKey.SHADOW_TERRAIN_CUTOUT);
		assignToShadow(RenderPipelines.block(new BlockParameters(BlockRenderPipelineVariant.TRANSLUCENT, null)), p -> ShaderKey.SHADOW_TRANSLUCENT);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.CUTOUT), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.ARMOR_CUTOUT_NO_CULL), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.ARMOR_CUTOUT_NO_CULL_GLINT), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.ARMOR_DECAL_CUTOUT_NO_CULL), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.WOLF_ARMOR_CRACKS), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.SOLID), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.SOLID_GLINT), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(RenderPipelines.crumbling(null), p -> ShaderKey.SHADOW_TEX);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.CUTOUT_CULL), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(RenderPipelines.item(new ItemParameters(ItemRenderPipelineVariant.CUTOUT, null)), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(RenderPipelines.item(new ItemParameters(ItemRenderPipelineVariant.CUTOUT_GLINT, null)), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(RenderPipelines.item(new ItemParameters(ItemRenderPipelineVariant.CUTOUT_GLINT_SPECIAL, null)), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(RenderPipelines.item(new ItemParameters(ItemRenderPipelineVariant.TRANSLUCENT, null)), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(RenderPipelines.item(new ItemParameters(ItemRenderPipelineVariant.TRANSLUCENT_GLINT, null)), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(RenderPipelines.item(new ItemParameters(ItemRenderPipelineVariant.TRANSLUCENT_GLINT_SPECIAL, null)), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.TRANSLUCENT), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.CUTOUT_DISSOLVE), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.TRANSLUCENT_CULL), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.END_CRYSTAL_BEAM), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.TRANSLUCENT_EMISSIVE), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.BREEZE_WIND), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.EYES), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(entityPipeline(EntityRenderPipelineVariant.BANNER_PATTERN), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);

		assignToShadow(entityPipeline(EntityRenderPipelineVariant.ENERGY_SWIRL), p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(RenderPipelines.GLINT, p -> ShaderKey.SHADOW_ENTITIES_CUTOUT);
		assignToShadow(RenderPipelines.particle(new ParticleParameters(ParticleRenderPipelineVariant.OPAQUE, null)), p -> ShaderKey.SHADOW_PARTICLES);
		assignToShadow(RenderPipelines.particle(new ParticleParameters(ParticleRenderPipelineVariant.TRANSLUCENT, null)), p -> ShaderKey.SHADOW_PARTICLES);
		assignToShadow(RenderPipelines.lines(new LinesParameters(LineRenderPipelineVariant.SOLID, null)), p -> ShaderKey.SHADOW_LINES);
		assignToShadow(RenderPipelines.lines(new LinesParameters(LineRenderPipelineVariant.TRANSLUCENT, null)), p -> ShaderKey.SHADOW_LINES);
		assignToShadow(RenderPipelines.lines(new LinesParameters(LineRenderPipelineVariant.TRANSLUCENT_NO_DEPTH_WRITE, null)), p -> ShaderKey.SHADOW_LINES);
		assignToShadow(RenderPipelines.lines(new LinesParameters(LineRenderPipelineVariant.SOLID_WITH_DEPTH_BIAS, null)), p -> ShaderKey.SHADOW_LINES);
		assignToShadow(RenderPipelines.debugPrimitive(new DebugPrimitiveParameters(DebugPrimitiveRenderPipelineVariant.POINTS, null)), p -> ShaderKey.SHADOW_POINTS);
		assignToShadow(RenderPipelines.debugPrimitive(new DebugPrimitiveParameters(DebugPrimitiveRenderPipelineVariant.QUADS, null)), p -> ShaderKey.SHADOW_BASIC_COLOR);
		assignToShadow(RenderPipelines.debugPrimitive(new DebugPrimitiveParameters(DebugPrimitiveRenderPipelineVariant.TRIANGLE_FAN, null)), p -> ShaderKey.SHADOW_BASIC_COLOR);
		assignToShadow(RenderPipelines.LEASH, p -> ShaderKey.SHADOW_LEASH);
		assignToShadow(RenderPipelines.text(new TextParameters(TextRenderPipelineVariant.WORLD, null)), p -> ShaderKey.SHADOW_TEXT);
		assignToShadow(RenderPipelines.text(new TextParameters(TextRenderPipelineVariant.WORLD_POLYGON_OFFSET, null)), p -> ShaderKey.SHADOW_TEXT);
		assignToShadow(RenderPipelines.text(new TextParameters(TextRenderPipelineVariant.WORLD_SEE_THROUGH, null)), p -> ShaderKey.SHADOW_TEXT);
		assignToShadow(RenderPipelines.text(new TextParameters(TextRenderPipelineVariant.WORLD_GRAYSCALE_SEE_THROUGH, null)), p -> ShaderKey.SHADOW_TEXT_INTENSITY);
		assignToShadow(RenderPipelines.text(new TextParameters(TextRenderPipelineVariant.WORLD_GRAYSCALE, null)), p -> ShaderKey.SHADOW_TEXT_INTENSITY);
		assignToShadow(RenderPipelines.text(new TextParameters(TextRenderPipelineVariant.WORLD_GRAYSCALE_POLYGON_OFFSET, null)), p -> ShaderKey.SHADOW_TEXT_INTENSITY);
		assignToShadow(RenderPipelines.beaconBeam(new BeaconBeamParameters(false, null)), p -> ShaderKey.SHADOW_BEACON_BEAM);
		assignToShadow(RenderPipelines.beaconBeam(new BeaconBeamParameters(true, null)), p -> ShaderKey.SHADOW_BEACON_BEAM);
		assignToShadow(RenderPipelines.endPortal(new EndPortalParameters(false, false)), p -> ShaderKey.SHADOW_BLOCK);
		assignToShadow(RenderPipelines.endPortal(new EndPortalParameters(true, false)), p -> ShaderKey.SHADOW_BLOCK);
		assignToShadow(RenderPipelines.additiveVisualEffect(new AdditiveVisualEffectParameters(PrimitiveTopology.QUADS, null)), p -> ShaderKey.SHADOW_LIGHTNING);
		assignToShadow(RenderPipelines.additiveVisualEffect(new AdditiveVisualEffectParameters(PrimitiveTopology.TRIANGLES, null)), p -> ShaderKey.SHADOW_LIGHTNING);
	}

	private static RenderPipeline entityPipeline(EntityRenderPipelineVariant variant) {
		return RenderPipelines.entity(new EntityParameters(variant, null));
	}

	private static ShaderKey getText(Object p) {
		IrisRenderingPipeline pipeline = (IrisRenderingPipeline) p;

		if (HandRenderer.getInstance().isActive()) {

			return (HandRenderer.getInstance().isRenderingSolid() ? ShaderKey.HAND_TEXT : ShaderKey.HAND_TEXT_TRANSLUCENT);
		} else if (ShaderOverrides.isBlockEntities(pipeline)) {
			return (ShaderKey.TEXT_BE);
		} else {
			return (ShaderKey.TEXT);
		}
	}

	private static ShaderKey getTextIntensity(Object p) {
		IrisRenderingPipeline pipeline = (IrisRenderingPipeline) p;

		if (ShaderOverrides.isBlockEntities(pipeline)) {
			return (ShaderKey.TEXT_INTENSITY_BE);
		} else {
			return (ShaderKey.TEXT_INTENSITY);
		}
	}

	private static void assignToMain(RenderPipeline pipeline, Function<IrisRenderingPipeline, ShaderKey> o, ShaderKey... alternatives) {
		if (coreShaderMap.containsKey(pipeline)) {
			Function<IrisRenderingPipeline, ShaderKey> current = coreShaderMap.get(pipeline);
			ShaderKey currentKey = current.apply(null);
			ShaderKey newKey = o.apply(null);
			if (currentKey != newKey) {
				Iris.logger.warn("Pair already assigned: " + pipeline + " to " + currentKey + " -> " + newKey);
			}
		}

		coreShaderMap.put(pipeline, o);
		coreShaderVariants.put(pipeline, List.of(alternatives));
		version.incrementAndGet();
	}

	private static void assignToShadow(RenderPipeline pipeline, Function<IrisRenderingPipeline, ShaderKey> o) {
		if (coreShaderMapShadow.containsKey(pipeline)) {
			Iris.logger.warn("Pair already assigned: " + pipeline);
		}

		coreShaderMapShadow.put(pipeline, o);
		version.incrementAndGet();
	}

	private static void assignGlint(RenderPipeline pipeline, ShaderKey key) {
		assignToMain(pipeline, p -> getGlint(key), getGlint(key, true), getGlint(key, false));
	}

	private static ShaderKey getGlint(ShaderKey key) {
		if (!HandRenderer.getInstance().isActive()) {
			return key;
		}

		return getGlint(key, HandRenderer.getInstance().isRenderingSolid());
	}

	private static ShaderKey getGlint(ShaderKey key, boolean solid) {
		return switch (key) {
			case ENTITIES_CUTOUT_GLINT_SPECIAL, ENTITIES_TRANSLUCENT_GLINT_SPECIAL ->
				solid ? ShaderKey.HAND_CUTOUT_GLINT_SPECIAL : ShaderKey.HAND_TRANSLUCENT_GLINT_SPECIAL;
			case ENTITIES_CUTOUT_GLINT_ARMOR -> solid ? ShaderKey.HAND_CUTOUT_GLINT_ARMOR : ShaderKey.HAND_TRANSLUCENT_GLINT_ARMOR;
			case ENTITIES_SOLID_GLINT -> solid ? ShaderKey.HAND_CUTOUT_GLINT : ShaderKey.HAND_TRANSLUCENT_GLINT;
			default -> solid ? ShaderKey.HAND_CUTOUT_GLINT_DIFFUSE : ShaderKey.HAND_TRANSLUCENT_GLINT_DIFFUSE;
		};
	}

	private static ShaderKey getCutout(Object p) {
		IrisRenderingPipeline pipeline = (IrisRenderingPipeline) p;

		if (HandRenderer.getInstance().isActive()) {
			return (HandRenderer.getInstance().isRenderingSolid() ? ShaderKey.HAND_CUTOUT_DIFFUSE : ShaderKey.HAND_WATER_DIFFUSE);
		} else if (ShaderOverrides.isBlockEntities(pipeline)) {
			return (ShaderKey.BLOCK_ENTITY_DIFFUSE);
		} else {
			return (ShaderKey.ENTITIES_CUTOUT_DIFFUSE);
		}
	}

	private static ShaderKey getSolid(Object p) {
		IrisRenderingPipeline pipeline = (IrisRenderingPipeline) p;

		if (HandRenderer.getInstance().isActive()) {
			return (HandRenderer.getInstance().isRenderingSolid() ? ShaderKey.HAND_CUTOUT : ShaderKey.HAND_TRANSLUCENT);
		} else if (ShaderOverrides.isBlockEntities(pipeline)) {
			return (ShaderKey.BLOCK_ENTITY);
		} else {
			return (ShaderKey.ENTITIES_SOLID);
		}
	}

	private static ShaderKey getTranslucent(Object p) {
		IrisRenderingPipeline pipeline = (IrisRenderingPipeline) p;

		if (HandRenderer.getInstance().isActive()) {
			return (HandRenderer.getInstance().isRenderingSolid() ? ShaderKey.HAND_CUTOUT_DIFFUSE : ShaderKey.HAND_WATER_DIFFUSE);
		} else if (ShaderOverrides.isBlockEntities(pipeline)) {
			return (ShaderKey.BE_TRANSLUCENT);
		} else {
			return (ShaderKey.ENTITIES_TRANSLUCENT);
		}
	}

	@Nullable
	public static ShaderKey getPipeline(IrisRenderingPipeline pipeline, RenderPipeline shader) {
		return getPipeline(pipeline, shader, ShadowRenderingState.areShadowsCurrentlyBeingRendered()
			? WorldRenderTargets.Phase.SHADOW : WorldRenderTargets.Phase.OPAQUE);
	}

	@Nullable
	public static ShaderKey getPipeline(IrisRenderingPipeline pipeline, RenderPipeline shader, WorldRenderTargets.Phase phase) {
		boolean shadow = phase == WorldRenderTargets.Phase.SHADOW;
		if (shader.getLocation().getNamespace().contains("sodium")) {
			return sodiumPipeline(shader, shadow);
		}
		if (shadow) {
			return coreShaderMapShadow.getOrDefault(shader, FAKE_FUNCTION).apply(pipeline);
		} else {
			return coreShaderMap.getOrDefault(shader, FAKE_FUNCTION).apply(pipeline);
		}
	}

	private static ShaderKey sodiumPipeline(RenderPipeline shader, boolean shadow) {
		if (shader.getColorTargetStates().getFirst().blendFunction().isPresent()) {
			return shadow ? ShaderKey.SHADOW_SODIUM_TERRAIN_TRANSLUCENT : ShaderKey.SODIUM_TERRAIN_TRANSLUCENT;
		} else if (shader.getShaderDefines().asSourceDirectives().contains("CUTOUT")) {
			return shadow ? ShaderKey.SHADOW_SODIUM_TERRAIN_CUTOUT : ShaderKey.SODIUM_TERRAIN_CUTOUT;
		} else {
			return shadow ? ShaderKey.SHADOW_SODIUM_TERRAIN_SOLID : ShaderKey.SODIUM_TERRAIN_SOLID;
		}
	}

	private static void forEachMapping(IrisRenderingPipeline pipeline, BiConsumer<RenderPipeline, ShaderKey> consumer) {
		for (var assignments : List.of(coreShaderMap, coreShaderMapShadow)) {
			assignments.forEach((draw, keySupplier) -> {
				var key = keySupplier.apply(pipeline);
				if (key != null) {
					consumer.accept(draw, key);
				}
			});
		}
		coreShaderVariants.forEach((draw, keys) -> keys.forEach(key -> consumer.accept(draw, key)));
		for (var draw : sodiumPipelines.keySet().toArray(RenderPipeline[]::new)) {
			consumer.accept(draw, sodiumPipeline(draw, false));
			consumer.accept(draw, sodiumPipeline(draw, true));
		}
	}

	public static void preparePrograms(IrisRenderingPipeline pipeline, ShaderMap shaders) {
		forEachMapping(pipeline, (draw, key) -> {
			var program = shaders.getShader(key);
			if (program != null) {
				program.prepare(IrisVertexFormats.getExtendedFormats(draw));
			}
		});
	}

	public static void preparePipelines(IrisRenderingPipeline pipeline, ShaderMap shaders) {
		forEachMapping(pipeline, (draw, key) -> {
			var program = shaders.getShader(key);
			if (program != null) {
				try {
					program.preparePipelines(draw);
				} catch (RuntimeException failure) {
					Iris.logger.warn("Failed to prepare render pipeline {} for {}", draw.getLocation(), key, failure);
				}
			}
		});
	}

	public static int getVersion() {
		return version.get();
	}

	public static void registerPipeline(RenderPipeline pipeline) {
		if (pipeline.getLocation().getNamespace().contains("sodium") && !sodiumPipelines.putIfAbsent(pipeline, true)) {
			version.incrementAndGet();
		}
	}

	public static void assignPipeline(RenderPipeline pipeline, ShaderKey programId) {
		if (programId.isShadow()) {
			throw new IllegalArgumentException("Cannot assign shadow shader " + programId + " to main pipeline " + pipeline.getLocation());
		}

		if (coreShaderMap.containsKey(pipeline)) {
			throw new IllegalStateException("Shader already assigned: " + pipeline.getLocation() + ": " + programId);
		} else {
			assignToMain(pipeline, p -> programId);
		}
	}

	public static void assignPipelineShadow(RenderPipeline pipeline, ShaderKey programId) {
		// old versions of shoulder surfing did this, triggering a very vague error
		if (!programId.isShadow()) {
			throw new IllegalArgumentException("Cannot assign non-shadow shader " + programId + " to shadow pipeline " + pipeline.getLocation());
		}

		if (coreShaderMapShadow.containsKey(pipeline)) {
			throw new IllegalStateException("Shadow shader already assigned: " + pipeline.getLocation() + ": " + programId);
		} else {
			assignToShadow(pipeline, p -> programId);
		}
	}

	public static void copyPipeline(RenderPipeline pipelineToCopy, RenderPipeline returnValue) {
		if (coreShaderMap.containsKey(pipelineToCopy)) {
			coreShaderMap.put(returnValue, coreShaderMap.get(pipelineToCopy));
			coreShaderVariants.put(returnValue, coreShaderVariants.getOrDefault(pipelineToCopy, List.of()));
			version.incrementAndGet();
		}

		if (coreShaderMapShadow.containsKey(pipelineToCopy)) {
			coreShaderMapShadow.put(returnValue, coreShaderMapShadow.get(pipelineToCopy));
			version.incrementAndGet();
		}
	}
}
