package net.irisshaders.iris.compat.sodium.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.gui.SodiumOptions;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.irisshaders.iris.shaderpack.properties.ShadowCascadeSettings;
import net.irisshaders.iris.mixinterface.ShadowRenderRegion;
import net.caffeinemc.mods.sodium.client.util.iterator.ByteIterator;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderList;
import net.caffeinemc.mods.sodium.client.render.chunk.LocalSectionIndex;
import net.caffeinemc.mods.sodium.client.render.chunk.region.RenderRegion;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.DefaultTerrainRenderPasses;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.util.FogParameters;
import net.irisshaders.iris.Iris;
import net.irisshaders.iris.shadows.ShadowCascades;
import net.irisshaders.iris.shadows.ShadowRenderingState;
import net.minecraft.client.renderer.oit.OitStage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(DefaultChunkRenderer.class)
public class MixinDefaultChunkRenderer {
	@Unique
	private final boolean[] shouldDrawShadow = new boolean[DefaultTerrainRenderPasses.ALL.length];
	@Unique
	private final boolean[][] shouldDrawCascade = new boolean[ShadowCascadeSettings.MAX_CASCADES][DefaultTerrainRenderPasses.ALL.length];
	@Shadow
	@Final
	private boolean[] shouldDraw;

	@Redirect(method = {"prepare", "render"}, at = @At(value = "FIELD", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer;shouldDraw:[Z"))
	private boolean[] change(DefaultChunkRenderer instance) {
		if (!ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
			return this.shouldDraw;
		}

		return ShadowCascades.cullsTerrain() ? this.shouldDrawCascade[ShadowCascades.current()] : this.shouldDrawShadow;
	}

	@Redirect(method = "prepare", at = @At(value = "FIELD", target = "Lnet/caffeinemc/mods/sodium/client/gui/SodiumOptions$PerformanceSettings;useBlockFaceCulling:Z"), remap = false)
	private boolean iris$disableBlockFaceCullingInShadowPass(SodiumOptions.PerformanceSettings instance) {
		if (ShadowRenderingState.areShadowsCurrentlyBeingRendered())
			return false;
		return instance.useBlockFaceCulling;
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/gpu/device/batch/MultiDrawBatch;isEmpty()Z"), require = 1, remap = false)
	private boolean iris$checkPreparedBatch(MultiDrawBatch batch, Operation<Boolean> original, @Local RenderRegion region,
		@Local(argsOnly = true) TerrainRenderPass renderPass) {
		if (!ShadowRenderingState.areShadowsCurrentlyBeingRendered() && !batch.isFilled) {
			throw new IllegalStateException(
				"Iris: unprepared main-world terrain batch at region (" + region.getOriginX() + ", " + region.getOriginY() + ", " + region.getOriginZ() + "), pass index " + DefaultTerrainRenderPasses.getPassIndex(
					renderPass) + ", batch size " + batch.size);
		}
		return original.call(batch);
	}

	// A cascade drawing part of the shadow render list fills batches of its own each frame, from the sections its
	// box reaches, so the shadow render list's own batches stay as the whole list made them.
	@WrapOperation(method = "prepare", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;getCachedBatch(Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;)Lnet/caffeinemc/mods/sodium/client/gpu/device/batch/MultiDrawBatch;"), remap = false)
	private MultiDrawBatch iris$fillCascadeBatch(RenderRegion region, TerrainRenderPass pass, Operation<MultiDrawBatch> original) {
		if (!ShadowRenderingState.areShadowsCurrentlyBeingRendered() || !ShadowCascades.cullsTerrain()) {
			return original.call(region, pass);
		}

		MultiDrawBatch batch = ((ShadowRenderRegion) region).iris$cascadeBatch(ShadowCascades.current(), pass);
		batch.clear();
		return batch;
	}

	@WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/region/RenderRegion;getCachedBatch(Lnet/caffeinemc/mods/sodium/client/render/chunk/terrain/TerrainRenderPass;)Lnet/caffeinemc/mods/sodium/client/gpu/device/batch/MultiDrawBatch;"), remap = false)
	private MultiDrawBatch iris$drawCascadeBatch(RenderRegion region, TerrainRenderPass pass, Operation<MultiDrawBatch> original) {
		if (!ShadowRenderingState.areShadowsCurrentlyBeingRendered() || !ShadowCascades.cullsTerrain()) {
			return original.call(region, pass);
		}

		return ((ShadowRenderRegion) region).iris$cascadeBatch(ShadowCascades.current(), pass);
	}

	@WrapOperation(method = "fillCommandBuffer", at = @At(value = "INVOKE", target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/lists/ChunkRenderList;sectionsWithGeometryIterator(Z)Lnet/caffeinemc/mods/sodium/client/util/iterator/ByteIterator;"), remap = false)
	private static ByteIterator iris$cascadeSections(ChunkRenderList list, boolean reverse, Operation<ByteIterator> original) {
		ByteIterator sections = original.call(list, reverse);

		if (sections == null || !ShadowRenderingState.areShadowsCurrentlyBeingRendered() || !ShadowCascades.cullsTerrain()) {
			return sections;
		}

		RenderRegion region = list.getRegion();
		return new CascadeSections(sections, region.getChunkX(), region.getChunkY(), region.getChunkZ());
	}

	@Unique
	private static final class CascadeSections implements ByteIterator {
		private final ByteIterator sections;
		private final int chunkX;
		private final int chunkY;
		private final int chunkZ;
		private int next = -1;

		private CascadeSections(ByteIterator sections, int chunkX, int chunkY, int chunkZ) {
			this.sections = sections;
			this.chunkX = chunkX;
			this.chunkY = chunkY;
			this.chunkZ = chunkZ;
		}

		@Override
		public boolean hasNext() {
			while (this.next < 0 && this.sections.hasNext()) {
				int section = this.sections.nextByteAsInt();

				if (ShadowCascades.takesSection(this.chunkX + LocalSectionIndex.unpackX(section),
					this.chunkY + LocalSectionIndex.unpackY(section), this.chunkZ + LocalSectionIndex.unpackZ(section))) {
					this.next = section;
				}
			}

			return this.next >= 0;
		}

		@Override
		public int nextByteAsInt() {
			int section = this.next;
			this.next = -1;
			return section;
		}
	}
}
