package net.irisshaders.iris.compat.dh;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.Minecraft;

import java.nio.ByteBuffer;

/** Stores DH's terrain quads in a texture. */
public class IrisDhTerrainBuffer extends IrisDhVertexBuffer {
	// has to match DH's decode shader
	private static final int TEXTURE_WIDTH_IN_TEXELS = 1024;
	private static final GpuFormat TEXTURE_FORMAT = GpuFormat.RGBA16_UNORM;

	private GpuTexture quadRecords;
	private GpuTextureView quadRecordsView;

	public IrisDhTerrainBuffer(String name) {
		super(name);
	}

	@Override
	public void uploadVertexBuffer(ByteBuffer data, int vertexCount) {
		int bytesPerTexel = TEXTURE_FORMAT.blockSize();
		int texelCount = data.remaining() / bytesPerTexel;
		int fullRowCount = texelCount / TEXTURE_WIDTH_IN_TEXELS;
		int lastRowTexelCount = texelCount % TEXTURE_WIDTH_IN_TEXELS;
		int width = Math.min(texelCount, TEXTURE_WIDTH_IN_TEXELS);
		int height = Math.ceilDiv(texelCount, TEXTURE_WIDTH_IN_TEXELS);

		this.closeQuadRecords();
		var device = RenderSystem.getDevice();
		this.quadRecords = device.createTexture(this.name, GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING,
			TEXTURE_FORMAT, width, height, 1, 1);
		this.quadRecordsView = device.createTextureView(this.quadRecords);
		this.vertexCount = vertexCount;

		var encoder = device.createCommandEncoder();
		if (fullRowCount != 0) {
			encoder.writeToTexture(this.quadRecords, data, 0, 0, 0, 0, TEXTURE_WIDTH_IN_TEXELS, fullRowCount);
		}
		if (lastRowTexelCount != 0) {
			int lastRowStartByte = data.position() + fullRowCount * TEXTURE_WIDTH_IN_TEXELS * bytesPerTexel;
			var lastRow = data.slice(lastRowStartByte, lastRowTexelCount * bytesPerTexel);
			encoder.writeToTexture(this.quadRecords, lastRow, 0, 0, 0, fullRowCount, lastRowTexelCount, 1);
		}
	}

	public GpuTextureView getQuadRecords() {
		return this.quadRecordsView;
	}

	@Override
	public void close() {
		super.close();
		Minecraft.getInstance().execute(this::closeQuadRecords);
	}

	private void closeQuadRecords() {
		if (this.quadRecords != null) {
			this.quadRecordsView.close();
			this.quadRecords.close();
			this.quadRecordsView = null;
			this.quadRecords = null;
		}
	}
}
