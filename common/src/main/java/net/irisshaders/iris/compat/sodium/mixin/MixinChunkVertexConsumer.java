package net.irisshaders.iris.compat.sodium.mixin;

import net.caffeinemc.mods.sodium.client.render.chunk.compile.ChunkBuildBuffers;
import net.caffeinemc.mods.sodium.client.render.chunk.compile.buffers.ChunkVertexConsumer;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.material.Material;
import net.irisshaders.iris.vertices.BlockSensitiveBufferBuilder;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(value = ChunkVertexConsumer.class, remap = false)
public class MixinChunkVertexConsumer implements BlockSensitiveBufferBuilder {
	@Shadow
	@Final
	private ChunkBuildBuffers buffers;

	@Shadow
	private Material material;

	@Override
	public void beginBlock(int block, byte renderType, byte blockEmission, int localPosX, int localPosY, int localPosZ) {
		((BlockSensitiveBufferBuilder) buffers.get(this.material)).beginBlock(block, renderType, blockEmission, localPosX, localPosY, localPosZ);
	}

	@Override
	public void overrideBlock(int block) {
		((BlockSensitiveBufferBuilder) buffers.get(this.material)).overrideBlock(block);
	}

	@Override
	public void restoreBlock() {
		((BlockSensitiveBufferBuilder) buffers.get(this.material)).restoreBlock();
	}

	@Override
	public void endBlock() {
		((BlockSensitiveBufferBuilder) buffers.get(this.material)).endBlock();
	}

	@Override
	public void ignoreMidBlock(boolean b) {
		((BlockSensitiveBufferBuilder) buffers.get(this.material)).ignoreMidBlock(b);
	}
}
