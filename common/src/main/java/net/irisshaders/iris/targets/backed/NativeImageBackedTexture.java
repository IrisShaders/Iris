package net.irisshaders.iris.targets.backed;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.renderpearl.api.textures.GpuTexture;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.renderer.texture.TextureResources;

import java.util.function.Supplier;

public abstract class NativeImageBackedTexture implements TextureHandle, AutoCloseable {
	private final TextureResources resources;

	protected NativeImageBackedTexture(Supplier<String> label, NativeImage image) {
		try (image) {
			this.resources = TextureResources.from2dImage(label, image);
		}
	}

	public GpuTexture getTexture() {
		return this.resources.texture();
	}

	public GpuTextureView getTextureView() {
		return this.textureView();
	}

	@Override
	public GpuTextureView textureView() {
		return this.resources.textureView();
	}

	@Override
	public GpuSampler sampler() {
		return this.resources.sampler();
	}

	@Override
	public void close() {
		this.resources.close();
	}
}
