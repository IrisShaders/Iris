package net.irisshaders.iris.compat.dh;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.seibel.distanthorizons.api.interfaces.render.renderDef.IDhApiModelTable;

import java.nio.ByteBuffer;

/** Stores the block model faces that DH's terrain records point to. */
public class IrisDhModelTable implements IDhApiModelTable {
	public static final IrisDhModelTable INSTANCE = new IrisDhModelTable();
	private static final int BYTES_PER_ENTRY = 64;

	private GpuBuffer buffer;

	private IrisDhModelTable() {
	}

	@Override
	public void tryCreateOrResize(int entryCount) {
		// DH uploads every entry again after this
		if (this.buffer != null) {
			this.buffer.close();
		}
		this.buffer = RenderSystem.getDevice().createBuffer(() -> "DH model table (Iris)",
			GpuBuffer.USAGE_UNIFORM_TEXEL_BUFFER | GpuBuffer.USAGE_COPY_DST, entryCount * BYTES_PER_ENTRY);
	}

	@Override
	public void writeEntries(ByteBuffer entries, int firstEntryIndex, int entryCount) {
		var slice = this.buffer.slice(firstEntryIndex * BYTES_PER_ENTRY, entryCount * BYTES_PER_ENTRY);
		RenderSystem.getDevice().createCommandEncoder().writeToBuffer(slice, entries);
	}

	public GpuBuffer getBuffer() {
		return this.buffer;
	}
}
