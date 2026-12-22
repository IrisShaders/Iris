package net.irisshaders.iris.mixinterface;

import net.caffeinemc.mods.sodium.client.gpu.device.batch.MultiDrawBatch;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;

public interface ShadowRenderRegion {
	void swapToRegularRenderList();

	void swapToShadowRenderList();

	void iris$forceClearAllBatches();

	void iris$forceClearBatchFor(TerrainRenderPass pass);

	/** The batch a shadow cascade drawing part of the shadow render list draws this region's pass from. */
	MultiDrawBatch iris$cascadeBatch(int cascade, TerrainRenderPass pass);
}
