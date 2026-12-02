package net.irisshaders.iris.gl.texture;

import com.mojang.renderpearl.api.textures.GpuTextureView;
import net.irisshaders.iris.gl.sampler.GlSampler;
import net.irisshaders.iris.gl.sampler.SamplerHolder;

import java.util.function.IntSupplier;

public interface TextureAccess {
	TextureType getType();

	default GpuTextureView getTextureView() {
		throw new UnsupportedOperationException("texture has not been ported to Vulkan: " + this.getClass().getSimpleName());
	}

	default SamplerHolder.TextureBinding samplerBinding() {
		return new SamplerHolder.TextureBinding(this, this::getTextureView, this::getSampling);
	}

	default boolean ensureUploaded() {
		return true;
	}

	IntSupplier getTextureId();

	GlSampler getSampling();
}
